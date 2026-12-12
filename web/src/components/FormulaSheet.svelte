<script lang="ts">
  // The whole baker's formula: every group with its ingredients, their weights and their share of the
  // flour, the formula total, and the pairs a baker balances. Tapping an ingredient changes how it is counted.
  import Sheet from './Sheet.svelte';
  import { ROLES, ofFlour, percentText, tenderizers, tougheners, type Baker } from '../lib/formula';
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

  // The four figures a batter or a cookie dough is judged by. Each is a ratio of two weights, both as
  // shares of the flour, with the first as a percentage of the second. What is written beside them has
  // to hold for any recipe, so each says what higher and lower mean and, where it differs by what is
  // being made, what is usual for the common things. A yeast dough is judged by other things, so it
  // is not shown them.
  const part = (grams: number) => Math.round(ofFlour(bake, grams) ?? 0);
  const versus = (a: number, b: number) => ({ ratio: `${part(a)} : ${part(b)}`, pct: b > 0 ? percentText((a / b) * 100) : '' });
  const yeast = $derived(bake.hasStarter || bake.rows.some((r) => r.role === 'leaven' && /yeast/i.test(r.name)));
  const balance = $derived.by(() => {
    const { sugar, fat, egg, liquid } = bake.groups;
    if (yeast || (part(sugar) < 20 && part(fat) < 20)) return [];
    const p = bake.parts;
    return [
      {
        name: 'Tougheners to tenderizers', ...versus(tougheners(bake), tenderizers(bake)), show: true, sub: null,
        about: 'Flour, egg whites and milk solids against sugar, fat, yolks and leavening.',
        higher: 'Firmer and chewier', lower: 'More tender and crumbly',
        usual: 'Cookies and butter cakes: under 100%. Scones, biscuits and pastry: over.',
      },
      {
        name: 'Sugar to fat', ...versus(sugar, fat), show: sugar > 0 && fat > 0,
        about: '',
        higher: 'Crisper, browner, more spread', lower: 'Richer, softer and shorter',
        usual: 'Shortbread and pastry: under 100%. Drop cookies and most cakes: over.',
        sub: p.brownSugar > 0 && p.whiteSugar > 0 ? { name: 'Brown to white sugar', ...versus(p.brownSugar, p.whiteSugar), about: 'More brown sugar is chewier and moister.' } : null,
      },
      {
        name: 'Eggs to fat', ...versus(egg, fat), show: fat > 0, sub: null,
        about: 'Eggs give structure and hold the fat in the mix.',
        higher: 'Lighter and cakier', lower: 'Richer and denser',
        usual: 'Cakes: 100% or more, or the crumb turns greasy. Cookies and pastry: far lower.',
      },
      {
        name: 'Liquid to sugar', ...versus(liquid + egg, sugar), show: sugar > 0, sub: null,
        about: 'Eggs count as liquid. Sugar dissolves in it.',
        higher: 'Softer and moister', lower: 'Denser and crisper',
        usual: 'Cakes: 100% or more when sugar tops the flour. Cookies: far lower.',
      },
    ].filter((x) => x.show);
  });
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

    {#if balance.length}
      <section>
        <h3>Balance</h3>
        <p class="hint">Each figure is the first as a share of the second, so 100% means equal weights.</p>
        <div class="pairs">
          {#each balance as x (x.name)}
            <div class="pair">
              <p class="head"><span>{x.name}</span><b class="num">{x.ratio}{#if x.pct}<small>({x.pct})</small>{/if}</b></p>
              {#if x.about}<p class="about">{x.about}</p>{/if}
              <dl>
                <div><dt>Higher</dt><dd>{x.higher}</dd></div>
                <div><dt>Lower</dt><dd>{x.lower}</dd></div>
                <div><dt>Usual</dt><dd>{x.usual}</dd></div>
              </dl>
              {#if x.sub}
                <div class="sub">
                  <p class="head"><span>{x.sub.name}</span><b class="num">{x.sub.ratio}<small>({x.sub.pct})</small></b></p>
                  <p class="about">{x.sub.about}</p>
                </div>
              {/if}
            </div>
          {/each}
        </div>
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
    <p class="hint">Each percentage is the ingredient’s weight divided by the flour’s, times 100. All the flour together is 100%, so a formula adds up to more than 100.</p>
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
  .pairs { display: grid; gap: 10px; }
  .pair { display: grid; gap: 6px; padding: 12px 14px; border-radius: var(--r-m); background: var(--sunk); }
  .head { display: flex; justify-content: space-between; align-items: baseline; gap: 12px; }
  .head span { font-weight: 700; }
  .head b { font-weight: 700; white-space: nowrap; }
  .head b small { margin-left: 8px; font-size: 0.85rem; font-weight: 500; color: var(--ink-2); }
  .about { font-size: 0.86rem; color: var(--ink-2); line-height: 1.4; }
  .pair dl { display: grid; gap: 3px; }
  .pair dl div { display: grid; grid-template-columns: 52px minmax(0, 1fr); gap: 10px; font-size: 0.86rem; line-height: 1.4; }
  .pair dt { font-size: 0.74rem; font-weight: 700; letter-spacing: 0.03em; text-transform: uppercase; color: var(--ink-3); padding-top: 2px; }
  .pair dd { color: var(--ink-2); }
  .sub { display: grid; gap: 4px; margin-top: 4px; padding-top: 9px; border-top: 1px solid var(--line-2); }
  .sub .head span { font-weight: 600; font-size: 0.95rem; }
</style>
