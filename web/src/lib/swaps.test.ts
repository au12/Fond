import { describe, expect, it } from 'vitest';
import foods from '../data/foods.json';
import { loadFoods } from './foods';
import { parseIngredient, show, weigh } from './ingredients';
import { applySwaps, describe as why, swapOptions, type Row } from './swaps';

loadFoods(foods as any);

const lines = (xs: string[]) => xs.map((t) => (t.startsWith('# ') ? { text: t.slice(2), h: true } : { text: t }));
const view = { scale: 1, system: 'original' as const, weigh: false, fractions: true };
/** What a row shows: its amount and name, as the recipe page would. */
const read = (r: Row, scale = 1) => {
  const s = show(r.p ?? parseIngredient(r.line.text), { ...view, scale });
  return `${s.measure} ${s.rest}`.trim();
};
const swap = (xs: string[], swaps: Record<string, string>) => applySwaps(lines(xs), swaps);

describe('what can be swapped', () => {
  it('offers salted butter for unsalted, and the reverse', () => {
    const o = swapOptions(lines(['1 cup unsalted butter, softened', '2 sticks salted butter', '1 cup butter', '2 cups flour']));
    expect(o.map((x) => [x.index, x.options.map((y) => y.id)])).toEqual([[0, ['salted']], [1, ['unsalted']]]);
  });

  it('offers nothing for lines without an amount or a recipe without swaps', () => {
    expect(swapOptions(lines(['Unsalted butter, for greasing', 'Salt to taste', '2 eggs']))).toEqual([]);
  });

  it('knows the other common swaps', () => {
    const ids = (t: string) => swapOptions(lines([t]))[0]?.options.map((x) => x.id) ?? [];
    expect(ids('1 tsp kosher salt')).toEqual(['salt-table', 'salt-dc', 'salt-morton']);
    expect(ids('1 tsp table salt')).toEqual(['salt-dc', 'salt-morton']);
    expect(ids('1 packet active dry yeast')).toEqual(['yeast-fresh', 'yeast-instant']);
    expect(ids('1 cup buttermilk')).toEqual(['soured-milk']);
    expect(ids('1 cup packed light brown sugar')).toEqual(['white-molasses']);
    expect(ids('2 cups self-rising flour')).toEqual(['ap-flour']);
    expect(ids('2 tbsp chopped fresh thyme')).toEqual(['herb-dried']);
    expect(ids('1 tsp dried oregano')).toEqual(['herb-fresh']);
    expect(ids('2 tsp yeast')).toEqual([]);
    expect(ids('1 tbsp flaky sea salt')).toEqual([]);
  });
});

describe('salted butter for unsalted', () => {
  const cookies = ['2 1/4 cups all-purpose flour', '1 tsp salt', '1 cup unsalted butter, softened', '3/4 cup sugar'];

  it('swaps the butter and takes its salt out of the salt', () => {
    const { rows, active } = swap(cookies, { '1 cup unsalted butter, softened': 'salted' });
    expect(active).toEqual([{ line: '1 cup unsalted butter, softened', summary: 'Salted butter for unsalted' }]);
    expect(read(rows[2])).toBe('1 cup salted butter, softened');
    expect(why(rows[2], view)).toBe('In place of unsalted butter.');
    // 227 g of salted butter brings 3.6 g of salt; a teaspoon of table salt is 6 g, so 2.4 g are left.
    const butter = weigh(parseIngredient('1 cup butter'))!.g;
    expect(butter * 0.016).toBeCloseTo(3.6, 1);
    expect(read(rows[1])).toBe('⅜ tsp salt');
    expect(why(rows[1], view)).toBe('Was 1 tsp. The salted butter brings about 3.6 g of salt.');
    expect(weigh(rows[1].p!)!.g).toBeCloseTo(6 - 3.6, 1);
  });

  it('keeps the amounts exact at other servings', () => {
    const { rows } = swap(cookies, { '1 cup unsalted butter, softened': 'salted' });
    expect(read(rows[1], 2)).toBe('¾ tsp salt');
    expect(why(rows[1], { ...view, scale: 2 })).toBe('Was 2 tsp. The salted butter brings about 7.3 g of salt.');
  });

  it('leaves the salt out when the butter brings as much', () => {
    const { rows } = swap(['2 cups flour', '1/2 tsp Diamond Crystal kosher salt', '1 cup unsalted butter'], { '1 cup unsalted butter': 'salted' });
    expect(rows[1].omit).toBe(true);
    expect(why(rows[1], view)).toMatch(/^Leave it out: the salted butter brings about 3\.6 g of salt, at least the 1\.4 g this called for\. It will taste a little saltier/);
  });

  it('only changes the salt beside the butter', () => {
    const { rows } = swap(['# For the crust', '1 cup flour', '1/4 tsp salt', '# For the filling', '4 tbsp unsalted butter', '1/2 tsp salt'], { '4 tbsp unsalted butter': 'salted' });
    expect(read(rows[2])).toBe('¼ tsp salt');
    expect(rows[5].changed).toBe(true);
    expect(read(rows[5])).toMatch(/salt$/);
    expect(weigh(rows[5].p!)!.g).toBeCloseTo(3 - 57 * 0.016, 0);
  });

  it('finds the salt when the headings only group the ingredients', () => {
    const recipe = ['# Butter', '180g unsalted butter (half for browning)', '12g nonfat dry milk powder', '# Sugar', '250g sugar', '# Dry', '250g AP flour', '5g fine sea salt', '# Finishing', 'Pinch of flaky sea salt, to finish'];
    const { rows } = swap(recipe, { '180g unsalted butter (half for browning)': 'salted' });
    expect(read(rows[1])).toBe('180g salted butter (half for browning)');
    expect(why(rows[1], view)).toBe('In place of unsalted butter.');
    // 180 g of salted butter brings 2.9 g of salt, so 2.1 g of the 5 g is left.
    expect(read(rows[7])).toBe('2.1 g fine sea salt');
    expect(why(rows[7], view)).toBe('Was 5g. The salted butter brings about 2.9 g of salt.');
    expect(rows[9].changed).toBeFalsy();
  });

  it('keeps a part of the recipe to itself', () => {
    const { rows } = swap(['# For the crust', '1 cup flour', '1/2 cup unsalted butter', '# For the filling', '1/2 tsp salt'], { '1/2 cup unsalted butter': 'salted' });
    expect(rows[4].changed).toBeFalsy();
    expect(why(rows[2], view)).toMatch(/no salt here to take out/);
    const frosting = swap(['2 cups flour', '1 tsp salt', '# Frosting', '1/2 cup unsalted butter', '2 cups powdered sugar'], { '1/2 cup unsalted butter': 'salted' }).rows;
    expect(frosting[1].changed).toBeFalsy();
  });

  it('says so when there is no salt to take out', () => {
    const { rows } = swap(['1 cup powdered sugar', '1/2 cup unsalted butter'], { '1/2 cup unsalted butter': 'salted' });
    expect(why(rows[1], view)).toBe('In place of unsalted butter. There is no salt here to take out, so this part will taste a little saltier.');
  });

  it('asks for a lighter hand when the salt is to taste', () => {
    const { rows } = swap(['1 lb pasta', '4 tbsp unsalted butter', 'Salt to taste'], { '4 tbsp unsalted butter': 'salted' });
    expect(why(rows[2], view)).toBe('Go lighter: the salted butter brings about 0.9 g of salt.');
  });

  it('leaves salt for finishing alone', () => {
    const { rows } = swap(['1 cup unsalted butter', '1 tsp salt', 'Flaky salt, for sprinkling'], { '1 cup unsalted butter': 'salted' });
    expect(rows[2].changed).toBeFalsy();
    expect(rows[1].changed).toBe(true);
  });

  it('follows the salt swap on the same line', () => {
    const { rows } = swap(['1 tsp Diamond Crystal kosher salt', '1/2 cup unsalted butter'], { '1 tsp Diamond Crystal kosher salt': 'salt-table', '1/2 cup unsalted butter': 'salted' });
    // 2.8 g of salt as table salt, less the 1.8 g in the butter.
    expect(weigh(rows[0].p!)!.g).toBeCloseTo(2.8 - 1.82, 1);
    expect(why(rows[0], view)).toMatch(/^In place of 1 tsp Diamond Crystal kosher salt\. The same weight .* Was ½ tsp\. The salted butter brings about 1\.8 g of salt\.$/);
  });

  it('ignores a swap for a line that has changed since', () => {
    const { rows, active } = swap(cookies, { '1 cup unsalted butter': 'salted' });
    expect(active).toEqual([]);
    expect(rows.every((r) => !r.changed)).toBe(true);
  });
});

describe('unsalted butter for salted', () => {
  it('adds the missing salt to the salt', () => {
    const { rows } = swap(['2 cups flour', '1/2 tsp salt', '1 cup salted butter'], { '1 cup salted butter': 'unsalted' });
    expect(read(rows[2])).toBe('1 cup unsalted butter');
    expect(weigh(rows[1].p!)!.g).toBeCloseTo(3 + 3.6, 1);
    expect(read(rows[1])).toBe('1⅛ tsp salt');
    expect(why(rows[1], view)).toBe('Was ½ tsp. This makes up the 3.6 g of salt that salted butter would have brought.');
  });

  it('adds a line of salt when the recipe has none', () => {
    const { rows } = swap(['1 cup powdered sugar', '2 sticks salted butter', '1 tsp vanilla extract'], { '2 sticks salted butter': 'unsalted' });
    expect(rows.map((r) => read(r))).toEqual(['1 cup powdered sugar', '2 sticks unsalted butter', '⅝ tsp salt', '1 tsp vanilla extract']);
    expect(rows[2]).toMatchObject({ added: true, key: 1.1 });
    expect(why(rows[2], view)).toBe('For the unsalted butter: the salt that salted butter would have brought.');
  });
});

describe('the other swaps', () => {
  it('measures salt for its grain', () => {
    const { rows } = swap(['1 tbsp Diamond Crystal kosher salt, plus more'], { '1 tbsp Diamond Crystal kosher salt, plus more': 'salt-table' });
    expect(read(rows[0])).toBe('1⅜ tsp table salt, plus more');
  });

  it('converts yeast by weight', () => {
    const { rows } = swap(['1 packet active dry yeast'], { '1 packet active dry yeast': 'yeast-instant' });
    expect(read(rows[0])).toBe('1¾ tsp instant yeast');
    expect(weigh(rows[0].p!)!.g).toBeCloseTo(5.6, 1);
    const fresh = swap(['2 1/4 tsp instant yeast'], { '2 1/4 tsp instant yeast': 'yeast-fresh' }).rows;
    expect(read(fresh[0])).toBe('17 g fresh yeast');
  });

  it('sours milk for buttermilk', () => {
    const { rows } = swap(['1 cup buttermilk', '1 egg'], { '1 cup buttermilk': 'soured-milk' });
    expect(rows.map((r) => read(r))).toEqual(['1 cup minus 1 tbsp milk', '1 tbsp lemon juice or white vinegar', '1 egg']);
    expect(rows.map((r) => r.key)).toEqual([0, 0.1, 1]);
    const metric = swap(['250 ml buttermilk'], { '250 ml buttermilk': 'soured-milk' }).rows;
    expect(metric.map((r) => read(r))).toEqual(['235 ml milk', '15 ml lemon juice or white vinegar']);
  });

  it('makes brown sugar from white sugar and molasses', () => {
    const { rows } = swap(['1 cup packed light brown sugar'], { '1 cup packed light brown sugar': 'white-molasses' });
    expect(rows.map((r) => read(r))).toEqual(['1 cup granulated sugar', '1 tbsp molasses']);
    const dark = swap(['1/2 cup dark brown sugar'], { '1/2 cup dark brown sugar': 'white-molasses' }).rows;
    expect(dark.map((r) => read(r))).toEqual(['½ cup granulated sugar', '1 tbsp molasses']);
  });

  it('makes self-rising flour', () => {
    const { rows } = swap(['2 cups self-rising flour, sifted'], { '2 cups self-rising flour, sifted': 'ap-flour' });
    expect(rows.map((r) => read(r))).toEqual(['2 cups all-purpose flour, sifted', '1 tbsp baking powder', '½ tsp salt']);
  });

  it('trades fresh and dried herbs three to one', () => {
    expect(read(swap(['2 tbsp chopped fresh thyme'], { '2 tbsp chopped fresh thyme': 'herb-dried' }).rows[0])).toBe('2 tsp dried thyme');
    expect(read(swap(['1 tsp dried oregano'], { '1 tsp dried oregano': 'herb-fresh' }).rows[0])).toBe('1 tbsp chopped fresh oregano');
  });
});
