// How a recipe is weighed for one reader: their flour habit, the recipe's source and its kosher salt.
// Kept free of Svelte state so the phone apps' shared core (mobile/core) can use it as it is.

import type { WeighOptions } from './ingredients';
import { saltFor } from './salt';
import type { Prefs, Recipe } from './types';

/**
 * Test kitchens that publish how they fill a cup of flour. A recipe from one of
 * them is weighed their way, whatever the reader's own habit: King Arthur
 * spoons and levels (120 g), America's Test Kitchen dips and sweeps (142 g).
 */
const HOUSES: [RegExp, 'spoon' | 'dip', string][] = [
  [/(^|\.)kingarthurbaking\.com$|(^|\.)kingarthurflour\.com$/, 'spoon', 'King Arthur Baking'],
  [/(^|\.)americastestkitchen\.com$|(^|\.)cooksillustrated\.com$|(^|\.)cookscountry\.com$/, 'dip', 'America’s Test Kitchen'],
];

export function houseFor(sourceUrl: string | undefined): { flour: 'spoon' | 'dip'; house: string } | null {
  if (!sourceUrl) return null;
  let host = '';
  try {
    host = new URL(sourceUrl).hostname.toLowerCase();
  } catch {
    return null;
  }
  const hit = HOUSES.find(([re]) => re.test(host));
  return hit ? { flour: hit[1], house: hit[2] } : null;
}

export type Weighable = Pick<Recipe, 'title' | 'tags' | 'ingredients' | 'extra'> & { sourceUrl?: string };

/**
 * Everything that decides how one recipe is weighed for one reader. `ready` says the dictionary is
 * loaded, so the kosher salt in the recipe can be judged. Pure, so the phone apps' core uses it too.
 */
export function weighOptionsFor(r: Weighable | null, pf: Pick<Prefs, 'flour'>, ready: boolean): WeighOptions {
  if (!r) return { flour: pf.flour };
  const base: WeighOptions = { flour: pf.flour, fixes: r.extra?.fixes, ...(houseFor(r.sourceUrl) ?? {}) };
  const said = r.extra?.salt;
  if (said) return { ...base, salt: { brand: said, sure: true } };
  const guess = ready ? saltFor(r, base) : null;
  return { ...base, salt: guess?.brand ? { brand: guess.brand, sure: false } : null };
}
