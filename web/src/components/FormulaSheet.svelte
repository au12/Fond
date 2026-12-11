<script lang="ts">
  // The whole baker's formula: every group with its ingredients and its share of the flour, what the
  // mix really holds once butter, eggs and syrups are counted for what is in them, and the pairs a
  // baker balances. Tapping an ingredient changes how it is counted.
  import Sheet from './Sheet.svelte';
  import { ROLES, ofFlour, percentText, type Baker, type BakerRow } from '../lib/formula';
  import { formatNumber } from '../lib/ingredients';

  let {
    open = $bindable(false), bake, scale = 1, starter = 100, onrole,
  }: {
    open: boolean;
    bake: Baker;
    scale?: number;
    /** Hydration the starter is kept at, in percent. */
    starter?: number;
    /** Opens "How to count this" for a line, by its place among the ingredients. */
    onrole: (index: number) => void;
  } = $props();

  const g = (v: number) => {
    const x = v * scale;
    return x >= 10 ? String(Math.round(x)) : String(+x.toFixed(x < 1 ? 2 : 1));
  };
  const pct = (grams: number) => percentText(ofFlour(bake, grams));
  const indexed = $derived(bake.rows.map((r, i) => ({ r, i })).filter(({ r }) => r.grams != null && r.role));
  const groups = $derived(
    ROLES.filter((x) => x.role !== 'apart')
      .map((x) => ({ ...x, grams: x.role === 'flour' ? bake.flour : bake.groups[x.role], rows: indexed.filter(({ r }) => r.role === x.role) }))
      .filter((x) => x.rows.length || (x.role === 'flour' && bake.starterFlour > 0)),
  );
  const apart = $derived(indexed.filter(({ r }) => r.role === 'apart'));

  /** The lines that bring the most of something, largest first: "butter 146 g · whole egg 5 g". */
  function from(key: 'water' | 'fat' | 'sugar'): string {
    const rows = bake.rows.filter((r) => r[key] * scale >= 0.5).sort((a, b) => b[key] - a[key]);
    const shown = rows.slice(0, 4).map((r: BakerRow) => `${r.name.toLowerCase()} ${g(r[key])} g`);
    return shown.join(' · ') + (rows.length > 4 ? ` · ${rows.length - 4} more` : '');
  }
  const inside = $derived(
    ([['Water', 'water', 'Hydration: the liquids, and the water inside eggs, butter and syrups'], ['Fat', 'fat', 'Butter counts as the fat it holds, with the fat in eggs, milk and cream'], ['Sugar', 'sugar', 'Sugars whole, syrups less their water']] as const)
      .map(([label, key, what]) => ({ label, key, what, grams: bake[key] }))
      .filter((x) => x.grams * scale >= 0.5),
  );

  // Sugar against flour, fat against eggs, liquid against flour: the pairs a batter is balanced on.
  // A yeast dough is judged by other things, so it is not shown them.
  const part = (grams: number) => Math.round(ofFlour(bake, grams) ?? 0);
  const yeast = $derived(bake.hasStarter || bake.rows.some((r) => r.role === 'leaven' && /yeast/i.test(r.name)));
  const balance = $derived(!yeast && bake.groups.egg > 0 && (part(bake.groups.sugar) >= 20 || part(bake.groups.fat) >= 20));
</script>

<Sheet bind:open title="Baker’s formula">
  <div class="stack">
    <p class="muted small">Every ingredient as a share of the flour, the way a bakeshop writes a formula.{#if scale !== 1} Weights are for the amounts you are making now ({formatNumber(scale, true)}× the recipe).{/if}</p>

    <dl class="figs">
      <div><dt>Flour</dt><dd class="num">{g(bake.flour)} g</dd></div>
      <div><dt>Total</dt><dd class="num">{g(bake.total)} g</dd></div>
      <div title="Every percentage added up. The flour for any yield is the yield divided by this."><dt>Formula</dt><dd class="num">{bake.totalPercent != null ? Math.round(bake.totalPercent) + '%' : '–'}</dd></div>
    </dl>

    <section>
      <div class="table">
        {#each groups as x (x.role)}
          <div class="grp"><span>{x.group}</span><span class="num">{g(x.grams)} g</span><b class="num">{pct(x.grams)}</b></div>
          {#each x.rows as { r, i } (i)}
            <button class="ing" onclick={() => onrole(i)}>
              <span>{r.name}{#if r.chosen}<small>set by you</small>{/if}</span><span class="num">{g(r.grams!)} g</span><span class="num">{percentText(r.percent)}</span>
            </button>
          {/each}
          {#if x.role === 'flour' && bake.starterFlour > 0}
            <div class="ing still"><span>in the starter</span><span class="num">{g(bake.starterFlour)} g</span><span class="num">{pct(bake.starterFlour)}</span></div>
          {/if}
          {#if x.role === 'starter'}
            <p class="note">Kept at {Math.round(starter)}%: {g(bake.starterFlour)} g of it is flour and {g(x.grams - bake.starterFlour)} g water, counted with the rest.</p>
          {/if}
        {/each}
        <div class="grp total"><span>Total</span><span class="num">{g(bake.total)} g</span><b class="num">{bake.totalPercent != null ? Math.round(bake.totalPercent) + '%' : '–'}</b></div>
      </div>
      <p class="hint">Tap an ingredient to change how it is counted.</p>
    </section>

    {#if inside.length}
      <section>
        <h3>In the mix</h3>
        <p class="hint">Counted from what each ingredient holds, against the flour. This is the fair way to compare one recipe with another. Add-ins are left out.</p>
        <div class="inside">
          {#each inside as x (x.key)}
            <div title={x.what}>
              <b class="num">{pct(x.grams)}</b>
              <span><b>{x.label}</b> · <span class="num">{g(x.grams)} g</span></span>
              <small>{from(x.key)}</small>
            </div>
          {/each}
        </div>
      </section>
    {/if}

    {#if balance}
      <section>
        <h3>Balance</h3>
        <dl class="pairs">
          <div><dt>Sugar to flour</dt><dd class="num">{part(bake.groups.sugar)} : 100<small>({pct(bake.groups.sugar)})</small></dd></div>
          <div><dt>Fat to eggs</dt><dd class="num">{part(bake.groups.fat)} : {part(bake.groups.egg)}<small>({percentText((bake.groups.fat / bake.groups.egg) * 100)})</small></dd></div>
          <div><dt>Eggs and liquids to flour</dt><dd class="num">{part(bake.groups.egg + bake.groups.liquid)} : 100<small>({pct(bake.groups.egg + bake.groups.liquid)})</small></dd></div>
        </dl>
        <p class="hint">The pairs a baker weighs against each other, as weighed against the flour, with the first as a percentage of the second: sugar and fat make it tender, flour and eggs hold it up, and the flour has to take up the liquid. They are a way to judge a formula, not rules.</p>
      </section>
    {/if}

    {#if apart.length}
      <section>
        <h3>On the side</h3>
        <div class="table">
          {#each apart as { r, i } (i)}
            <button class="ing" onclick={() => onrole(i)}><span>{r.name}{#if r.chosen}<small>set by you</small>{/if}</span><span class="num">{g(r.grams!)} g</span><span class="num">–</span></button>
          {/each}
        </div>
        <p class="hint">Fillings, frostings, glazes and toppings are made alongside, so the formula leaves them out.</p>
      </section>
    {/if}

    {#if bake.missing.length}<p class="hint">Left out, with no weight yet: {bake.missing.join(', ')}.</p>{/if}
    <p class="hint">All the flour together is 100%, so a formula adds up to more than 100. What each ingredient holds comes from USDA figures: butter is about 81% fat and 16% water, a whole egg 76% water.</p>
  </div>
</Sheet>

<style>
  section { display: grid; gap: 8px; }
  h3 { font: 600 1.15rem/1.2 var(--serif); }
  .figs { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; padding: 12px 14px; border-radius: var(--r-m); background: var(--butter-soft); }
  .figs div { display: grid; gap: 2px; }
  .figs dt { font-size: 0.78rem; color: var(--ink-2); }
  .figs dd { font-size: 1.05rem; font-weight: 700; }
  .table { display: grid; }
  .grp, .ing { display: grid; grid-template-columns: minmax(0, 1fr) 74px 58px; align-items: baseline; gap: 8px; text-align: right; }
  .grp > :first-child, .ing > :first-child { text-align: left; }
  .grp { padding: 12px 2px 5px; border-bottom: 1px solid var(--line-2); font-weight: 700; }
  .grp span.num { font-weight: 500; color: var(--ink-2); }
  .grp.total { margin-top: 8px; padding-top: 10px; border-top: 2px solid var(--ink); border-bottom: 0; }
  .ing { width: 100%; padding: 7px 2px 7px 12px; border-bottom: 1px solid var(--line); font-size: 0.92rem; color: var(--ink-2); line-height: 1.3; transition: background 0.15s; }
  button.ing:hover { background: var(--sunk); }
  .ing > :last-child { color: var(--ink); font-weight: 600; }
  .ing.still { font-style: italic; }
  .ing small { margin-left: 8px; padding: 1px 7px; border-radius: 999px; background: var(--butter-soft); font-size: 0.72rem; font-weight: 600; font-style: normal; color: var(--ink-2); white-space: nowrap; }
  .note { padding: 6px 2px 0 12px; font-size: 0.82rem; color: var(--ink-3); }
  .hint { line-height: 1.45; }
  .inside { display: grid; }
  .inside > div { display: grid; grid-template-columns: 64px minmax(0, 1fr); gap: 0 12px; padding: 9px 2px; border-bottom: 1px solid var(--line); }
  .inside > div > b { grid-row: span 2; font: 600 1.45rem/1.15 var(--serif); letter-spacing: -0.01em; }
  .inside span { font-size: 0.92rem; color: var(--ink-2); }
  .inside span b { color: var(--ink); }
  .inside small { font-size: 0.8rem; color: var(--ink-3); line-height: 1.4; }
  .pairs { display: grid; }
  .pairs div { display: flex; justify-content: space-between; align-items: baseline; gap: 12px; padding: 7px 2px; border-bottom: 1px solid var(--line); }
  .pairs dt { font-size: 0.92rem; color: var(--ink-2); }
  .pairs dd { font-weight: 700; white-space: nowrap; }
  .pairs dd small { margin-left: 8px; font-size: 0.85rem; font-weight: 500; color: var(--ink-2); }
</style>
