import { describe, expect, it } from 'vitest';
import foods from '../data/foods.json';
import { loadFoods } from './foods';
import { bakers, percentText, sectionsOf, tenderizers, tougheners, type Baker, type Role } from './formula';
import { parseIngredient as p } from './ingredients';

loadFoods(foods as any);

const formula = (lines: string[], o: Parameters<typeof bakers>[1] = {}) => bakers(lines.map(p), o);
const pct = (b: Baker, grams: number) => +((grams / b.flour) * 100).toFixed(1);
const roles = (b: Baker) => b.rows.map((r) => r.role);
const row = (b: Baker, name: string) => b.rows.find((r) => r.name.includes(name))!;

// A brown butter chocolate chip cookie, written by weight.
const COOKIE = [
  '180g unsalted butter (half for browning)', '12g nonfat dry milk powder', '250g sugar', '25g golden syrup', '8g unsulphured molasses',
  '1 whole egg, beaten', '1 egg yolk', '12g cold water', '8g pure vanilla extract', '250g AP flour', '10g cornstarch', '2.5g baking soda',
  '5g fine sea salt', '100g semisweet chocolate chips', '100g 60–70% dark chocolate bar, chopped',
];

describe('roles', () => {
  it('reads each line of a cookie dough', () => {
    const b = formula(COOKIE);
    expect(roles(b)).toEqual(['fat', 'other', 'sugar', 'sugar', 'sugar', 'egg', 'egg', 'liquid', 'liquid', 'flour', 'other', 'leaven', 'salt', 'addin', 'addin']);
    expect(b.rows.every((r) => !r.chosen)).toBe(true);
  });
  it('tells liquids, fats and sugars apart in a bread and a cake', () => {
    const b = formula(['500 g bread flour', '300 g whole milk', '50 g honey', '40 g olive oil', '7 g instant yeast', '10 g salt', '2 large eggs', '100 g walnuts, chopped', '80 g raisins']);
    expect(roles(b)).toEqual(['flour', 'liquid', 'sugar', 'fat', 'leaven', 'salt', 'egg', 'addin', 'addin']);
    const c = formula(['200 g cake flour', '30 g cocoa powder', '120 g sour cream', '1 cup mashed bananas', '150 g blueberries', '1 cup shredded zucchini', '60 g cream cheese']);
    expect(roles(c)).toEqual(['flour', 'other', 'liquid', 'other', 'addin', 'other', 'other']);
  });
  it('counts whole-grain flours and meals as flour, and leaves starch and nut flour out', () => {
    const b = formula(['300 g bread flour', '100 g whole wheat flour', '50 g rye flour', '50 g cornmeal', '30 g cornstarch', '60 g almond flour', '40 g rolled oats']);
    expect(b.flour).toBe(500);
    expect(roles(b).slice(4)).toEqual(['other', 'other', 'other']);
  });
  it('falls back on the name for foods it does not know', () => {
    const b = formula(['250 g flour', '100 g oat drink', '80 g vegan block butter', '50 g date syrup', '120 g toffee chunks', '30 g hazelnut butter']);
    expect(roles(b)).toEqual(['flour', 'other', 'fat', 'sugar', 'addin', 'other']);
    expect(roles(formula(['250 g flour', '100 g kefir milk drink']))[1]).toBe('liquid');
  });
  it('folds chocolate in for cookies and melts it in for brownies', () => {
    const lines = ['150 g flour', '200 g dark chocolate', '170 g butter'];
    expect(roles(formula(lines, { title: 'Chocolate chunk cookies' }))[1]).toBe('addin');
    expect(roles(formula(lines, { title: 'Fudgy brownies' }))[1]).toBe('other');
    expect(roles(formula(['150 g flour', '200 g dark chocolate, melted'], { title: 'Cookies' }))[1]).toBe('other');
    expect(roles(formula(['150 g flour', '200 g dark chocolate chunks'], { title: 'Brownies' }))[1]).toBe('addin');
  });
});

describe('percentages', () => {
  it('measures everything against the flour, which is 100%', () => {
    const b = formula(COOKIE);
    expect(b.flour).toBe(250);
    expect(row(b, 'AP flour').percent).toBe(100);
    expect(row(b, 'butter').percent).toBe(72);
    expect(row(b, 'sugar').percent).toBe(100);
    expect(+row(b, 'yolk').percent!.toFixed(1)).toBe(6.8);
    expect(row(b, 'whole egg').percent).toBe(20);
    expect(percentText(row(b, 'baking soda').percent)).toBe('1%');
    expect(percentText(row(b, 'molasses').percent)).toBe('3.2%');
  });
  it('adds up each group as weighed, and the whole formula', () => {
    const b = formula(COOKIE);
    expect(pct(b, b.groups.sugar)).toBe(113.2);
    expect(pct(b, b.groups.fat)).toBe(72);
    expect(pct(b, b.groups.egg)).toBe(26.8);
    expect(pct(b, b.groups.liquid)).toBe(8);
    expect(pct(b, b.groups.addin)).toBe(80);
    expect(pct(b, b.groups.other)).toBe(8.8);
    expect(b.saltPercent).toBe(2);
    expect(b.total).toBe(1029.5);
    expect(+b.totalPercent!.toFixed(1)).toBe(411.8);
    // The groups are the formula: nothing counted twice, nothing dropped.
    expect(Object.values(b.groups).reduce((a, x) => a + x, 0)).toBeCloseTo(b.total, 6);
  });
  it('gives the flour for a yield from the formula total', () => {
    // Flour, sugar, butter and eggs in equal parts: a pound cake, 400% in all.
    const b = formula(['250 g cake flour', '250 g sugar', '250 g butter', '5 large eggs']);
    expect(b.totalPercent).toBe(400);
    expect(3000 / (b.totalPercent! / 100)).toBe(750);
  });
});

describe('hydration', () => {
  it('counts the water inside eggs, butter and syrups', () => {
    const b = formula(COOKIE);
    // 12 water + 4.2 vanilla + 38.1 egg + 8.9 yolk + 29.2 butter + 5.7 golden syrup + 1.8 molasses
    expect(Math.round(b.water)).toBe(100);
    expect(Math.round(b.hydration!)).toBe(40);
    expect(row(b, 'milk powder').water).toBe(0);
    expect(row(b, 'chocolate chips').water).toBe(0);
    expect(row(b, 'AP flour').water).toBe(0);
    expect(Math.round(formula(['500 g flour', '100 g honey']).water)).toBe(17);
  });
  it('counts milk as mostly water in a dough', () => {
    const water = formula(['500 g bread flour', '325 g water', '10 g salt']);
    const milk = formula(['500 g bread flour', '325 g whole milk', '10 g salt']);
    expect(water.hydration).toBe(65);
    expect(Math.round(milk.hydration!)).toBe(57);
    expect(pct(milk, milk.groups.liquid)).toBe(65);
  });
  it('leaves add-ins out of it', () => {
    const b = formula(['300 g flour', '200 g butter', '200 g walnuts', '150 g raisins', '200 g cheddar cheese, grated']);
    expect(Math.round(b.water)).toBe(32);
  });
});

describe('balance', () => {
  it('splits eggs into whites and yolks, and finds the milk solids, leavening and sugars', () => {
    const b = formula(COOKIE);
    // One whole egg (33 g white, 17 g yolk) and one yolk (17 g).
    expect(b.parts.whites).toBeCloseTo(33, 6);
    expect(b.parts.yolks).toBeCloseTo(34, 6);
    expect(b.parts.milkSolids).toBe(12);
    expect(b.parts.leavening).toBe(2.5);
    expect(b.parts.whiteSugar).toBe(250);
    expect(b.parts.brownSugar).toBe(0);
  });
  it('weighs tougheners against tenderizers', () => {
    const b = formula(COOKIE);
    // 250 flour + 33 whites + 12 milk powder, against 283 sugars + 180 butter + 34 yolks + 2.5 soda.
    expect(tougheners(b)).toBeCloseTo(295, 6);
    expect(tenderizers(b)).toBeCloseTo(499.5, 6);
    const c = formula(['250 g cake flour', '250 g sugar', '250 g butter', '5 large eggs']);
    expect(Math.round(tougheners(c))).toBe(415);
    expect(Math.round(tenderizers(c))).toBe(585);
  });
  it('tells brown sugar from white, and leaves yeast out of the leavening', () => {
    const b = formula(['270 g flour', '1 cup packed dark brown sugar', '1/2 cup granulated sugar', '3 egg whites', '7 g instant yeast', '5 g baking powder']);
    expect(Math.round(b.parts.brownSugar)).toBe(217);
    expect(Math.round(b.parts.whiteSugar)).toBe(99);
    expect(b.parts.whites).toBe(99);
    expect(b.parts.yolks).toBe(0);
    expect(b.parts.leavening).toBe(5);
  });
});

describe('starters', () => {
  it('splits a starter into flour and water', () => {
    const b = formula(['500 g bread flour', '375 g water', '10 g salt', '100 g sourdough starter']);
    expect(Math.round(b.flour)).toBe(550);
    expect(b.starterFlour).toBe(50);
    expect(Math.round(b.hydration!)).toBe(77);
    expect(+((b.starterFlour / b.flour) * 100).toFixed(1)).toBe(9.1);
    expect(Math.round(b.totalPercent!)).toBe(179);
    const stiff = formula(['500 g bread flour', '375 g water', '100 g sourdough starter'], { starter: 60 });
    expect(stiff.starterFlour).toBe(62.5);
  });
});

describe('what the cook says', () => {
  it('takes a role chosen for a line', () => {
    const b = formula(['300 g bread flour', '100 g rolled oats', '250 g water'], { roles: { '100 g rolled oats': 'flour' } });
    expect(b.flour).toBe(400);
    expect(b.rows[1].chosen).toBe(true);
    expect(b.rows[1].auto).toBe('other');
    const c = formula(['300 g flour', '150 g dark chocolate', '100 g butter'], { roles: { '150 g dark chocolate': 'other' } });
    expect(c.groups.other).toBe(150);
    expect(c.groups.addin).toBe(0);
  });
  it('ignores an old flour mark on an egg, a liquid, a fat or a sugar', () => {
    const marks = { '1 whole egg, beaten': true, '1 egg yolk': true, '250g sugar': true, '12g cold water': true };
    const b = formula(COOKIE, { flourLines: marks });
    expect(b.flour).toBe(250);
    expect(b.rows.every((r) => !r.chosen)).toBe(true);
  });
  it('keeps an old flour mark that could have been meant', () => {
    const b = formula(['300 g bread flour', '100 g rolled oats', '50 g cornstarch'], { flourLines: { '100 g rolled oats': true, '300 g bread flour': false } });
    expect(b.flour).toBe(100);
    expect(roles(b)).toEqual(['other', 'flour', 'other']);
    // A role chosen since wins over the old mark.
    const c = formula(['300 g bread flour', '100 g rolled oats'], { flourLines: { '100 g rolled oats': true }, roles: { '100 g rolled oats': 'addin' as Role } });
    expect(c.flour).toBe(300);
  });
});

describe('what is not the dough', () => {
  const CAKE = [
    { text: 'For the cake', h: true }, { text: '250 g cake flour' }, { text: '200 g sugar' }, { text: '120 g butter' }, { text: '2 large eggs' }, { text: '180 g milk' },
    { text: 'For the frosting', h: true }, { text: '225 g cream cheese' }, { text: '115 g butter' }, { text: '360 g powdered sugar' },
  ];
  const items = CAKE.filter((l) => !l.h).map((l) => p(l.text));
  it('leaves a frosting out of the formula', () => {
    expect(sectionsOf(CAKE)).toEqual(['For the cake', 'For the cake', 'For the cake', 'For the cake', 'For the cake', 'For the frosting', 'For the frosting', 'For the frosting']);
    const b = bakers(items, { sections: sectionsOf(CAKE) });
    expect(roles(b).slice(5)).toEqual(['apart', 'apart', 'apart']);
    expect(pct(b, b.groups.sugar)).toBe(80);
    expect(pct(b, b.groups.fat)).toBe(48);
    expect(b.total).toBe(850);
    expect(b.rows[5].percent).toBe(null);
    // Without the headings it would all be one batter.
    expect(pct(bakers(items), bakers(items).groups.sugar)).toBe(224);
  });
  it('lets a line be brought back in', () => {
    const b = bakers(items, { sections: sectionsOf(CAKE), roles: { '115 g butter': 'fat' } });
    expect(pct(b, b.groups.fat)).toBe(94);
  });
  it('treats the part with the flour as the formula when it is the only one', () => {
    const lines = [{ text: 'For the filling', h: true }, { text: '900 g apples, sliced' }, { text: '50 g sugar' }, { text: '1 tbsp all-purpose flour' },
      { text: 'For the crumble', h: true }, { text: '150 g all-purpose flour' }, { text: '100 g butter' }, { text: '80 g brown sugar' }];
    const b = bakers(lines.filter((l) => !l.h).map((l) => p(l.text)), { sections: sectionsOf(lines) });
    expect(b.flour).toBe(150);
    expect(roles(b)).toEqual(['apart', 'apart', 'apart', 'flour', 'fat', 'sugar']);
  });
  it('reads a wash or a finish from the line itself', () => {
    const b = formula(['500 g bread flour', '300 g milk', '1 egg, beaten, for the egg wash', '2 g flaky sea salt, to finish', '10 g salt']);
    expect(roles(b)).toEqual(['flour', 'liquid', 'apart', 'apart', 'salt']);
    expect(b.saltPercent).toBe(2);
  });
});
