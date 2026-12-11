<script lang="ts">
  // A recipe's ingredients or steps, edited where they stand: one row each, sections as rows of their
  // own. Return starts the next row, Backspace at the start of one joins it to the row above, a paste of
  // several lines becomes several rows, and the handle on the left drags a row (or a whole section).
  import { flushSync, onDestroy, type Snippet } from 'svelte';
  import { blockEnd, dragUnits, dropTarget, moveUnit, newRow, nudge, parsePasted, settleOffset, type Box, type Kind, type Row, type Unit } from '../lib/editor';
  import { grow } from '../lib/grow';
  import { toast } from '../lib/state.svelte';
  import { ArrowDown, ArrowUp, GripVertical, Plus, Trash, Type, X } from '../lib/icons';

  let { rows = $bindable(), kind, aside, onchange }: {
    rows: Row[];
    kind: Kind;
    /** Shown at the end of a row, before its remove button. */
    aside?: Snippet<[Row]>;
    onchange?: () => void;
  } = $props();

  const words = $derived(
    kind === 'ingredient'
      ? { one: 'ingredient', many: 'ingredients', first: '2 1/2 cups flour, sifted', next: 'Next ingredient', section: 'Section name, like “For the filling”' }
      : { one: 'step', many: 'steps', first: 'Heat the oven to 375°F.', next: 'Next step', section: 'Section name, like “Make the dough”' },
  );
  // Step numbers follow the order as it would be if a dragged step were let go now.
  const numbers = $derived.by(() => {
    const here = rows.map((_, i) => i);
    const order = drag ? moveUnit(here, drag.units, drag.u, drag.t) : here;
    const out: number[] = [];
    let n = 0;
    for (const i of order) out[i] = rows[i].h ? 0 : ++n;
    return out;
  });

  let list = $state<HTMLDivElement>();
  let menu = $state(0);
  let menuUp = $state(false);
  const changed = () => onchange?.();

  /** Puts the caret in a row. The page is brought up to date first, so a row made a moment ago is there. */
  function focusRow(id: number, at: number | 'end' = 'end') {
    flushSync();
    const el = list?.querySelector<HTMLTextAreaElement>(`[data-id="${id}"] textarea`);
    if (!el) return;
    el.focus();
    const p = at === 'end' ? el.value.length : at;
    el.setSelectionRange(p, p);
  }

  // ---------------------------------------------------------------- typing
  /** Return: what follows the caret starts the next row. */
  function split(i: number, from: number, to: number) {
    const row = rows[i];
    if (!row.text.trim()) return; // one empty row is enough
    const before = row.text.slice(0, from).trimEnd();
    const after = row.text.slice(to).trimStart();
    const next = rows[i + 1];
    if (!after && next && !next.text.trim() && !next.h) {
      row.text = before;
      return focusRow(next.id, 0);
    }
    row.text = before;
    const made = newRow(after);
    rows.splice(i + 1, 0, made);
    changed();
    focusRow(made.id, 0);
  }

  /** Backspace at the very start: an empty row goes, and text joins the row above when they are the same kind. */
  function join(i: number) {
    const row = rows[i];
    const prev = rows[i - 1];
    if (!prev) {
      if (!row.text && rows.length > 1) {
        rows.splice(0, 1);
        changed();
        focusRow(rows[0].id, 0);
      }
      return;
    }
    if (row.text && prev.text && row.h !== prev.h) return focusRow(prev.id);
    const gap = row.text && prev.text && !/\s$/.test(prev.text) ? ' ' : '';
    const at = prev.text.length + gap.length;
    if (row.text) {
      prev.text += gap + row.text;
      if (!prev.text.trim()) prev.h = row.h;
    }
    rows.splice(i, 1);
    changed();
    focusRow(prev.id, at);
  }

  /** Several lines arriving in one row (a paste, or a keyboard that sends its own line breaks) become rows. */
  function spread(i: number, before: string, text: string, after: string) {
    const parts = parsePasted(text, kind);
    if (!parts.length) return false;
    const fresh = parts.map((p) => newRow(p.text, p.h));
    const tail = after.trim() ? [newRow(after.trim())] : [];
    if (before.trim()) {
      rows[i].text = before.trimEnd();
      rows.splice(i + 1, 0, ...fresh, ...tail);
    } else rows.splice(i, 1, ...fresh, ...tail);
    changed();
    focusRow(fresh[fresh.length - 1].id);
    return true;
  }

  let lastDelete = 0;
  function keydown(e: KeyboardEvent, i: number) {
    if (e.isComposing) return;
    const el = e.currentTarget as HTMLTextAreaElement;
    const atStart = el.selectionStart === 0 && el.selectionEnd === 0;
    if (e.key === 'Enter') {
      if (e.metaKey || e.ctrlKey) return;
      e.preventDefault();
      split(i, el.selectionStart, el.selectionEnd);
    } else if (e.key === 'Backspace' && atStart) {
      e.preventDefault();
      // A held key that has just emptied the row stops there instead of eating the rows above.
      if (!e.repeat && performance.now() - lastDelete > 160) join(i);
      lastDelete = performance.now();
    } else if (e.altKey && (e.key === 'ArrowUp' || e.key === 'ArrowDown')) {
      e.preventDefault();
      move(i, e.key === 'ArrowUp' ? -1 : 1, true);
    } else if (e.key === 'ArrowUp' && !e.shiftKey && atStart && i > 0) {
      e.preventDefault();
      focusRow(rows[i - 1].id);
    } else if (e.key === 'ArrowDown' && !e.shiftKey && el.selectionStart === el.value.length && i < rows.length - 1) {
      e.preventDefault();
      focusRow(rows[i + 1].id, 0);
    }
  }
  // Phone keyboards do not always send a key for Return or Backspace; they always say what they are about to do.
  function beforeinput(e: InputEvent, i: number) {
    const el = e.currentTarget as HTMLTextAreaElement;
    if (e.inputType === 'insertLineBreak' || e.inputType === 'insertParagraph') {
      e.preventDefault();
      split(i, el.selectionStart, el.selectionEnd);
    } else if (e.inputType === 'deleteContentBackward' && el.selectionStart === 0 && el.selectionEnd === 0) {
      e.preventDefault();
      if (performance.now() - lastDelete > 160) join(i);
      lastDelete = performance.now();
    }
  }
  function input(e: Event, i: number) {
    const el = e.currentTarget as HTMLTextAreaElement;
    const row = rows[i];
    if ((e as InputEvent).inputType?.startsWith('delete')) lastDelete = performance.now();
    if (el.value.includes('\n')) {
      // A line break that got past the two handlers above: treat it as Return, or as a paste when more follows.
      const cut = el.value.indexOf('\n');
      const head = el.value.slice(0, cut);
      const rest = el.value.slice(cut + 1);
      row.text = head;
      if (!rest.trim()) split(i, head.length, head.length);
      else if (!spread(i, head, rest, '')) changed();
      return;
    }
    row.text = el.value;
    // "# Filling" still makes a section, for anyone used to typing it. ("#10 can" stays an ingredient.)
    if (!row.h && /^#+\s*[^\d\s#]/.test(row.text)) {
      row.h = true;
      row.text = row.text.replace(/^#+\s*/, '');
    }
    changed();
  }
  function paste(e: ClipboardEvent, i: number) {
    const text = e.clipboardData?.getData('text/plain') ?? '';
    if (!text.trim().includes('\n')) return;
    const el = e.currentTarget as HTMLTextAreaElement;
    e.preventDefault();
    spread(i, el.value.slice(0, el.selectionStart), text, el.value.slice(el.selectionEnd));
  }

  // ---------------------------------------------------------------- adding, removing, changing
  function add(h: boolean) {
    const last = rows[rows.length - 1];
    if (last && !last.text.trim()) {
      last.h = h;
      return focusRow(last.id);
    }
    const made = newRow('', h);
    rows.push(made);
    changed();
    focusRow(made.id);
  }
  function remove(i: number) {
    menu = 0;
    const [gone] = rows.splice(i, 1);
    if (!rows.length) rows.push(newRow());
    changed();
    if (!gone.text.trim()) return;
    const label = gone.text.length > 28 ? gone.text.slice(0, 27).trimEnd() + '…' : gone.text;
    toast(`Removed “${label}”`, {
      action: {
        label: 'Undo',
        run: () => {
          rows.splice(Math.min(i, rows.length), 0, gone);
          changed();
        },
      },
    });
  }
  function toggleHeading(i: number) {
    menu = 0;
    rows[i].h = !rows[i].h;
    changed();
    focusRow(rows[i].id);
  }
  function sectionAbove(i: number) {
    menu = 0;
    const made = newRow('', true);
    rows.splice(i, 0, made);
    changed();
    focusRow(made.id);
  }
  function move(i: number, by: -1 | 1, keepFocus = false) {
    const id = rows[i].id;
    const caret = keepFocus ? ((document.activeElement as HTMLTextAreaElement | null)?.selectionStart ?? 'end') : 'end';
    const next = nudge(rows, i, by);
    menu = 0;
    if (next === rows) return;
    rows = next;
    changed();
    if (keepFocus) focusRow(id, caret);
  }
  function openMenu(id: number, grip: Element) {
    if (menu === id) return (menu = 0);
    menuUp = grip.getBoundingClientRect().bottom + 300 > innerHeight;
    menu = id;
  }

  // ---------------------------------------------------------------- dragging
  // The dragged row follows the finger; the rows it passes step aside by its height. Nothing is
  // reordered until it is let go, when every row is already drawn where the new order puts it.
  interface Drag { units: Unit[]; boxes: Box[]; unitOf: number[]; u: number; min: number; t: number; dy: number; settling: boolean }
  let drag = $state<Drag | null>(null);
  let fold = $state<{ start: number; end: number } | null>(null);
  let still = $state(false);
  let pending: { id: number; x: number; y: number; pid: number } | null = null;
  let startY = 0;
  let lastY = 0;
  let startScroll = 0;
  let frame = 0;
  let settle = 0;

  function gripDown(e: PointerEvent, id: number) {
    if (e.button !== 0 || drag) return;
    (e.currentTarget as HTMLElement).setPointerCapture(e.pointerId);
    pending = { id, x: e.clientX, y: e.clientY, pid: e.pointerId };
  }
  function gripMove(e: PointerEvent) {
    if (drag) {
      if (drag.settling) return;
      lastY = e.clientY;
      track();
    } else if (pending && e.pointerId === pending.pid && Math.hypot(e.clientX - pending.x, e.clientY - pending.y) > 6) begin(e);
  }
  function gripUp(e: PointerEvent) {
    if (drag) return drop();
    if (!pending) return;
    const { id } = pending;
    pending = null;
    openMenu(id, e.currentTarget as Element);
  }
  function gripCancel() {
    pending = null;
    if (drag && !drag.settling) finish(false);
  }

  function begin(e: PointerEvent) {
    const i = rows.findIndex((r) => r.id === pending!.id);
    pending = null;
    menu = 0;
    if (i < 0 || !list) return;
    // A section travels folded to its name, so it is a small thing to carry past the others.
    const end = blockEnd(rows, i);
    fold = end > i + 1 ? { start: i + 1, end } : null;
    flushSync();
    const els = [...list.children] as HTMLElement[];
    const { units, u, min } = dragUnits(rows, i);
    const boxes = units.map((un, k) => {
      const first = els[un.start];
      const last = k === u ? first : els[un.end - 1];
      return { top: first.offsetTop, height: last.offsetTop + last.offsetHeight - first.offsetTop };
    });
    const unitOf: number[] = [];
    units.forEach((un, k) => {
      for (let r = un.start; r < un.end; r++) unitOf[r] = k;
    });
    startY = lastY = e.clientY;
    startScroll = scrollY;
    drag = { units, boxes, unitOf, u, min, t: u, dy: 0, settling: false };
    document.documentElement.classList.add('dragging-line');
    navigator.vibrate?.(8);
    frame = requestAnimationFrame(edge);
  }

  function track() {
    const d = drag;
    if (!d) return;
    const b = d.boxes;
    const last = b[b.length - 1];
    const lo = b[d.min].top - b[d.u].top - 10;
    const hi = last.top + last.height - (b[d.u].top + b[d.u].height) + 10;
    d.dy = Math.max(lo, Math.min(hi, lastY - startY + scrollY - startScroll));
    d.t = dropTarget(b, d.u, d.dy, d.min);
  }

  // Near the top or bottom of the screen the page scrolls under the dragged row.
  function edge() {
    if (!drag || drag.settling) return;
    const top = 150;
    const bottom = innerHeight - (matchMedia('(max-width: 820px)').matches ? 110 : 50);
    const v = lastY < top ? -Math.min(18, 2 + (top - lastY) / 5) : lastY > bottom ? Math.min(18, 2 + (lastY - bottom) / 5) : 0;
    if (v) {
      const was = scrollY;
      scrollBy(0, v);
      if (scrollY !== was) track();
    }
    frame = requestAnimationFrame(edge);
  }

  function drop() {
    const d = drag!;
    if (d.settling) return;
    cancelAnimationFrame(frame);
    d.settling = true;
    d.dy = settleOffset(d.boxes, d.u, d.t);
    settle = window.setTimeout(() => finish(true), 180);
  }

  function finish(commit: boolean) {
    const d = drag;
    if (!d) return;
    cancelAnimationFrame(frame);
    clearTimeout(settle);
    // The new order is drawn in one go with the transforms gone, and without easing: nothing visibly moves.
    still = true;
    if (commit && d.t !== d.u) {
      rows = moveUnit(rows, d.units, d.u, d.t);
      changed();
    }
    drag = null;
    fold = null;
    flushSync();
    requestAnimationFrame(() =>
      requestAnimationFrame(() => {
        still = false;
        document.documentElement.classList.remove('dragging-line');
      }),
    );
  }

  function shift(i: number): number {
    const d = drag;
    if (!d) return 0;
    const k = d.unitOf[i];
    if (k === d.u) return d.dy;
    const h = d.boxes[d.u].height;
    return k > d.u && k <= d.t ? -h : k < d.u && k >= d.t ? h : 0;
  }

  onDestroy(() => {
    cancelAnimationFrame(frame);
    clearTimeout(settle);
    document.documentElement.classList.remove('dragging-line');
  });
</script>

<svelte:window
  onpointerdown={(e) => menu && !(e.target as Element).closest?.('.linemenu, .grip') && (menu = 0)}
  onkeydown={(e) => e.key === 'Escape' && (menu = 0)}
/>

<div class="box">
  <div class="lines" class:still bind:this={list} role="list">
    {#each rows as row, i (row.id)}
      {@const lifted = !!drag && drag.unitOf[i] === drag.u}
      {@const dy = shift(i)}
      <div
        class="line" class:h={row.h} class:lifted class:settling={lifted && drag?.settling} class:open={menu === row.id}
        hidden={!!fold && i >= fold.start && i < fold.end}
        style:transform={dy ? `translate3d(0, ${dy}px, 0)` : null}
        data-id={row.id} role="listitem"
      >
        <button
          type="button" class="grip" aria-haspopup="menu" aria-expanded={menu === row.id}
          aria-label={row.h ? 'Drag to move this section, or tap for more' : `Drag to move this ${words.one}, or tap for more`}
          onpointerdown={(e) => gripDown(e, row.id)} onpointermove={gripMove} onpointerup={gripUp} onpointercancel={gripCancel}
          onclick={(e) => e.detail === 0 && openMenu(row.id, e.currentTarget)}
          oncontextmenu={(e) => e.preventDefault()}
        ><GripVertical /></button>
        {#if kind === 'step' && !row.h}<span class="n serif num" aria-hidden="true">{numbers[i]}</span>{/if}
        <textarea
          rows="1" value={row.text} use:grow={row.text}
          placeholder={row.h ? words.section : rows.length === 1 ? words.first : words.next}
          aria-label={row.h ? 'Section name' : kind === 'step' ? `Step ${numbers[i]}` : 'Ingredient'}
          enterkeyhint="enter" spellcheck={kind === 'step' || row.h}
          onkeydown={(e) => keydown(e, i)} onbeforeinput={(e) => beforeinput(e, i)} oninput={(e) => input(e, i)} onpaste={(e) => paste(e, i)}
        ></textarea>
        {#if lifted && fold}
          <span class="count num">{fold.end - fold.start} {fold.end - fold.start === 1 ? words.one : words.many}</span>
        {:else}
          {#if !row.h}{@render aside?.(row)}{/if}
          <button type="button" class="x" tabindex="-1" onclick={() => remove(i)} aria-label={row.h ? 'Remove this section name' : `Remove this ${words.one}`}><X /></button>
        {/if}
        {#if menu === row.id}
          <div class="menu linemenu" class:up={menuUp} role="menu">
            <button type="button" role="menuitem" onclick={() => toggleHeading(i)}><Type />{row.h ? `Make it ${kind === 'step' ? 'a step' : 'an ingredient'}` : 'Make it a section name'}</button>
            {#if !row.h}<button type="button" role="menuitem" onclick={() => sectionAbove(i)}><Plus />Add a section above</button>{/if}
            <button type="button" role="menuitem" onclick={() => move(i, -1)}><ArrowUp />Move up</button>
            <button type="button" role="menuitem" onclick={() => move(i, 1)}><ArrowDown />Move down</button>
            <button type="button" role="menuitem" class="danger" onclick={() => remove(i)}><Trash />Remove</button>
          </div>
        {/if}
      </div>
    {/each}
  </div>
  <div class="adders">
    <button type="button" class="adder" onclick={() => add(false)}><Plus />Add {words.one}</button>
    <button type="button" class="adder quiet" onclick={() => add(true)}><Plus />Add section</button>
  </div>
</div>

<style>
  .box { background: var(--surface); border: 1px solid var(--line-2); border-radius: var(--r-m); }
  .lines { position: relative; }
  .line {
    position: relative; display: flex; align-items: flex-start; padding-right: 2px; background: var(--surface);
    border-bottom: 1px solid var(--line); transition: transform 0.18s var(--ease), background 0.15s;
  }
  .line:first-child { border-radius: calc(var(--r-m) - 1px) calc(var(--r-m) - 1px) 0 0; }
  .line:focus-within { background: color-mix(in srgb, var(--wash) 45%, var(--surface)); }
  .line.h { background: color-mix(in srgb, var(--sunk) 70%, var(--surface)); }
  .line.h:focus-within { background: var(--sunk); }
  .still .line, .line.lifted { transition: none; }
  .line.lifted { z-index: 5; background: var(--surface); border-bottom-color: transparent; border-radius: var(--r-m); box-shadow: var(--shadow-lg), inset 0 0 0 1px var(--line-2); }
  .line.lifted.settling { transition: transform 0.18s var(--ease), box-shadow 0.18s; box-shadow: var(--shadow), inset 0 0 0 1px var(--line-2); }

  .grip {
    flex: none; align-self: stretch; width: 36px; min-height: 46px; padding-top: 14px; display: grid; justify-items: center; align-items: start; color: var(--ink-3);
    cursor: grab; touch-action: none; user-select: none; -webkit-user-select: none; -webkit-touch-callout: none; transition: color 0.15s;
  }
  .grip:hover, .line.lifted .grip, .line.open .grip { color: var(--bay); }
  .grip :global(svg) { width: 18px; height: 18px; pointer-events: none; }
  .n {
    flex: none; width: 26px; height: 26px; margin: 10px 6px 0 0; border-radius: 50%; display: grid; place-items: center;
    background: var(--wash); color: var(--bay); font-size: 0.95rem; font-weight: 600;
  }
  textarea {
    flex: 1; min-width: 0; display: block; margin: 0; padding: 11px 4px 11px 0; border: 0; outline: 0; background: none; resize: none;
    font-size: 1rem; line-height: 1.5; border-radius: 0;
  }
  textarea::placeholder { color: var(--ink-3); }
  .line.h textarea { padding-top: 12px; font: italic 600 1.08rem/1.4 var(--serif); color: var(--ink-2); }
  .x { flex: none; width: 38px; height: 46px; display: grid; place-items: center; color: var(--ink-3); border-radius: 50%; transition: color 0.15s, transform 0.15s var(--ease); }
  .x:hover { color: var(--tomato); }
  .x:active { transform: scale(0.88); }
  .x :global(svg) { width: 16px; height: 16px; }
  .count { flex: none; align-self: center; margin-right: 12px; padding: 2px 10px; border-radius: 999px; background: var(--wash); font-size: 0.8rem; font-weight: 600; color: var(--bay); white-space: nowrap; }

  .linemenu { left: 6px; top: calc(100% - 4px); min-width: 230px; animation: rise 0.14s var(--ease); }
  .linemenu.up { top: auto; bottom: calc(100% - 4px); }

  .adders { display: flex; flex-wrap: wrap; gap: 2px; padding: 5px 6px; }
  .adder {
    display: inline-flex; align-items: center; gap: 6px; height: 40px; padding: 0 14px 0 10px; border-radius: 999px;
    font-size: 0.93rem; font-weight: 600; color: var(--bay); transition: background 0.15s, transform 0.15s var(--ease);
  }
  .adder.quiet { color: var(--ink-2); }
  .adder:hover { background: var(--wash); }
  .adder:active { transform: scale(0.97); }
  .adder :global(svg) { width: 17px; height: 17px; }

  /* While a row is being carried, nothing else on the page reacts to the finger. */
  /* Nor does the browser try to hold the page still around the rows as they change places: that is done here. */
  :global(.dragging-line), :global(.dragging-line *) { cursor: grabbing !important; user-select: none !important; -webkit-user-select: none !important; overflow-anchor: none !important; }
</style>
