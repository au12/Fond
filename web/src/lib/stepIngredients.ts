// Which ingredients a step uses, so cook mode can show them beside it. A step names its ingredients by
// their plain noun ("whisk in the flour", "add the garlic"), so each ingredient is known by the last real
// word of its name and of the food it was matched to, and a step uses it when the step says that word.

import { lookup, parseIngredient, type WeighOptions } from './ingredients';
import type { Line } from './types';

const NOT_NOUNS = new Set([
  'fresh', 'large', 'small', 'medium', 'chopped', 'diced', 'minced', 'sliced', 'grated', 'ground', 'whole', 'dried', 'dry', 'raw', 'cooked',
  'unsalted', 'salted', 'softened', 'melted', 'cold', 'warm', 'hot', 'room', 'temperature', 'packed', 'divided', 'optional', 'finely', 'roughly',
  'thinly', 'boneless', 'skinless', 'extra', 'virgin', 'plain', 'all', 'purpose', 'light', 'dark', 'heavy', 'good', 'quality', 'about', 'plus',
  'more', 'for', 'and', 'or', 'the', 'of', 'to', 'taste', 'serving', 'garnish', 'cup', 'cups', 'tbsp', 'tsp', 'can', 'cans', 'jar', 'piece', 'pieces',
]);

const norm = (w: string) => {
  w = w.toLowerCase().replace(/[^a-z]/g, '');
  if (w.length > 4 && w.endsWith('ies')) return w.slice(0, -3) + 'y';
  if (w.length > 4 && /(oes|ches|shes|sses|xes)$/.test(w)) return w.slice(0, -2);
  if (w.length > 3 && w.endsWith('s') && !w.endsWith('ss')) return w.slice(0, -1);
  return w;
};

// Words that name a form, not a food: "chili powder" is known by "chili", and "powder" alone would also
// catch the baking powder. These are matched as the whole pair, or by the word before them.
const FORMS = new Set(['powder', 'sauce', 'juice', 'paste', 'extract', 'leave', 'leaf', 'flake', 'seed', 'zest']);
const WEAK = new Set(['baking', 'red', 'green', 'white', 'black', 'yellow', 'sweet', 'hot', 'brown', 'sea', 'kosher', 'fine', 'coarse']);
// What a recipe calls something by its kind: "toss with the pasta".
const KINDS: [RegExp, string][] = [
  [/^(spaghetti|tagliatelle|farfalle|penne|linguine|fettuccine|rigatoni|macaroni|orzo|bucatini|pappardelle|fusilli|orecchiette|noodle|lasagna|ziti|gnocchi)$/, 'pasta'],
  [/^(brioche|baguette|sourdough|ciabatta|challah|loaf|bun|roll)$/, 'bread'],
  [/berry$/, 'berry'],
  [/^(thigh|breast|drumstick|wing)$/, 'chicken'],
];

function keywords(text: string, food?: string): string[] {
  const out = new Set<string>();
  // "Rice flour, for dusting": what follows the comma is how it's used, not what it is.
  for (const name of [text.split(/,|\bfor\b|\bto (?:serve|finish|taste)\b/i)[0], food ?? '']) {
    const words = name.split(/[\s,()/-]+/).map(norm).filter((w) => w.length >= 3 && !NOT_NOUNS.has(w));
    if (!words.length) continue;
    const last = words[words.length - 1];
    const before = words[words.length - 2];
    if (FORMS.has(last) && before) {
      out.add(`${before} ${last}`);
      if (!WEAK.has(before)) out.add(before);
    } else {
      out.add(last);
      // Two-word names are often said by either word: "olive oil" → "oil", "parmesan cheese" → "parmesan".
      if (before && !WEAK.has(before)) out.add(before);
    }
  }
  for (const w of [...out]) for (const [re, kind] of KINDS) if (re.test(w)) out.add(kind);
  return [...out];
}

const EVERYTHING = /\b(everything|all (?:of )?the ingredients|(?:the )?remaining ingredients|the rest of the ingredients)\b/i;

/** For each step, the indexes of the ingredient lines it uses. */
export function ingredientsByStep(ingredients: Line[], steps: Line[], o: WeighOptions = {}): number[][] {
  const keys = ingredients.map((l) => {
    if (l.h || !l.text.trim()) return [];
    const p = parseIngredient(l.text);
    const m = lookup(p, o);
    return keywords(m.name || p.rest.split(',')[0], m.food?.n);
  });
  const seen = new Set<number>();
  return steps.map((s) => {
    if (s.h) return [];
    const list = s.text.split(/[^A-Za-z]+/).map(norm).filter(Boolean);
    const words = new Set(list);
    const text = ` ${list.join(' ')} `;
    const all = EVERYTHING.test(s.text);
    const hits: number[] = [];
    keys.forEach((k, i) => {
      if (!k.length) return;
      // "Mix everything" and "the remaining ingredients" mean all that hasn't been used yet.
      if (k.some((w) => (w.includes(' ') ? text.includes(` ${w} `) : words.has(w))) || (all && !seen.has(i))) hits.push(i);
    });
    hits.forEach((i) => seen.add(i));
    return hits;
  });
}
