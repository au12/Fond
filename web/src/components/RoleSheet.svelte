<script lang="ts">
  // "How to count this": what one ingredient line is in the baker's formula. Fond reads it from the
  // line; this is where the cook overrules it for the recipe.
  import Sheet from './Sheet.svelte';
  import { ROLES, percentText, roleLabel, type BakerRow, type Role } from '../lib/formula';
  import { Check } from '../lib/icons';

  let {
    open = $bindable(false), line, row, scale = 1, onpick,
  }: {
    open: boolean;
    /** The ingredient line as written. */
    line: string;
    row: BakerRow | null;
    scale?: number;
    /** Sets the line's role, or with null hands it back to Fond. */
    onpick: (role: Role | null) => void;
  } = $props();

  const g = (v: number) => (v >= 10 ? String(Math.round(v)) : String(+v.toFixed(v < 1 ? 2 : 1)));
  function pick(role: Role | null) {
    // Choosing what Fond reads anyway is the same as leaving it to Fond.
    onpick(role === row?.auto ? null : role);
    open = false;
  }
</script>

<Sheet bind:open title="How to count this">
  {#if row}
    <div class="stack">
      <p class="line serif">{line}</p>
      {#if row.grams != null}
        <p class="muted small"><b class="num">{g(row.grams * scale)} g</b>{#if row.percent != null}, <b class="num">{percentText(row.percent)}</b> of the flour{/if}. What it counts as decides which total it joins.</p>
      {/if}
      <div class="roles" role="radiogroup" aria-label="Count this as">
        <button class="role" role="radio" aria-checked={!row.chosen} onclick={() => pick(null)}>
          <span class="box" class:checked={!row.chosen}><Check /></span>
          <span class="grow"><b>Automatic</b><small>Fond reads this as: {roleLabel(row.auto).toLowerCase()}</small></span>
        </button>
        {#each ROLES as x (x.role)}
          {@const on = row.chosen && row.role === x.role}
          <button class="role" role="radio" aria-checked={on} onclick={() => pick(x.role)}>
            <span class="box" class:checked={on}><Check /></span>
            <span class="grow"><b>{x.label}</b>{#if x.hint}<small>{x.hint}</small>{/if}</span>
          </button>
        {/each}
      </div>
      <p class="hint">This is kept with the recipe, for everyone who cooks from it.</p>
    </div>
  {/if}
</Sheet>

<style>
  .line { font-size: 1.15rem; line-height: 1.4; font-style: italic; color: var(--ink-2); margin-top: -6px; }
  .muted b { color: var(--ink); }
  .roles { display: grid; }
  .role { display: flex; align-items: center; gap: 12px; padding: 9px 4px; text-align: left; border-bottom: 1px solid var(--line); line-height: 1.3; transition: background 0.15s; }
  .role:hover { background: var(--sunk); }
  .role .grow { display: grid; gap: 1px; }
  .role b { font-weight: 600; }
  .role small { font-size: 0.8rem; color: var(--ink-3); }
  .box { flex: none; width: 21px; height: 21px; border-radius: 50%; display: grid; place-items: center; box-shadow: inset 0 0 0 1.5px var(--line-2); color: transparent; transition: background 0.2s, box-shadow 0.2s, transform 0.25s var(--spring); }
  .box :global(svg) { width: 13px; height: 13px; stroke-width: 3; }
  .box.checked { background: var(--bay); box-shadow: none; color: var(--on-bay); transform: scale(1.06); }
</style>
