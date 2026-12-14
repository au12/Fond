<script lang="ts">
  // Cook mode: the recipe one step at a time, in type you can read from across the counter. Each step
  // carries the ingredients it uses and its timers; swipe, tap Next or use the arrow keys to move on.
  import { onDestroy, onMount } from 'svelte';
  import { get, post } from '../lib/api';
  import { cookState, saveCook } from '../lib/cook.svelte';
  import { formatNumber, parseIngredient, show, type System } from '../lib/ingredients';
  import { app, go, loadRecipes, oops, prefs, recipePath, toast } from '../lib/state.svelte';
  import { ingredientsByStep } from '../lib/stepIngredients';
  import { applySwaps, describe as swapNote } from '../lib/swaps';
  import { clock, tokenize, type Token } from '../lib/steps';
  import { addMinute, left, removeTimer, silence, startTimer, timerFor, timers, toggleTimer, type Timer as T } from '../lib/timers.svelte';
  import { keepAwake } from '../lib/wake';
  import { dict, ensureFoods, weighOptions } from '../lib/weigh.svelte';
  import { ArrowLeft, ArrowRight, Ban, Check, ChefHat, Pause, Play, Plus, Timer, X } from '../lib/icons';
  import type { Recipe } from '../lib/types';

  let { id }: { id: number } = $props();
  let r = $state<Recipe | null>(null);
  let missing = $state(false);
  let at = $state(0);
  let logged = $state(false);

  const cook = cookState(id);
  const pf = $derived(prefs());
  const q = new URLSearchParams(app.query);
  const system = (['original', 'metric', 'us'].includes(q.get('u') ?? '') ? q.get('u') : prefs().system) as System;
  const weighing = q.has('w') ? q.get('w') === '1' : prefs().weigh;
  ensureFoods();

  type Card = { kind: 'ready' } | { kind: 'step'; i: number; n: number; section: string } | { kind: 'done' };

  const cards = $derived.by(() => {
    const out: Card[] = [{ kind: 'ready' }];
    let section = '';
    let n = 0;
    (r?.steps ?? []).forEach((s, i) => {
      if (s.h) section = s.text;
      else if (s.text.trim()) out.push({ kind: 'step', i, n: ++n, section });
    });
    out.push({ kind: 'done' });
    return out;
  });
  const total = $derived(cards.length - 2);

  get<Recipe>(`/recipes/${id}`)
    .then((x) => {
      r = x;
      document.title = `Cooking ${x.title} · Fond`;
      // Pick up where you left off: the first step not yet done, or the start if none are.
      const steps = x.steps.map((s, i) => ({ s, i })).filter(({ s }) => !s.h && s.text.trim());
      const first = steps.findIndex(({ i }) => !cook.steps[i]);
      const n = steps.some(({ i }) => cook.steps[i]) ? (first < 0 ? steps.length + 1 : first + 1) : 0;
      at = n;
    })
    .catch(() => (missing = true));

  onMount(() => keepAwake(true));
  onDestroy(() => {
    keepAwake(false);
    document.title = 'Fond';
  });

  const wopts = $derived((dict.rev, weighOptions(r, pf)));
  const opts = $derived({ scale: cook.scale, system, weigh: weighing, fractions: pf.fractions, ...wopts });
  // The ingredients with today's swaps; a step that names an ingredient gets everything swapped in for it.
  const swapped = $derived((dict.rev, applySwaps(r?.ingredients ?? [], cook.swaps, wopts)));
  const rows = $derived(swapped.rows);
  const shown = $derived(rows.map((x) => (x.line.h || !x.line.text.trim() ? null : show(x.p ?? parseIngredient(x.line.text), opts))));
  const named = $derived((dict.rev, r ? ingredientsByStep(r.ingredients, r.steps, wopts) : []));
  const uses = $derived(named.map((list) => rows.flatMap((x, k) => (list.includes(Math.floor(x.key)) ? [k] : []))));
  const tempMode = $derived(pf.temp === 'original' && system !== 'original' ? (system === 'metric' ? 'C' : 'F') : pf.temp);
  const clean = (s: string) => s.replace(/\*\*|__/g, '');
  const tokens = $derived((r?.steps ?? []).map((s) => (s.h ? [] : tokenize(clean(s.text), tempMode))));
  const timersIn = (i: number) => tokens[i].filter((t): t is Extract<Token, { t: 'timer' }> => t.t === 'timer');
  // Timers for the step on screen are shown big on it, so the strip above holds only the others.
  const mine = $derived(timers.list.filter((t) => { const c = cards[at]; return !(c?.kind === 'step' && t.recipeId === id && t.step === c.i); }));

  function to(n: number) {
    at = Math.max(0, Math.min(cards.length - 1, n));
  }
  function next() {
    const c = cards[at];
    // Moving past a step means it's done.
    if (c?.kind === 'step' && !cook.steps[c.i]) {
      cook.steps[c.i] = true;
      saveCook(id);
    }
    to(at + 1);
  }
  const prev = () => to(at - 1);
  function close() {
    if (!r) return go('/');
    if (history.length > 1) history.back();
    else go(recipePath(r), { replace: true });
  }
  function tickIng(i: number) {
    cook.ing[i] = !cook.ing[i];
    saveCook(id);
  }
  function timer(step: number, label: string, seconds: number) {
    if (!r) return;
    const t = timerFor(id, step, label);
    if (t) return t.done ? removeTimer(t.id) : toggleTimer(t.id);
    startTimer({ label, recipeId: id, recipeTitle: r.title, recipePath: recipePath(r), step, total: seconds });
  }
  function jump(t: T) {
    if (t.done) {
      silence();
      return removeTimer(t.id);
    }
    if (t.recipeId !== id || t.step < 0) return;
    const n = cards.findIndex((c) => c.kind === 'step' && c.i === t.step);
    if (n >= 0) to(n);
  }
  async function made() {
    if (!r || logged) return;
    try {
      await post(`/recipes/${id}/cooked`, { undo: false });
      logged = true;
      loadRecipes();
      toast('Added to your cooking log');
    } catch (e) {
      oops(e);
    }
  }

  // Swiping: follow the finger sideways, leave up-and-down to the page so long steps still scroll.
  let dx = $state(0);
  let dragging = $state(false);
  let sx = 0, sy = 0, t0 = 0;
  let axis: '' | 'x' | 'y' = '';
  let swallow = false;
  let width = $state(1);
  function down(e: PointerEvent) {
    if (e.pointerType === 'mouse' && e.button !== 0) return;
    sx = e.clientX;
    sy = e.clientY;
    t0 = performance.now();
    axis = '';
    dragging = true;
  }
  function move(e: PointerEvent) {
    if (!dragging) return;
    const x = e.clientX - sx, y = e.clientY - sy;
    if (!axis && Math.hypot(x, y) > 10) {
      axis = Math.abs(x) > Math.abs(y) * 1.2 ? 'x' : 'y';
      if (axis === 'x') (e.currentTarget as Element).setPointerCapture?.(e.pointerId);
    }
    if (axis === 'x') {
      const edge = (at === 0 && x > 0) || (at === cards.length - 1 && x < 0);
      dx = edge ? x / 3 : x;
    }
  }
  function up() {
    if (!dragging) return;
    dragging = false;
    if (axis === 'x') {
      swallow = true;
      const v = dx / Math.max(1, performance.now() - t0);
      const far = Math.min(90, width * 0.22);
      if (dx < -far || v < -0.45) next();
      else if (dx > far || v > 0.45) prev();
    }
    dx = 0;
    axis = '';
  }
  function cancel() {
    dragging = false;
    dx = 0;
    axis = '';
  }

  function key(e: KeyboardEvent) {
    if (e.metaKey || e.ctrlKey || e.altKey) return;
    if (e.key === 'ArrowRight' || e.key === 'PageDown' || (e.key === ' ' && !(e.target as Element).closest('button'))) {
      e.preventDefault();
      next();
    } else if (e.key === 'ArrowLeft' || e.key === 'PageUp') {
      e.preventDefault();
      prev();
    } else if (e.key === 'Escape') close();
  }

  const servings = $derived(r && r.servings > 0 ? r.servings * cook.scale : 0);
  const amount = (i: number) => {
    const s = shown[i];
    return s ? `${s.estimated && s.approx ? '≈ ' : ''}${s.measure}` : '';
  };
</script>

<svelte:window onkeydown={key} />

{#snippet ing(i: number)}
  {@const x = rows[i]}
  {#if x.omit}
    <div class="ing gone">
      <span class="box"><Ban /></span>
      <span>{#if amount(i)}<b class="num">{amount(i)}</b>{' '}{/if}{shown[i]?.rest ?? x.line.text}<small class="why">{swapNote(x, opts)}</small></span>
    </div>
  {:else}
    <button class="ing" class:done={cook.ing[x.key]} onclick={() => tickIng(x.key)} aria-pressed={!!cook.ing[x.key]}>
      <span class="box"><Check /></span>
      <span>{#if amount(i)}<b class="num">{amount(i)}</b>{' '}{/if}{shown[i]?.rest ?? x.line.text}{#if x.why.length}<small class="why">{swapNote(x, opts)}</small>{/if}</span>
    </button>
  {/if}
{/snippet}

<div class="cook">
  {#if missing}
    <div class="center"><h2>This recipe isn’t here</h2><a class="btn primary" href="/">Back to recipes</a></div>
  {:else if r}
    <header class="top">
      <button class="icon-btn" onclick={close} aria-label="Leave cook mode" title="Leave cook mode (Esc)"><X /></button>
      <div class="title">
        <b>{r.title}</b>
        <span class="num">{#if cards[at].kind === 'step'}Step {(cards[at] as any).n} of {total}{:else if cards[at].kind === 'ready'}Get ready{:else}Finished{/if}</span>
      </div>
      <div class="bar" aria-hidden="true">
        {#each cards.slice(1, -1) as c, k}
          <button class="pip" class:on={k + 1 <= at} class:here={k + 1 === at} tabindex="-1" onclick={() => to(k + 1)} aria-label={`Step ${k + 1}`}></button>
        {/each}
      </div>
    </header>

    {#if mine.length}
      <div class="running" role="status">
        {#each mine as t (t.id)}
          <button class="pill" class:paused={t.pausedLeft != null} class:rang={t.done} onclick={() => jump(t)} title={t.done ? 'Dismiss' : t.recipeId === id ? 'Go to this step' : t.recipeTitle}>
            <Timer /><span class="lbl">{t.recipeId === id ? t.label : t.recipeTitle}</span><b class="num">{t.done ? 'Done' : clock(left(t))}</b>{#if t.done}<X />{/if}
          </button>
        {/each}
      </div>
    {/if}

    <!-- svelte-ignore a11y_no_static_element_interactions -->
    <div
      class="viewport"
      bind:clientWidth={width}
      onpointerdown={down}
      onpointermove={move}
      onpointerup={up}
      onpointercancel={cancel}
      onclickcapture={(e) => {
        if (swallow) {
          e.stopPropagation();
          e.preventDefault();
          swallow = false;
        }
      }}
    >
      <div class="track" class:dragging style:transform={`translate3d(calc(${-at * 100}% + ${dx}px), 0, 0)`}>
        {#each cards as c, k}
          <section class="slide" class:near={Math.abs(k - at) <= 1} inert={k !== at} aria-hidden={k !== at}>
            {#if c.kind === 'ready'}
              <div class="ready">
                <p class="kicker"><ChefHat />Get everything out</p>
                <h1>{r.title}</h1>
                <p class="sub">
                  {#if servings}Making {formatNumber(servings, true)} {servings === 1 ? 'serving' : 'servings'}{:else if cook.scale !== 1}Making {formatNumber(cook.scale, true)}× the recipe{/if}
                  {#if total}{servings || cook.scale !== 1 ? ' · ' : ''}{total} {total === 1 ? 'step' : 'steps'}{/if}
                </p>
                {#if cook.scale !== 1}<p class="note">Ingredient amounts are scaled. Amounts written inside the steps are for the original recipe.</p>{/if}
                {#if swapped.active.length}<p class="note">Swapped for today: {swapped.active.map((a) => a.summary).join(' · ')}.</p>{/if}
                <ul class="all">
                  {#each rows as x, i (x.key)}
                    {#if x.line.h}
                      <li class="group">{x.line.text}</li>
                    {:else if shown[i]}
                      <li>{@render ing(i)}</li>
                    {/if}
                  {/each}
                </ul>
              </div>
            {:else if c.kind === 'step'}
              {@const used = uses[c.i] ?? []}
              {@const clocks = timersIn(c.i)}
              <div class="step" class:solo={!used.length}>
                <div class="words">
                  {#if c.section}<p class="kicker">{c.section}</p>{/if}
                  <p class="n serif num" class:done={cook.steps[c.i]}>{c.n}{#if cook.steps[c.i]}<Check />{/if}</p>
                  <p class="text">
                    {#each tokens[c.i] as tok}{#if tok.t === 'timer'}{@const t = timerFor(id, c.i, tok.v)}<button class="tt" class:running={t && !t.done} onclick={() => timer(c.i, tok.v, tok.seconds)}>{tok.v}</button>{:else if tok.t === 'temp'}<b class="temp">{tok.shown}</b>{:else}{tok.v}{/if}{/each}
                  </p>
                  {#if clocks.length}
                    <div class="clocks">
                      {#each clocks as tok}
                        {@const t = timerFor(id, c.i, tok.v)}
                        <div class="clock" class:running={t && !t.done && t.pausedLeft == null} class:paused={t?.pausedLeft != null} class:rang={t?.done}>
                          <button class="face" onclick={() => timer(c.i, tok.v, tok.seconds)} aria-label={t ? (t.done ? 'Dismiss timer' : t.pausedLeft != null ? 'Resume timer' : 'Pause timer') : `Start a ${tok.v} timer`}>
                            {#if !t}<Play /><span>Start <b>{tok.v}</b></span>
                            {:else if t.done}<Check /><span><b>Time’s up</b></span>
                            {:else}{#if t.pausedLeft != null}<Play />{:else}<Pause />{/if}<b class="num big">{clock(left(t))}</b>{/if}
                          </button>
                          {#if t && !t.done}
                            <button class="more" onclick={() => addMinute(t.id)} aria-label="Add a minute" title="Add a minute"><Plus />1 min</button>
                            <button class="more" onclick={() => removeTimer(t.id)} aria-label="Cancel timer" title="Cancel"><X /></button>
                          {/if}
                          {#if t && !t.done}<i class="fill" style:width={`${100 - (left(t) / t.total) * 100}%`}></i>{/if}
                        </div>
                      {/each}
                    </div>
                  {/if}
                </div>
                {#if used.length}
                  <aside class="uses" aria-label="Ingredients for this step">
                    <h2>You’ll need</h2>
                    <ul>
                      {#each used as i (rows[i].key)}
                        <li>{@render ing(i)}</li>
                      {/each}
                    </ul>
                  </aside>
                {/if}
              </div>
            {:else}
              <div class="center fin">
                <p class="kicker"><ChefHat />That’s every step</p>
                <h1>Enjoy it.</h1>
                <div class="row">
                  <button class="btn primary lg" onclick={made} disabled={logged}><Check />{logged ? 'In your cooking log' : 'I made this'}</button>
                  <button class="btn lg" onclick={close}>Back to the recipe</button>
                </div>
              </div>
            {/if}
          </section>
        {/each}
      </div>
    </div>

    <nav class="nav">
      <button class="btn lg" onclick={prev} disabled={at === 0}><ArrowLeft />Back</button>
      {#if at < cards.length - 1}
        <button class="btn primary lg go" onclick={next}>{at === 0 ? 'Start' : at === cards.length - 2 ? 'Finish' : 'Next'}<ArrowRight /></button>
      {:else}
        <button class="btn primary lg go" onclick={close}>Done<Check /></button>
      {/if}
    </nav>
  {:else}
    <div class="center"><div class="spin"></div></div>
  {/if}
</div>

<style>
  .cook { position: fixed; inset: 0; z-index: 60; display: flex; flex-direction: column; background: var(--paper); color: var(--ink); padding: env(safe-area-inset-top) env(safe-area-inset-right) 0 env(safe-area-inset-left); overscroll-behavior: none; }
  .top { display: grid; grid-template-columns: auto minmax(0, 1fr); align-items: center; gap: 4px 10px; padding: 8px clamp(10px, 3vw, 28px) 0; }
  .title { display: grid; line-height: 1.25; min-width: 0; }
  .title b { font: 600 1rem/1.25 var(--serif); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
  .title span { font-size: 0.82rem; color: var(--ink-3); font-weight: 600; }
  .bar { grid-column: 1 / -1; display: flex; gap: 3px; height: 14px; align-items: center; }
  .pip { flex: 1; height: 4px; border-radius: 3px; background: var(--line-2); transition: background 0.3s; padding: 0; }
  .pip.on { background: var(--bay); }
  .pip.here { background: var(--bay); box-shadow: 0 0 0 2px color-mix(in srgb, var(--bay) 25%, transparent); }

  .running { display: flex; gap: 8px; overflow-x: auto; padding: 6px clamp(10px, 3vw, 28px) 2px; scrollbar-width: none; }
  .pill { flex: none; display: inline-flex; align-items: center; gap: 7px; height: 36px; padding: 0 14px 0 11px; border-radius: 999px; background: var(--ink); color: var(--paper); font-size: 0.88rem; font-weight: 600; }
  .pill .lbl { max-width: 16ch; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; opacity: 0.8; font-weight: 500; }
  .pill :global(svg) { width: 15px; height: 15px; }
  .pill.paused { background: var(--wash); color: var(--ink); }
  .pill.rang { background: var(--tomato); color: #fff; animation: ring 0.9s ease-in-out infinite; }
  @keyframes ring { 50% { transform: scale(1.05); } }

  .viewport { flex: 1; min-height: 0; overflow: hidden; touch-action: pan-y; position: relative; }
  .track { display: flex; height: 100%; transition: transform 0.38s cubic-bezier(0.2, 0.8, 0.2, 1); will-change: transform; }
  .track.dragging { transition: none; user-select: none; -webkit-user-select: none; }
  .slide { flex: 0 0 100%; height: 100%; overflow-y: auto; overscroll-behavior: contain; padding: clamp(18px, 4vh, 44px) clamp(18px, 5vw, 64px) 28px; visibility: hidden; }
  .slide.near { visibility: visible; }

  .kicker { display: inline-flex; align-items: center; gap: 7px; font-size: 0.85rem; font-weight: 700; letter-spacing: 0.06em; text-transform: uppercase; color: var(--bay); margin-bottom: 10px; }
  .kicker :global(svg) { width: 17px; height: 17px; }
  h1 { font: 600 clamp(2rem, 6vw, 3.4rem)/1.08 var(--serif); letter-spacing: -0.02em; text-wrap: balance; }
  .sub { margin-top: 10px; font-size: 1.1rem; color: var(--ink-2); }
  .note { margin-top: 8px; font-size: 0.9rem; color: var(--ink-3); }

  .ready { max-width: 820px; margin: 0 auto; }
  .all { margin-top: 22px; columns: 2 300px; column-gap: 40px; }
  .all li { break-inside: avoid; }
  .group { margin: 16px 0 4px; font: italic 600 1.1rem/1.3 var(--serif); color: var(--ink-2); }
  .all li:first-child.group { margin-top: 0; }

  .ing { display: flex; gap: 14px; align-items: flex-start; width: 100%; text-align: left; padding: 11px 2px; font-size: clamp(1.1rem, 2.6vw, 1.35rem); line-height: 1.4; border-bottom: 1px solid var(--line); }
  .ing b { font-weight: 700; }
  .ing .why { display: block; margin-top: 3px; font-size: 0.62em; line-height: 1.4; color: color-mix(in srgb, var(--bay) 75%, var(--ink-2)); text-decoration: none; }
  .ing.gone > span:last-child { color: var(--ink-3); text-decoration: line-through; text-decoration-thickness: 1.5px; }
  .ing.gone .box { box-shadow: none; color: var(--ink-3); }
  .box { flex: none; width: 26px; height: 26px; margin-top: 1px; border-radius: 50%; display: grid; place-items: center; box-shadow: inset 0 0 0 2px var(--line-2); color: transparent; transition: background 0.2s, transform 0.25s var(--spring); }
  .box :global(svg) { width: 15px; height: 15px; stroke-width: 3; }
  .ing.done .box { background: var(--bay); color: var(--on-bay); box-shadow: none; }
  .ing.done > span:last-child { color: var(--ink-3); text-decoration: line-through; text-decoration-thickness: 1.5px; }

  .step { display: grid; grid-template-columns: minmax(0, 1fr); gap: 30px; max-width: 1180px; margin: 0 auto; min-height: 100%; align-content: center; }
  .words { max-width: 34ch; max-width: min(100%, 860px); }
  .n { display: inline-flex; align-items: center; gap: 8px; font-size: clamp(3rem, 9vw, 5rem); line-height: 1; font-weight: 600; color: var(--bay); margin-bottom: 14px; font-variant-numeric: lining-nums; }
  .n :global(svg) { width: 0.5em; height: 0.5em; stroke-width: 3; }
  .text { font: 400 clamp(1.45rem, 4.4vw, 2.3rem)/1.42 var(--serif); letter-spacing: -0.005em; text-wrap: pretty; }
  .tt { display: inline; padding: 0 6px; margin: 0 -2px; border-radius: 8px; background: var(--butter-soft); box-shadow: inset 0 -2px 0 var(--butter); font: inherit; color: inherit; }
  .tt.running { background: var(--ink); color: var(--paper); box-shadow: none; }
  .temp { font-weight: 600; white-space: nowrap; }

  .clocks { display: flex; flex-wrap: wrap; gap: 12px; margin-top: 26px; }
  .clock { position: relative; display: flex; align-items: center; gap: 4px; padding: 6px; border-radius: 22px; background: var(--butter-soft); box-shadow: inset 0 0 0 1.5px var(--butter); overflow: hidden; isolation: isolate; }
  .face { display: inline-flex; align-items: center; gap: 12px; height: 64px; padding: 0 22px 0 18px; border-radius: 17px; font-size: 1.2rem; color: var(--ink); }
  .face b { font-weight: 700; }
  .face .big { font-size: 2.1rem; letter-spacing: 0.01em; }
  .face :global(svg) { width: 26px; height: 26px; }
  .more { display: inline-flex; align-items: center; gap: 4px; height: 52px; padding: 0 14px; border-radius: 14px; font-weight: 600; color: inherit; opacity: 0.85; }
  .more:hover { background: color-mix(in srgb, currentColor 10%, transparent); }
  .more :global(svg) { width: 18px; height: 18px; }
  .fill { position: absolute; inset: auto auto 0 0; height: 4px; background: var(--butter); z-index: -1; transition: width 0.25s linear; }
  .clock.running { background: var(--ink); color: var(--paper); box-shadow: none; }
  .clock.running .face { color: var(--paper); }
  .clock.paused .face .big { opacity: 0.6; }
  .clock.rang { background: var(--bay); box-shadow: none; }
  .clock.rang .face { color: var(--on-bay); }

  .uses { align-self: start; padding: 18px 20px 8px; border-radius: var(--r-l); background: var(--sunk); }
  .uses h2 { font: 700 0.85rem/1 var(--sans, inherit); letter-spacing: 0.06em; text-transform: uppercase; color: var(--ink-3); margin-bottom: 4px; }
  .uses li:last-child .ing { border-bottom: 0; }

  .center { display: grid; place-items: center; align-content: center; gap: 18px; height: 100%; text-align: center; padding: 24px; }
  .fin .row { display: flex; flex-wrap: wrap; justify-content: center; gap: 12px; margin-top: 10px; }

  .nav { display: flex; gap: 12px; padding: 10px clamp(12px, 3vw, 28px) calc(12px + env(safe-area-inset-bottom)); border-top: 1px solid var(--line); background: var(--paper); }
  .nav .btn { height: 58px; font-size: 1.1rem; border-radius: 18px; padding: 0 22px; }
  .nav .go { flex: 1; justify-content: center; }
  .nav .btn:disabled { opacity: 0.35; }
  .btn.lg { height: 52px; font-size: 1.05rem; padding: 0 22px; }
  .spin { width: 34px; height: 34px; border-radius: 50%; border: 3px solid var(--line-2); border-top-color: var(--bay); animation: spin 0.8s linear infinite; }
  @keyframes spin { to { transform: rotate(360deg); } }

  @media (min-width: 900px), (orientation: landscape) and (min-width: 640px) {
    .step:not(.solo) { grid-template-columns: minmax(0, 1.55fr) minmax(260px, 0.75fr); gap: clamp(28px, 5vw, 72px); }
    .uses { position: sticky; top: 0; }
    .nav { justify-content: space-between; }
    .nav .go { flex: 0 0 auto; min-width: 220px; }
  }
  @media (orientation: landscape) and (max-height: 500px) {
    .slide { padding-top: 12px; }
    .n { font-size: 2.4rem; margin-bottom: 6px; }
    .text { font-size: 1.35rem; }
    .nav .btn { height: 46px; }
  }
</style>
