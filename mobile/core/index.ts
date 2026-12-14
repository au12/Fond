// Fond's shared core for the phone apps.
//
// The iPhone and Android apps draw every screen natively, but what an ingredient line means (its
// amount, unit, weight, the conversion to metric or US, baker's percentages, the timers and oven
// temperatures inside a step, the shopping list's totals) comes from the web app's own code in
// web/src/lib, bundled here. So a change to how Fond reads a recipe reaches the apps on their next
// build, and the three can never disagree.
//
// Everything goes in and comes out as JSON text: the iPhone runs this in JavaScriptCore, Android in
// QuickJS, and plain strings are the cheapest thing to pass across either bridge.

import foodsData from '../../web/src/data/foods.json';
import { FOOD_ICONS } from '../../web/src/lib/foodIcons';
import { loadFoods, setRules, type Rule } from '../../web/src/lib/foods';
import { bakers, ofFlour, percentText, roleLabel, sectionsOf } from '../../web/src/lib/formula';
import { formatNumber, parseIngredient, show, withWeight, type DisplayOptions, type System } from '../../web/src/lib/ingredients';
import { NUTRIENTS, fmt, nutritionOf } from '../../web/src/lib/nutrition';
import { saltFor } from '../../web/src/lib/salt';
import { AISLES, combine, type ShopItem } from '../../web/src/lib/shopping';
import { ingredientsByStep } from '../../web/src/lib/stepIngredients';
import { applySwaps, describe as swapNote, swapOptions, type Swaps } from '../../web/src/lib/swaps';
import { clock, minutesLabel, tokenize } from '../../web/src/lib/steps';
import type { Line, Recipe } from '../../web/src/lib/types';
import { weighOptionsFor } from '../../web/src/lib/weighing';

loadFoods(foodsData as any);

/** The reader's settings that change how a recipe reads (a subset of the web app's Prefs). */
interface Prefs {
  system?: System;
  weigh?: boolean;
  fractions?: boolean;
  temp?: 'original' | 'C' | 'F';
  flour?: 'spoon' | 'dip';
  nutrition?: boolean;
}

const clean = (s: string) => s.replace(/\*\*|__/g, '');
const g = (v: number) => (v >= 10 ? String(Math.round(v)) : String(+v.toFixed(v < 1 ? 2 : 1)));

/** The temperature unit steps are shown in: the reader's setting, or the one the units imply. */
function tempMode(pf: Prefs, system: System): 'original' | 'C' | 'F' {
  const temp = pf.temp ?? 'original';
  return temp === 'original' && system !== 'original' ? (system === 'metric' ? 'C' : 'F') : temp;
}

const BLANK_ING = {
  i: 0, h: false, text: '', measure: '', rest: '', also: '', converted: false, tip: '', measurable: false, weighed: false,
  grams: null as number | null, gramsText: '', basis: '', shop: '', pct: null as string | null, flour: false, role: null as string | null,
  /** Today's swaps: left out, added by a swap, changed by one, and why. */
  omit: false, added: false, changed: false, why: '',
};

/**
 * The key a row is ticked under. A recipe's own lines keep their index; a line a swap adds after line n
 * (the web app's key n.1, n.2) becomes 1000 + 10n + k, so the apps' integer ticks never collide.
 */
const tickKey = (key: number) => (Number.isInteger(key) ? key : 1000 + Math.floor(key) * 10 + Math.round((key % 1) * 10));

/** A step token in one shape: text, a timer (seconds) or a temperature (shown, converted). */
const token = (t: ReturnType<typeof tokenize>[number]) => ({
  t: t.t, v: t.v, seconds: t.t === 'timer' ? t.seconds : 0, shown: t.t === 'temp' ? t.shown : '', converted: t.t === 'temp' ? t.converted : false,
});

interface RecipeIn {
  recipe: Recipe;
  prefs: Prefs;
  /** 1 is the recipe as written. */
  scale?: number;
  /** The units chosen on the recipe page; defaults to the reader's setting. */
  system?: System;
  /** Whether "Weigh" is switched on; defaults to the reader's setting. */
  weigh?: boolean;
  /** Ingredients swapped for today: the line as written → the swap's id (see web/src/lib/swaps.ts). */
  swaps?: Swaps;
}

/** Everything the recipe page and cook mode show, worked out for one reader at one scale. */
function recipe(input: RecipeIn) {
  const r = input.recipe;
  const pf = input.prefs ?? {};
  const scale = input.scale && input.scale > 0 ? input.scale : 1;
  const system: System = input.system ?? pf.system ?? 'original';
  const weighing = input.weigh ?? !!pf.weigh;
  const wopts = weighOptionsFor(r, { flour: pf.flour ?? 'spoon' }, true);
  const opts: DisplayOptions = { scale, system, weigh: weighing, fractions: pf.fractions ?? true, ...wopts };
  const lines: Line[] = r.ingredients ?? [];
  // The ingredients as they read with today's swaps; everything below works from these rows.
  const swapped = applySwaps(lines, input.swaps, wopts);
  const rows = swapped.rows;
  const parsed = rows.map((x) => (x.line.h || x.omit || !x.line.text.trim() ? null : (x.p ?? parseIngredient(x.line.text))));
  const counted = rows.filter((x) => !x.omit).map((x) => x.line);
  const items = parsed.filter((p) => p != null);
  const bake = bakers(items, {
    ...wopts, roles: r.extra?.roles, flourLines: r.extra?.flour, starter: r.extra?.starter,
    sections: sectionsOf(counted), title: `${r.title} ${(r.tags ?? []).join(' ')}`,
  });
  const canBake = bake.flour > 0 && bake.rows.filter((x) => x.grams != null).length >= 2;
  const salt = saltFor(r, { flour: wopts.flour, fixes: r.extra?.fixes });

  let measurable = 0;
  let weighed = 0;
  let writable = 0;
  let tiny = false;
  for (const l of lines) if (!l.h && l.text.trim() && withWeight(parseIngredient(l.text), wopts) != null) writable++;
  const ingredients = rows.map((x, k) => {
    const l = x.line;
    const i = tickKey(x.key);
    const p = parsed[k];
    const swap = { omit: !!x.omit, added: !!x.added, changed: !!x.changed, why: x.why.length ? swapNote(x, opts) : '' };
    if (x.omit) {
      const s = show(x.p ?? parseIngredient(l.text), opts);
      return { ...BLANK_ING, ...swap, i, text: l.text, measure: s.measure, rest: s.rest };
    }
    // Every line has the same shape, so the apps can decode it without optionals.
    if (!p) return { ...BLANK_ING, i, h: !!l.h, text: l.text };
    const s = show(p, opts);
    const w = show(p, { ...opts, system: 'metric', weigh: true });
    if (w.measurable) measurable++;
    if (w.weighed) weighed++;
    if (w.estimated && w.grams != null && w.grams < 2) tiny = true;
    const row = bake.rows[items.indexOf(p)];
    const tip = s.converted ? (s.estimated && s.basis ? `${s.from} · ${s.basis}` : `Converted from ${s.from}`) : '';
    return {
      i, h: false, text: l.text,
      measure: s.measure ? (s.estimated && s.approx ? '≈ ' : '') + s.measure : '',
      rest: s.rest,
      also: s.also ? (s.approx ? '≈ ' : '') + s.also : '',
      converted: s.converted,
      tip,
      measurable: s.measurable,
      weighed: s.weighed,
      /** Weight at this scale, metric, for the weights list. */
      grams: w.grams,
      gramsText: w.grams != null ? `${w.approx ? '≈ ' : ''}${g(w.grams)} g` : '',
      basis: w.match?.skip ? 'Left as written' : w.grams == null ? (w.measurable ? 'No weight yet' : '') : w.basis || 'Weighed as written',
      /** What goes on the shopping list for this line at this scale. */
      shop: (s.measure + ' ' + s.rest).trim(),
      pct: canBake && row && row.grams != null && row.role ? percentText(row.percent) : null,
      flour: !!row?.flour,
      role: row?.role ? roleLabel(row.role) : null,
      ...swap,
    };
  });

  const temp = tempMode(pf, system);
  // A step that names an ingredient uses everything swapped in for it too.
  const named = ingredientsByStep(lines, r.steps ?? [], wopts);
  const uses = named.map((list) => rows.filter((x) => list.includes(Math.floor(x.key))).map((x) => tickKey(x.key)));
  let n = 0;
  let section = '';
  const steps = (r.steps ?? []).map((s, i) => {
    if (s.h) {
      section = s.text;
      return { i, h: true, n: 0, text: s.text, tokens: [], uses: [], section };
    }
    if (!s.text.trim()) return { i, h: false, n: 0, text: '', tokens: [], uses: [], section };
    n++;
    return { i, h: false, n, text: clean(s.text), tokens: tokenize(clean(s.text), temp).map(token), uses: uses[i] ?? [], section };
  });

  const servings = r.servings > 0 ? r.servings * scale : 0;
  let yieldText = r.yield ?? '';
  if (yieldText && scale !== 1 && r.servings) yieldText = yieldText.replace(/\d+(?:[.,]\d+)?/, formatNumber(r.servings * scale, true));
  const facts = ([['Prep', minutesLabel(r.prepMin)], ['Cook', minutesLabel(r.cookMin)], ['Total', minutesLabel(r.totalMin)], ['Makes', yieldText]] as [string, string][])
    .filter((f) => f[1]);

  let baker = null;
  if (canBake) {
    baker = {
      flour: Math.round(bake.flour * scale),
      total: Math.round(bake.total * scale),
      /** Unscaled, to turn a flour or total typed by the cook back into a scale. */
      flourBase: bake.flour,
      totalBase: bake.total,
      figures: [
        bake.hydration != null ? ['Hydration', `${Math.round(bake.hydration)}%`] : null,
        bake.groups.sugar > 0 ? ['Sugar', percentText(ofFlour(bake, bake.groups.sugar))] : null,
        bake.groups.fat > 0 ? ['Fat', percentText(ofFlour(bake, bake.groups.fat))] : null,
        bake.saltPercent != null ? ['Salt', `${salt && !r.extra?.salt ? '≈ ' : ''}${+bake.saltPercent.toFixed(1)}%`] : null,
      ].filter(Boolean),
      hasStarter: bake.hasStarter,
      starter: r.extra?.starter ?? 100,
      gap: !bake.complete
        ? 'Some of the flour has no weight yet, so these figures are too low.'
        : bake.missing.length
          ? `Left out, with no weight yet: ${bake.missing.slice(0, 3).join(', ')}${bake.missing.length > 3 ? ` and ${bake.missing.length - 3} more` : ''}.`
          : '',
    };
  }

  let nutrition = null;
  if (pf.nutrition !== false) {
    const nu = nutritionOf(swapped.active.length ? { ...r, ingredients: counted } : r, wopts);
    if (nu.counted > 0 && nu.coverage >= 0.5) {
      const row = (v: number[]) => NUTRIENTS.map((x, k) => ({ key: x.key, label: x.label, unit: x.unit, value: fmt(v[k], x.key) }));
      nutrition = {
        approx: nu.approx || nu.coverage < 0.97,
        servings: nu.servings,
        each: nu.each ? row(nu.each) : null,
        total: row(nu.total.map((x) => x * scale)),
        note: `Estimated from USDA FoodData Central for ${nu.counted} of ${nu.counted + nu.missed.length} measured ingredients${nu.coverage < 0.97 ? `, about ${Math.round(nu.coverage * 100)}% of the recipe by weight` : ''}.`,
      };
    }
  }

  return {
    scale, system, weigh: weighing, temp,
    ingredients, steps,
    stepTotal: n,
    counts: { measurable, weighed, writable },
    tinyWeights: weighing && tiny,
    servings,
    servingsText: servings ? `${formatNumber(servings, true)} ${servings === 1 ? 'serving' : 'servings'}` : `${formatNumber(scale, true)}× recipe`,
    scaleText: formatNumber(scale, true),
    yieldText, facts, baker, nutrition,
    /** The swaps on offer, line by line, and the ones in force. */
    swaps: swapOptions(lines, wopts).map((o) => ({ line: o.line, options: o.options.map((x) => ({ ...x, on: input.swaps?.[o.line] === x.id })) })),
    swapped: swapped.active,
    salt: salt ? { brand: r.extra?.salt ?? salt.brand ?? null, set: !!r.extra?.salt, facts: salt.facts ?? '', verdict: salt.verdict ?? '' } : null,
  };
}

/** The shopping list, added up and sorted into aisles. */
function shopping(input: { items: ShopItem[]; prefs: Prefs }) {
  const pf = input.prefs ?? {};
  const lines = combine(input.items ?? [], { system: pf.system ?? 'original', fractions: pf.fractions ?? true, weigh: !!pf.weigh, flour: pf.flour ?? 'spoon' });
  const out = (l: (typeof lines)[number]) => ({
    key: l.key, ids: l.items.map((i) => i.id), amount: (l.approx ? '≈ ' : '') + l.amount, name: l.name, text: l.text,
    checked: l.checked, aisle: l.aisle, from: l.from, manual: l.manual, count: l.items.length,
    /** The lines as they were added, for putting back after an undo. */
    items: l.items.map(({ text, recipeId, recipeTitle, group, checked }) => ({ text, recipeId, recipeTitle, group, checked })),
  });
  const todo = lines.filter((l) => !l.checked);
  return {
    aisles: AISLES.map((name) => ({ name, lines: todo.filter((l) => l.aisle === name).map(out) })).filter((a) => a.lines.length),
    done: lines.filter((l) => l.checked).map(out),
    total: lines.length,
  };
}

interface PlanEntry { id: number; recipeId: number | null; servings: number; onList: number }

/**
 * Shopping-list lines for planned meals, each scaled to the servings planned (the web app's shopFor).
 * `replace` lists meals already on the list, whose unticked lines the server swaps out.
 */
function planItems(input: { entries: PlanEntry[]; recipes: Record<string, Recipe>; prefs: Prefs }) {
  const items: { text: string; recipeId: number; recipeTitle: string; planId: number }[] = [];
  for (const e of input.entries) {
    const r = e.recipeId ? input.recipes[String(e.recipeId)] : null;
    if (!r) continue;
    const scale = e.servings > 0 && r.servings > 0 ? e.servings / r.servings : 1;
    const o: DisplayOptions = { scale, system: 'original', weigh: false, fractions: true, ...weighOptionsFor(r, { flour: input.prefs?.flour ?? 'spoon' }, true) };
    for (const l of r.ingredients) {
      if (l.h || !l.text.trim()) continue;
      const s = show(parseIngredient(l.text), o);
      items.push({ text: scale === 1 ? l.text : (s.measure + ' ' + s.rest).trim(), recipeId: r.id, recipeTitle: r.title, planId: e.id });
    }
  }
  return { items, replace: input.entries.filter((e) => e.onList > 0).map((e) => e.id) };
}

/** Which food glyph stands in for a recipe with no photo: regex sources the native side compiles once. */
function iconRules() {
  return FOOD_ICONS.map(([re, name]) => ({ pattern: re.source, name }));
}

type Fn = (input: any) => unknown;
const API: Record<string, Fn> = {
  recipe,
  shopping,
  planItems,
  iconRules,
  rules: (input: { rules: Rule[] }) => {
    setRules(input.rules ?? []);
    return { ok: true };
  },
  clock: (input: { seconds: number }) => clock(input.seconds),
  version: () => ({ foods: (foodsData as any).version }),
};

/**
 * The one entry point: FondCore.call("recipe", "{...}") returns JSON text. A failure comes back as
 * {"error": "..."} rather than an exception, so neither bridge has to catch anything.
 */
export function call(name: string, json: string): string {
  try {
    const fn = API[name];
    if (!fn) return JSON.stringify({ error: `No such function: ${name}` });
    return JSON.stringify(fn(json ? JSON.parse(json) : {}));
  } catch (e: any) {
    return JSON.stringify({ error: String(e?.stack ?? e) });
  }
}
