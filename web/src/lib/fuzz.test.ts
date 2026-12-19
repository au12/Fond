import { describe, it, expect } from 'vitest';
import * as fc from 'fast-check';
import { parseIngredient, show, grams, formatNumber, withWeight, amountOf, toNumber } from './ingredients';
import { combine } from './shopping';
import { bakers } from './formula';
import { tokenize, clock, minutesLabel } from './steps';
import { saltFor } from './salt';
import { applySwaps, swapOptions, describe as describeSwap } from './swaps';
import { parsePasted, toLines, toRows } from './editor';
import { ingredientsByStep } from './stepIngredients';
import foods from '../data/foods.json';
import { loadFoods } from './foods';

loadFoods(foods as any);

const RUNS = Number(process.env.FUZZ_RUNS ?? 3000);

// Ingredient-ish text: pieces cooks really write, glued at random.
const piece = fc.constantFrom(
  '1', '2', '1/2', '1 1/2', '0', '1/0', '1 0/0', '0/0', '1,5', '1,000', '1.25', '½', '1½', '⅓', '2-3', '2 to 3', '1–2', '1 or 2', '99999999999999999999',
  'cup', 'cups', 'tbsp', 'T', 't', 'tsp', 'g', 'kg', 'oz', 'lb', 'ml', 'l', 'stick', 'pinch', 'can', 'quart', 'pint', 'fl oz',
  'flour', 'all-purpose flour', 'bread flour', 'sugar', 'brown sugar', 'butter', 'salted butter', 'unsalted butter', 'eggs', 'large eggs', 'egg yolks',
  'kosher salt', 'salt', 'milk', 'water', 'yeast', 'honey', 'lemon', 'onion', 'onions', 'chicken',
  'plus', 'minus', 'and', 'or', 'of', 'a', 'an', 'about', 'heaping', 'packed', 'juice of', 'zest of', 'x',
  '(', ')', '(14.5-ounce)', '(113 g)', '(300 g)', '/', ',', '-', ':', ' ', '  ', 'For the glaze', '#',
);
const ingredientText = fc.oneof(
  { weight: 4, arbitrary: fc.array(piece, { minLength: 1, maxLength: 9 }).map((a) => a.join(' ')) },
  { weight: 1, arbitrary: fc.string({ maxLength: 40 }) },
  { weight: 1, arbitrary: fc.string({ unit: 'grapheme', maxLength: 20 }) },
);
const opts = fc.record({
  scale: fc.oneof(fc.constantFrom(1, 0.5, 2, 3, 1 / 3, 0, 100), fc.double({ min: 0.01, max: 50, noNaN: true })),
  system: fc.constantFrom('original', 'metric', 'us') as fc.Arbitrary<'original' | 'metric' | 'us'>,
  weigh: fc.boolean(),
  fractions: fc.boolean(),
  flour: fc.constantFrom('spoon', 'dip') as fc.Arbitrary<'spoon' | 'dip'>,
});

const BAD = /NaN|Infinity|undefined|null|\[object/;
const finiteOrNull = (n: number | null | undefined) => n == null || Number.isFinite(n);

describe('fuzz: ingredient lines', () => {
  it('toNumber is finite', () => {
    fc.assert(fc.property(fc.string({ maxLength: 20 }), (s) => Number.isFinite(toNumber(s))), { numRuns: RUNS });
    for (const s of ['1 1/0', '1 0/0', '0/0', '1/0']) expect(Number.isFinite(toNumber(s)), s).toBe(true);
  });

  it('parse + show never throw and never print junk', () => {
    fc.assert(
      fc.property(ingredientText, opts, (text, o) => {
        const p = parseIngredient(text);
        expect(finiteOrNull(p.qty), `qty of ${JSON.stringify(text)}`).toBe(true);
        expect(finiteOrNull(p.qtyMax)).toBe(true);
        const s = show(p, o);
        for (const f of [s.measure, s.rest, s.also, s.from, s.basis]) expect(f, `${JSON.stringify(text)} ${JSON.stringify(o)}`).not.toMatch(BAD);
        expect(finiteOrNull(s.grams), `grams of ${JSON.stringify(text)}`).toBe(true);
        const g = grams(p, o.scale, o);
        expect(finiteOrNull(g), `grams() of ${JSON.stringify(text)}`).toBe(true);
        if (g != null) expect(g, `negative grams for ${JSON.stringify(text)}`).toBeGreaterThanOrEqual(0);
        const ww = withWeight(p, o);
        if (ww != null) expect(ww).not.toMatch(BAD);
        const a = amountOf(p);
        if (a) expect(Object.values(a).every(Number.isFinite)).toBe(true);
      }),
      { numRuns: RUNS },
    );
  });

  it('formatNumber is never junk', () => {
    fc.assert(fc.property(fc.double({ noNaN: false }), fc.boolean(), (n, f) => !BAD.test(formatNumber(n, f))), { numRuns: RUNS });
  });
});

const line = ingredientText.map((text) => ({ text, h: false }));
const lines = fc.array(fc.oneof({ weight: 6, arbitrary: line }, { weight: 1, arbitrary: fc.constantFrom({ text: 'For the dough', h: true }, { text: '', h: true }) }), { maxLength: 12 });
const stepText = fc.oneof(
  fc.array(fc.constantFrom('Bake', 'at', '350°F', '180°C', '350 F', 'for', '10', '10-12', 'minutes', 'min', '1 hour', '1½ hours', 'hours', 'seconds', 'overnight', 'the flour', 'eggs', 'butter', 'and', '1/0', '99999999999999999999', '-5', 'degrees'), { maxLength: 10 }).map((a) => a.join(' ')),
  fc.string({ maxLength: 40 }),
);

describe('fuzz: whole recipes', () => {
  it('shopping combine', () => {
    fc.assert(
      fc.property(fc.array(ingredientText, { maxLength: 10 }), opts, (texts, o) => {
        const items = texts.map((text, i) => ({ id: i, text, checked: false, recipeId: i % 3, recipeTitle: 'R', group: '' }));
        const out = combine(items, { ...o, system: o.system });
        for (const l of out) expect(JSON.stringify(l), JSON.stringify(texts)).not.toMatch(/NaN|Infinity/);
      }),
      { numRuns: RUNS },
    );
  });

  it('bakers formula', () => {
    fc.assert(
      fc.property(fc.array(ingredientText, { maxLength: 12 }), (texts) => {
        const b = bakers(texts.map(parseIngredient));
        expect(JSON.stringify(b), JSON.stringify(texts)).not.toMatch(/NaN|Infinity|null,"pct":-/);
      }),
      { numRuns: RUNS },
    );
  });

  it('steps tokenize / clock', () => {
    fc.assert(
      fc.property(stepText, fc.constantFrom('original', 'C', 'F') as fc.Arbitrary<'original' | 'C' | 'F'>, (t, temp) => {
        const toks = tokenize(t, temp);
        expect(JSON.stringify(toks), t).not.toMatch(/NaN|Infinity/);
        for (const k of toks as any[]) if (typeof k.seconds === 'number') expect(k.seconds, t).toBeGreaterThan(0);
      }),
      { numRuns: RUNS },
    );
    fc.assert(fc.property(fc.integer({ min: -1e6, max: 1e7 }), (n) => !BAD.test(clock(n)) && !BAD.test(minutesLabel(n))), { numRuns: RUNS });
  });

  it('salt, swaps, step links', () => {
    fc.assert(
      fc.property(lines, fc.array(stepText.map((text) => ({ text, h: false })), { maxLength: 6 }), fc.string({ maxLength: 20 }), opts, (ing, steps, title, o) => {
        const s = saltFor({ title, tags: [], ingredients: ing, extra: {} } as any, o);
        expect(JSON.stringify(s ?? {})).not.toMatch(/NaN|Infinity/);
        const offered = swapOptions(ing, o);
        const swaps: Record<string, string> = {};
        for (const x of offered) swaps[String(x.index)] = x.options[0].key ?? (x.options[0] as any).id;
        const { rows, active } = applySwaps(ing, swaps, o);
        expect(rows.length).toBeGreaterThanOrEqual(0);
        expect(JSON.stringify({ rows, active })).not.toMatch(/NaN|Infinity/);
        for (const r of rows) expect(describeSwap(r, o)).not.toMatch(BAD);
        const by = ingredientsByStep(ing, steps, o);
        expect(by.length).toBe(steps.length);
        for (const ixs of by) for (const i of ixs) expect(i >= 0 && i < ing.length).toBe(true);
      }),
      { numRuns: RUNS },
    );
  });

  it('editor paste round trip', () => {
    fc.assert(
      fc.property(fc.string({ maxLength: 200 }), fc.constantFrom('ingredient', 'step') as fc.Arbitrary<'ingredient' | 'step'>, (t, kind) => {
        const rows = parsePasted(t, kind);
        const back = toLines(toRows(toLines(rows)));
        expect(back).toEqual(toLines(rows));
        for (const r of back) expect(r.text.trim()).not.toBe('');
      }),
      { numRuns: RUNS },
    );
  });
});
