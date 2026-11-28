import { describe, expect, it } from 'vitest';
import foods from '../data/foods.json';
import { loadFoods } from './foods';
import { ingredientsByStep } from './stepIngredients';

loadFoods(foods as any);
const L = (...t: string[]) => t.map((text) => ({ text }));

describe('ingredients for each step', () => {
  it('finds the ingredients a step names', () => {
    const ing = L('12 oz spaghetti', '1 lb large shrimp, peeled', '6 cloves garlic, sliced', '1/2 tsp red pepper flakes', '1/4 cup olive oil', '1 pint cherry tomatoes', '1/2 cup dry white wine', 'Parsley and lemon');
    const steps = L('Boil the spaghetti for 9 minutes.', 'Warm the oil with the garlic and pepper flakes, add the shrimp and cook 2 minutes per side.', 'Add the tomatoes and wine, simmer 3 minutes, then toss with the pasta.');
    expect(ingredientsByStep(ing, steps)).toEqual([[0], [1, 2, 3, 4], [0, 5, 6]]);
  });
  it('matches plurals and leaves headings out', () => {
    const ing = [{ text: 'For the dough', h: true }, { text: '500 g bread flour' }, { text: '2 large eggs' }, { text: '10 g fine sea salt' }];
    const steps = [{ text: 'Mix the flour and salt.' }, { text: 'Beat in the egg.' }, { text: 'Shape', h: true }];
    expect(ingredientsByStep(ing, steps)).toEqual([[1, 3], [2], []]);
  });
});

describe('ingredients said loosely', () => {
  it('reads “everything”, kinds and forms', () => {
    const ing = L('1 red onion', '1/2 cup vinegar', '1 tbsp sugar', '1 tsp chili powder', '1 tbsp garam masala', '2 cups raspberries', '3 cups chicken stock');
    const steps = L('Slice the onion.', 'Stir in the remaining ingredients.', 'Add the chili powder.', 'Top with the berries.', 'Add the stock.');
    const m = ingredientsByStep(ing, steps);
    expect(m[0]).toEqual([0]);
    expect(m[1]).toEqual([1, 2, 3, 4, 5, 6]);
    expect(m[2]).toEqual([3]);
    expect(m[3]).toEqual([5]);
    expect(m[4]).toEqual([6]);
  });
});
