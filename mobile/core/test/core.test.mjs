// Runs the built core.js the way the apps do: in a bare JavaScript context with nothing but the
// language (no Node, no DOM), calling FondCore.call with JSON text.
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';
import vm from 'node:vm';

const ctx = vm.createContext({});
vm.runInContext(readFileSync(new URL('../dist/core.js', import.meta.url), 'utf8'), ctx);
const call = (name, input) => JSON.parse(ctx.FondCore.call(name, JSON.stringify(input)));

const bread = {
  id: 1, title: 'Country loaf', tags: ['bread'], servings: 2, yield: '2 loaves', prepMin: 20, cookMin: 45, totalMin: 65,
  sourceUrl: '', extra: null,
  ingredients: [
    { text: 'Dough', h: true },
    { text: '4 cups all-purpose flour' },
    { text: '1 1/2 cups water' },
    { text: '2 teaspoons fine sea salt' },
    { text: '1 teaspoon instant yeast' },
  ],
  steps: [
    { text: 'Mix the flour, water, salt and yeast.' },
    { text: 'Bake at 450°F for 40 minutes.' },
  ],
};
const prefs = { system: 'original', weigh: false, fractions: true, temp: 'original', flour: 'spoon', nutrition: true };

test('reads a recipe as written', () => {
  const v = call('recipe', { recipe: bread, prefs });
  assert.equal(v.ingredients[0].h, true);
  assert.equal(v.ingredients[1].measure, '4 cups');
  assert.equal(v.ingredients[1].rest, 'all-purpose flour');
  assert.equal(v.stepTotal, 2);
  assert.deepEqual(v.facts.map((f) => f[0]), ['Prep', 'Cook', 'Total', 'Makes']);
  assert.equal(v.servingsText, '2 servings');
});

test('weighs flour the King Arthur way and works out baker’s percentages', () => {
  const v = call('recipe', { recipe: bread, prefs, system: 'metric', weigh: true });
  assert.equal(v.ingredients[1].measure, '480 g');
  assert.ok(v.baker, 'a bread with flour and water has a formula');
  assert.equal(v.baker.flour, 480);
  assert.equal(v.ingredients[1].pct, '100%');
  assert.ok(v.baker.figures.some(([k]) => k === 'Hydration'));
  assert.equal(v.counts.measurable, 4);
});

test('scales amounts and the yield', () => {
  const v = call('recipe', { recipe: bread, prefs, scale: 2 });
  assert.equal(v.ingredients[1].measure, '8 cups');
  assert.equal(v.yieldText, '4 loaves');
  assert.equal(v.servingsText, '4 servings');
});

test('finds timers, temperatures and the ingredients each step uses', () => {
  const v = call('recipe', { recipe: bread, prefs: { ...prefs, temp: 'C' } });
  const bake = v.steps[1];
  assert.ok(bake.tokens.some((t) => t.t === 'timer' && t.seconds === 2400));
  assert.ok(bake.tokens.some((t) => t.t === 'temp' && t.shown.includes('230')));
  assert.deepEqual(v.steps[0].uses, [1, 2, 3, 4]);
});

test('adds up the shopping list into aisles', () => {
  const items = [
    { id: 1, text: '1 cup all-purpose flour', checked: false, recipeId: null, recipeTitle: 'A', group: '' },
    { id: 2, text: '200 g all-purpose flour', checked: false, recipeId: null, recipeTitle: 'B', group: '' },
    { id: 3, text: '2 onions', checked: false, recipeId: null, recipeTitle: '', group: '' },
    { id: 4, text: 'milk', checked: true, recipeId: null, recipeTitle: '', group: '' },
  ];
  const s = call('shopping', { items, prefs });
  const flour = s.aisles.find((a) => a.name === 'Baking').lines[0];
  assert.deepEqual(flour.ids, [1, 2]);
  assert.equal(flour.amount, '320 g');
  assert.equal(s.aisles.find((a) => a.name === 'Produce').lines[0].name, 'onions');
  assert.equal(s.done.length, 1);
});

test('shops for planned meals at the servings planned', () => {
  const out = call('planItems', { entries: [{ id: 9, recipeId: 1, servings: 4, onList: 1 }], recipes: { 1: bread }, prefs });
  assert.equal(out.items[0].text, '8 cups all-purpose flour');
  assert.equal(out.items[0].planId, 9);
  assert.deepEqual(out.replace, [9]);
});

test('hands over the food glyph rules and reports errors as JSON', () => {
  const rules = call('iconRules', {});
  assert.ok(rules.find((r) => r.name === 'pizza'));
  assert.ok(call('nope', {}).error);
  assert.ok(JSON.parse(ctx.FondCore.call('recipe', '{not json')).error);
});
