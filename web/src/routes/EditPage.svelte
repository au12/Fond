<script lang="ts">
  import { onDestroy } from 'svelte';
  import LineEditor from '../components/LineEditor.svelte';
  import ResolveSheet from '../components/ResolveSheet.svelte';
  import Sheet from '../components/Sheet.svelte';
  import TagInput from '../components/TagInput.svelte';
  import { api, del, get, img, post, put } from '../lib/api';
  import { toLines, toRows, type Row } from '../lib/editor';
  import { grow } from '../lib/grow';
  import { parseIngredient, show, type Parsed } from '../lib/ingredients';
  import { app, go, loadRecipes, oops, prefs, recipePath, toast } from '../lib/state.svelte';
  import { minutesLabel } from '../lib/steps';
  import { dict, ensureFoods, weighOptions } from '../lib/weigh.svelte';
  import { CircleHelp, ImagePlus, Loader, Trash } from '../lib/icons';
  import type { Line, Recipe } from '../lib/types';

  let { id }: { id: number } = $props();
  const q = new URLSearchParams(app.query);
  let loaded = $state(id === 0);
  let busy = $state(false);
  let title = $state(q.get('title') ?? '');
  let description = $state(q.get('description') ?? '');
  let sourceUrl = $state(q.get('sourceUrl') ?? '');
  let author = $state('');
  let yieldText = $state('');
  let prep = $state('');
  let cook = $state('');
  let total = $state('');
  let tags = $state<string[]>([]);
  let ings = $state<Row[]>(toRows([]));
  let steps = $state<Row[]>(toRows([]));
  let notes = $state('');
  let image = $state('');
  let file = $state<File | null>(null);
  let preview = $state('');
  let removeImage = $state(false);
  let original = $state.raw<Recipe | null>(null);
  let page: HTMLDivElement;
  let fileInput: HTMLInputElement;
  let titleInput = $state<HTMLInputElement>();
  let versionNote = $state('');
  let askNote = $state(false);
  let resolving = $state(false);
  let resolveLine = $state('');

  // Everything that can be typed here, as plain data: what "unsaved changes" is measured against,
  // and what is kept on the phone while a recipe is being edited.
  const snap = () => ({ title, description, sourceUrl, author, yieldText, prep, cook, total, tags: [...tags], notes, ings: toLines(ings), steps: toLines(steps) });
  type Snap = ReturnType<typeof snap>;
  function apply(s: Snap) {
    ({ title, description, sourceUrl, author, yieldText, prep, cook, total, notes } = s);
    tags = [...s.tags];
    ings = toRows(s.ings);
    steps = toRows(s.steps);
  }
  let clean = $state(JSON.stringify(snap()));
  const now = $derived(loaded ? JSON.stringify(snap()) : clean);
  const dirty = $derived(now !== clean || !!file || removeImage);

  // An edit that is interrupted (the phone drops the app, a stray swipe back) is kept and picked up again
  // the next time this recipe is edited, as long as the recipe itself has not changed in between.
  const draftKey = `fond:draft:${id || 'new'}`;
  let leaving = false;
  let draftTimer = 0;
  function keepDraft(cancelled = false) {
    try {
      if (now === clean) localStorage.removeItem(draftKey);
      else localStorage.setItem(draftKey, JSON.stringify({ v: 1, at: Date.now(), base: original?.updatedAt ?? 0, cancelled, s: JSON.parse(now) }));
    } catch {
      /* storage is full or turned off: editing still works */
    }
  }
  const dropDraft = () => {
    try {
      localStorage.removeItem(draftKey);
    } catch {
      /* nothing to drop */
    }
  };
  function pickUpDraft() {
    try {
      const d = JSON.parse(localStorage.getItem(draftKey) ?? 'null');
      if (!d) return;
      // One left behind by Cancel is only good for the few seconds its Undo is on screen.
      const stale = Date.now() - d.at > (d.cancelled ? 10e3 : 14 * 86400e3);
      if (d.v !== 1 || stale || d.base !== (original?.updatedAt ?? 0) || JSON.stringify(d.s) === clean) return dropDraft();
      const fresh = JSON.parse(clean) as Snap;
      apply(d.s);
      toast('Your unsaved changes are back', { ms: 8000, action: { label: 'Discard', run: () => apply(fresh) } });
    } catch {
      dropDraft();
    }
  }
  $effect(() => {
    now;
    if (!loaded || leaving) return;
    clearTimeout(draftTimer);
    draftTimer = window.setTimeout(() => keepDraft(), 400);
  });
  onDestroy(() => {
    clearTimeout(draftTimer);
    if (loaded && !leaving) keepDraft();
    if (preview) URL.revokeObjectURL(preview);
  });

  if (id) {
    get<Recipe>(`/recipes/${id}`)
      .then((r) => {
        original = r;
        apply({
          title: r.title, description: r.description, sourceUrl: r.sourceUrl, author: r.author, yieldText: r.yield,
          prep: minutesLabel(r.prepMin), cook: minutesLabel(r.cookMin), total: minutesLabel(r.totalMin),
          tags: r.tags, notes: r.notes, ings: r.ingredients, steps: r.steps,
        });
        image = r.image;
        clean = JSON.stringify(snap());
        loaded = true;
        pickUpDraft();
      })
      .catch(oops);
  } else if (!app.query) pickUpDraft();

  function minutes(s: string): number {
    s = s.trim().toLowerCase();
    if (!s) return 0;
    if (/^\d+$/.test(s)) return +s;
    let m = 0;
    for (const x of s.matchAll(/(\d+(?:\.\d+)?)\s*(h|m|d)/g)) m += +x[1] * (x[2] === 'h' ? 60 : x[2] === 'd' ? 1440 : 1);
    return Math.round(m);
  }

  // The weight Fond would give each ingredient, so a name it cannot place shows up while typing.
  ensureFoods();
  const parsedCache = new Map<string, Parsed>();
  function parsed(text: string): Parsed {
    let p = parsedCache.get(text);
    if (!p) {
      if (parsedCache.size > 400) parsedCache.clear();
      parsedCache.set(text, (p = parseIngredient(text)));
    }
    return p;
  }
  const weights = $derived.by(() => {
    dict.rev;
    const out = new Map<number, { grams: string; unknown: boolean }>();
    if (!dict.ready) return out;
    const lines = toLines(ings);
    const o = { scale: 1, system: 'metric' as const, weigh: true, fractions: true, ...weighOptions({ title, tags, ingredients: lines, extra: original?.extra, sourceUrl }, prefs()) };
    for (const r of ings) {
      const text = r.text.replace(/\s+/g, ' ').trim();
      if (r.h || !text) continue;
      const w = show(parsed(text), o);
      const grams = w.grams != null && (w.estimated || w.also) ? `${w.approx ? '≈ ' : ''}${w.grams >= 10 ? Math.round(w.grams) : +w.grams.toFixed(1)} g` : '';
      out.set(r.id, { grams, unknown: w.measurable && !w.weighed });
    }
    return out;
  });
  const unknown = $derived([...weights.values()].filter((w) => w.unknown).length);

  // Saving different ingredients or a different method starts a new version; other edits do not.
  const flat = (lines: Line[]) => lines.map((l) => (l.h ? '#' : '') + l.text.replace(/\s+/g, ' ').trim()).join('\n');
  const newVersion = $derived(!!original && loaded && (flat(toLines(ings)) !== flat(original.ingredients) || flat(toLines(steps)) !== flat(original.steps)));

  function pick(f: File | null | undefined) {
    if (!f || !f.type.startsWith('image/')) return;
    file = f;
    removeImage = false;
    if (preview) URL.revokeObjectURL(preview);
    preview = URL.createObjectURL(f);
  }

  /** How many it serves. A new number in "Makes" carries over when the two were saying the same thing. */
  function servingsNow(): number {
    const typed = parseFloat(yieldText) || 0;
    if (!original) return typed;
    if (yieldText.trim() === original.yield.trim()) return original.servings;
    const was = parseFloat(original.yield) || 0;
    return !original.servings || original.servings === was ? typed : original.servings;
  }

  // A save that makes a new version without a note asks for one first. The note stays optional:
  // saving from the prompt with the box left empty goes ahead as before.
  async function save(noteAsked = false) {
    if (busy || !loaded) return;
    if (!title.trim()) {
      titleInput?.focus();
      return toast('Give the recipe a title first', { bad: true });
    }
    if (newVersion && !versionNote.trim() && !noteAsked) {
      askNote = true;
      return;
    }
    busy = true;
    const servings = servingsNow();
    const body = {
      ...(original ?? {}),
      title, description, sourceUrl, author, tags, notes,
      sourceName: sourceUrl === original?.sourceUrl ? original?.sourceName ?? '' : (() => { try { return new URL(sourceUrl).hostname.replace(/^www\./, ''); } catch { return ''; } })(),
      yield: yieldText || (servings ? `${servings} servings` : ''),
      servings,
      prepMin: minutes(prep), cookMin: minutes(cook), totalMin: minutes(total),
      ingredients: toLines(ings), steps: toLines(steps),
      versionNote: newVersion ? versionNote.trim() : '',
    };
    try {
      const saved = id ? await put<Recipe>(`/recipes/${id}`, body) : await post<Recipe>('/recipes', body);
      if (file) {
        const fd = new FormData();
        fd.append('file', file);
        await api('POST', `/recipes/${saved.id}/image`, fd);
      } else if (removeImage && image) await del(`/recipes/${saved.id}/image`);
      leaving = true;
      clearTimeout(draftTimer);
      dropDraft();
      clean = now;
      file = null;
      removeImage = false;
      askNote = false;
      await loadRecipes();
      go(recipePath(saved), { replace: true });
      toast(id ? 'Changes saved' : 'Recipe saved');
    } catch (err) {
      oops(err);
    } finally {
      busy = false;
    }
  }

  /** Leaves without saving. What was typed is kept for a moment, so a slip of the thumb can be undone. */
  function cancel() {
    leaving = true;
    clearTimeout(draftTimer);
    if (now !== clean) {
      keepDraft(true);
      const back = app.path + app.query;
      const forget = setTimeout(dropDraft, 7500);
      toast('Changes discarded', { action: { label: 'Undo', run: () => { clearTimeout(forget); go(back); } } });
    } else dropDraft();
    if (history.length > 1) history.back();
    else go('/');
  }

  function key(e: KeyboardEvent) {
    if ((e.metaKey || e.ctrlKey) && e.key === 's') {
      e.preventDefault();
      save(askNote);
    }
  }
  // Return in a one-line box moves on to the next box instead of doing nothing (or, once, saving half a recipe).
  function next(e: KeyboardEvent) {
    const t = e.target;
    if (e.key !== 'Enter' || e.defaultPrevented || e.isComposing || !(t instanceof HTMLInputElement)) return;
    e.preventDefault();
    const fields = [...page.querySelectorAll<HTMLElement>('input:not([type=file]), textarea')].filter((el) => el.offsetParent);
    fields[fields.indexOf(t) + 1]?.focus();
  }
  function paste(e: ClipboardEvent) {
    const f = [...(e.clipboardData?.files ?? [])].find((x) => x.type.startsWith('image/'));
    if (f) pick(f);
  }
  // On a phone the keyboard would cover half the question; the note is one tap away instead.
  const pointer = matchMedia('(hover: hover) and (pointer: fine)').matches;
  const focusOnDesk = (node: HTMLElement) => {
    if (pointer) node.focus();
  };
  // A new recipe starts with the caret in its title.
  const focusIfNew = (node: HTMLInputElement) => {
    if (pointer && !id && !node.value) node.focus();
  };
</script>

<svelte:window onkeydown={key} onpaste={paste} onbeforeunload={(e) => dirty && e.preventDefault()} />

{#snippet weight(row: Row)}
  {@const w = weights.get(row.id)}
  {#if w?.unknown}
    <button type="button" class="wt none" onclick={() => { resolveLine = row.text.replace(/\s+/g, ' ').trim(); resolving = true; }} aria-label="Fond can’t weigh this yet. Tell it how." title="Fond can’t weigh this yet. Tell it how."><CircleHelp /></button>
  {:else if w?.grams}
    <span class="wt num">{w.grams}</span>
  {/if}
{/snippet}

<!-- svelte-ignore a11y_no_static_element_interactions -->
<div class="page edit" bind:this={page} onkeydown={next}>
  <div class="spread top">
    <h1 class="page-title">{id ? 'Edit recipe' : 'New recipe'}</h1>
    <div class="row">
      <button type="button" class="btn quiet" onclick={cancel}>Cancel</button>
      <button type="button" class="btn primary" onclick={() => save()} disabled={busy || !loaded}>{#if busy}<span class="spin" style="display:grid"><Loader /></span>{/if}Save</button>
    </div>
  </div>

  {#if loaded}
    <div class="grid2">
      <div class="stack">
        <label class="field"><span>Title</span><input class="input big serif" bind:this={titleInput} bind:value={title} placeholder="Grandma’s apple pie" enterkeyhint="next" use:focusIfNew /></label>
        <label class="field"><span>Description</span><textarea class="input" rows="2" use:grow={description} bind:value={description} placeholder="A line or two about the dish"></textarea></label>
        <div class="four">
          <label class="field"><span>Makes</span><input class="input" bind:value={yieldText} placeholder="12 cookies" enterkeyhint="next" /></label>
          <label class="field"><span>Prep</span><input class="input" bind:value={prep} placeholder="20 min" enterkeyhint="next" /></label>
          <label class="field"><span>Cook</span><input class="input" bind:value={cook} placeholder="1 hr 10 min" enterkeyhint="next" /></label>
          <label class="field"><span>Total</span><input class="input" bind:value={total} placeholder="optional" enterkeyhint="next" /></label>
        </div>
        <div class="field"><span>Tags</span><TagInput bind:tags /></div>
      </div>
      <div class="photo" class:has={preview || (image && !removeImage)} ondragover={(e) => e.preventDefault()} ondrop={(e) => { e.preventDefault(); pick(e.dataTransfer?.files[0]); }} role="presentation">
        {#if preview || (image && !removeImage)}
          <img src={preview || img(image)} alt="" />
          <div class="photo-actions">
            <button type="button" class="btn sm" onclick={() => fileInput.click()}><ImagePlus />Replace</button>
            <button type="button" class="btn sm danger" onclick={() => { file = null; preview = ''; removeImage = true; }}><Trash />Remove</button>
          </div>
        {:else}
          <button type="button" class="drop" onclick={() => fileInput.click()}><ImagePlus /><span>Add a photo</span><small class="deskonly">Choose, drop or paste an image</small></button>
        {/if}
        <input type="file" accept="image/*" hidden bind:this={fileInput} onchange={(e) => pick(e.currentTarget.files?.[0])} />
      </div>
    </div>

    <div class="cols">
      <section class="part" aria-label="Ingredients">
        <h2>Ingredients</h2>
        <LineEditor bind:rows={ings} kind="ingredient" aside={weight} />
        <p class="hint">
          {#if unknown}{unknown === 1 ? 'One ingredient has' : `${unknown} ingredients have`} no weight yet. Tap its <b>?</b> to tell Fond what it is.
          {:else}Write each one the way you’d say it. Drag the dots to reorder.{/if}
        </p>
      </section>
      <section class="part" aria-label="Method">
        <h2>Method</h2>
        <LineEditor bind:rows={steps} kind="step" />
        <p class="hint">Times like “45 minutes” become timers you can tap while cooking.</p>
      </section>
    </div>

    <label class="field"><span>Notes</span><textarea class="input" rows="3" use:grow={notes} bind:value={notes} placeholder="Substitutions, what to serve it with, what you’d change next time"></textarea></label>
    <div class="grid2 even">
      <label class="field"><span>Original link</span><input class="input" type="url" inputmode="url" autocapitalize="off" bind:value={sourceUrl} placeholder="https://…" enterkeyhint="next" /></label>
      <label class="field"><span>Author</span><input class="input" bind:value={author} enterkeyhint="done" /></label>
    </div>
  {:else}
    <div class="skel"></div>
  {/if}
</div>

<Sheet bind:open={askNote} title="What changed?" center>
  {#if original}
    <form class="stack" onsubmit={(e) => { e.preventDefault(); save(true); }}>
      <p class="muted">This becomes version {original.version + 1}. A short note makes the versions easy to tell apart later. It’s optional.</p>
      <input class="input" bind:value={versionNote} maxlength="120" placeholder="Less sugar, longer bake…" aria-label="What changed" enterkeyhint="done" use:focusOnDesk />
      <div class="ask">
        <button class="btn primary" disabled={busy}>{#if busy}<span class="spin" style="display:grid"><Loader /></span>{/if}{versionNote.trim() ? 'Save' : 'Save without a note'}</button>
        <button type="button" class="btn quiet" onclick={() => (askNote = false)}>Keep editing</button>
      </div>
    </form>
  {/if}
</Sheet>

<ResolveSheet bind:open={resolving} line={resolveLine} options={{ flour: prefs().flour }} />

<style>
  .edit { width: min(1040px, 100%); display: grid; gap: 22px; }
  .top { position: sticky; top: 64px; z-index: 10; padding: 8px 0; background: color-mix(in srgb, var(--paper) 92%, transparent); -webkit-backdrop-filter: blur(12px); backdrop-filter: blur(12px); }
  .grid2 { display: grid; grid-template-columns: minmax(0, 1fr) 300px; gap: 22px; align-items: start; }
  .grid2.even { grid-template-columns: 1fr 1fr; }
  .four { display: grid; grid-template-columns: 1.4fr 1fr 1fr 1fr; gap: 12px; }
  .big { font-size: 1.45rem; font-weight: 600; height: 54px; }
  .photo { position: relative; aspect-ratio: 4 / 3; border-radius: var(--r-l); overflow: hidden; background: var(--sunk); }
  .photo img { width: 100%; height: 100%; object-fit: cover; }
  .photo-actions { position: absolute; left: 10px; right: 10px; bottom: 10px; display: flex; gap: 8px; }
  .drop { width: 100%; height: 100%; display: grid; place-content: center; justify-items: center; gap: 6px; border: 1.5px dashed var(--line-2); border-radius: var(--r-l); color: var(--ink-2); font-weight: 600; transition: border-color 0.15s, background 0.15s; }
  .drop:hover { border-color: var(--bay); background: var(--wash); }
  .drop :global(svg) { width: 28px; height: 28px; color: var(--bay); }
  .drop small { font-weight: 400; color: var(--ink-3); }

  .cols { display: grid; grid-template-columns: minmax(0, 0.8fr) minmax(0, 1.2fr); gap: 22px; align-items: start; }
  .part { display: grid; gap: 8px; min-width: 0; }
  h2 { font: 600 1.35rem/1.2 var(--serif); letter-spacing: -0.01em; }
  .hint b { display: inline-grid; place-items: center; width: 17px; height: 17px; border-radius: 50%; background: var(--butter); color: #2a2508; font-size: 0.72rem; }
  .wt { flex: none; align-self: center; margin-left: 6px; font-size: 0.82rem; color: var(--ink-3); white-space: nowrap; }
  .wt.none { width: 34px; height: 46px; margin: 0; display: grid; place-items: center; color: #8a6d00; transition: transform 0.2s var(--spring); }
  :global([data-theme='dark']) .wt.none { color: var(--butter); }
  .wt.none:hover { transform: scale(1.12); }
  .wt.none :global(svg) { width: 18px; height: 18px; }
  .ask { display: flex; flex-direction: row-reverse; gap: 10px; }
  .skel { height: 50dvh; border-radius: var(--r-l); background: var(--sunk); animation: pulse 1.4s ease-in-out infinite; }
  @keyframes pulse { 50% { opacity: 0.5; } }

  @media (max-width: 820px) {
    .top { top: 54px; }
    .top .page-title { font-size: 1.6rem; }
    .grid2, .grid2.even, .cols { grid-template-columns: 1fr; }
    .four { grid-template-columns: 1fr 1fr; }
    .photo { order: -1; aspect-ratio: 2 / 1; }
    .photo:not(.has) { aspect-ratio: auto; height: 96px; }
    .drop { grid-auto-flow: column; gap: 10px; }
    .drop :global(svg) { width: 22px; height: 22px; }
  }
  @media (max-width: 640px) {
    /* Grams beside every line crowd a phone; only the lines Fond cannot weigh are marked there. */
    .wt:not(.none) { display: none; }
    .ask { flex-direction: column; }
    .ask .btn { height: 50px; font-size: 1rem; }
  }
</style>
