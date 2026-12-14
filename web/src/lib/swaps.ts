// Swapping an ingredient for today: what to do when the kitchen is out of what the recipe asks for.
// A swap never changes the recipe. It is kept with the cook's progress on the device, and it works out
// what else has to change: salted butter brings its own salt, so the recipe's salt goes down by as much;
// unsalted butter in place of salted puts that salt back.
//
// Everything here is pure (no Svelte, no browser), so the phone apps' core can call it as well.

import { foodById, type Match } from './foods';
import { OUTSIDE } from './formula';
import { lookup, metricVolume, metricWeight, parseIngredient, show, usVolume, weigh, type DisplayOptions, type Parsed, type WeighOptions } from './ingredients';
import type { Line } from './types';

/** Today's swaps for one recipe: the line as written → the swap chosen for it. */
export type Swaps = Record<string, string>;

export interface SwapOption {
  id: string;
  /** What the cook is using instead, for a button: "Salted butter". */
  label: string;
  /** The swap in a few words, for the list of what is swapped: "Salted butter for unsalted". */
  summary: string;
}

/** Why a row reads differently today. Kept as data so the amounts follow the servings. */
export type Why =
  | { t: 'for'; name: string }
  | { t: 'instead'; was: Parsed }
  | { t: 'less'; was: Parsed; g: number; by: string }
  | { t: 'more'; was: Parsed; g: number; by: string }
  | { t: 'omit'; g: number; had: number; by: string }
  | { t: 'saltier'; by: string }
  | { t: 'taste'; less: boolean; g: number; by: string }
  | { t: 'note'; text: string };

export interface Row {
  line: Line;
  /** Where ticks are kept: the line's index for the recipe's own lines, a fraction past it for a line a swap adds. */
  key: number;
  /** The line as Fond reads it, when a swap changed the amount more finely than the text can say. */
  p?: Parsed;
  /** Leave this one out today. */
  omit?: boolean;
  /** Added by a swap, not in the recipe. */
  added?: boolean;
  /** Swapped or changed today. */
  changed?: boolean;
  why: Why[];
}

/** One swap in force, for the summary above the ingredients. */
export interface Active {
  line: string;
  summary: string;
}

/** Salted butter is about 1.6 % salt: USDA lists 643 mg of sodium in 100 g. Brands run from about 1.2 % to 2 %. */
export const BUTTER_SALT = 0.016;
const TSP = 4.92892;
const TABLE_SALT = 1.2173; // g/ml
const YEAST = 0.6289; // g/ml, instant and active dry alike
// Yeast by weight, against fresh: active dry is half as much, instant 40 %.
const YEAST_RATIO = { fresh: 1, active: 0.5, instant: 0.4 } as const;
type Yeast = keyof typeof YEAST_RATIO;
const YEAST_NAME: Record<Yeast, string> = { fresh: 'fresh yeast', active: 'active dry yeast', instant: 'instant yeast' };
const YEAST_LABEL: Record<Yeast, string> = { fresh: 'Fresh yeast', active: 'Active dry yeast', instant: 'Instant yeast' };
const HERB = /\b(basil|parsley|thyme|oregano|rosemary|sage|dill|tarragon|marjoram|mint|cilantro|chives)\b/i;
const FINISHING = /\b(for (?:sprinkling|finishing|topping|garnish(?:ing)?|serving|the tops?|dusting)|to (?:finish|serve|sprinkle|garnish))\b/i;
const SELF_RISING = /self[\s-]?(?:rising|raising)\s+flour/i;
/** A heading that names a part of the recipe ("For the crust"), not a group of ingredients ("Dry", "Butter"). */
const PART = /^\s*(?:for|to make|make)\b/i;

type Salt = 'table' | 'dc' | 'morton';
const SALTS: Record<Salt, { food: string; name: string; label: string; short: string }> = {
  table: { food: 'salt', name: 'table salt', label: 'Table salt', short: 'table salt' },
  dc: { food: 'salt-dc', name: 'Diamond Crystal kosher salt', label: 'Diamond Crystal kosher', short: 'Diamond Crystal' },
  morton: { food: 'salt-morton', name: 'Morton kosher salt', label: 'Morton kosher', short: 'Morton kosher' },
};

// ------------------------------------------------------------------ amounts

/** A volume as a cook would measure it: spoons and cups, or millilitres for a metric recipe. */
function volumeText(ml: number, metric: boolean): string {
  if (metric) {
    const r = metricVolume(ml, null);
    return `${r.text} ${r.unit}`;
  }
  if (ml / TSP < 1 / 16) return 'a pinch of';
  const r = usVolume(ml, null, true);
  return `${r.text} ${r.unit}`;
}
function weightText(g: number): string {
  const r = metricWeight(g, null, true);
  return `${r.text} ${r.unit}`;
}
/** Parses a line and sets its amount exactly, so a swap carries no rounding into other servings. */
function exact(text: string, amount: { ml?: number; g?: number }): Parsed {
  const p = parseIngredient(text);
  if (amount.ml != null && p.unit?.kind === 'volume') p.qty = amount.ml / p.unit.base;
  else if (amount.g != null && p.unit?.kind === 'weight') p.qty = amount.g / p.unit.base;
  else return p;
  p.qtyMax = null;
  p.more = [];
  return p;
}
const metricLine = (p: Parsed) => p.unit?.system === 'metric';
/** Millilitres in a volume line (the middle of a range), with "plus 2 tablespoons". */
const mlOf = (p: Parsed) => ((p.qtyMax != null ? (p.qty! + p.qtyMax) / 2 : p.qty!) * p.unit!.base) + p.more.reduce((s, x) => s + x.qty * x.unit.base, 0);
/** The line's notes after its name: ", softened". */
const tail = (m: Match) => (m.notes && /^\s*[,(;]/.test(m.notes) ? m.notes : m.notes ? `, ${m.notes.trim()}` : '');

/** A line with its amount multiplied, kept exact underneath and tidy on top. */
function multiplied(p: Parsed, f: number, o: WeighOptions): { p: Parsed; text: string } {
  const s = show(p, { ...o, scale: f, system: 'original', weigh: false, fractions: true });
  const lead = p.prefix.trim();
  const head = lead && s.measure.startsWith(lead) ? s.measure.slice(lead.length).trim() : s.measure;
  const next: Parsed = {
    ...p,
    qty: p.qty! * f,
    qtyMax: p.qtyMax != null ? p.qtyMax * f : null,
    more: p.more.map((x) => ({ ...x, qty: x.qty * f })),
    alt: p.alt ? { ...p.alt, qty: p.alt.qty * f, qtyMax: p.alt.qtyMax != null ? p.alt.qtyMax * f : null } : null,
    head,
  };
  return { p: next, text: `${s.measure} ${s.rest}`.trim() };
}

// ------------------------------------------------------------------ the swaps Fond knows

interface Change {
  /** The line as it reads today. */
  text: string;
  p?: Parsed;
  why: Why[];
  /** Lines to add after it. */
  adds?: { text: string; p?: Parsed; why: Why[] }[];
  /** Salt the swap brings (+) or takes away (−), in grams, for the rest of the recipe to make up. */
  salt?: number;
  /** Who brings that salt, for the notes: "salted butter". */
  by?: string;
}

interface Kind {
  options(p: Parsed, m: Match, o: WeighOptions): SwapOption[];
  apply(id: string, p: Parsed, m: Match, o: WeighOptions): Change | null;
}

const butter: Kind = {
  options(p, m, o) {
    if (m.food?.id !== 'butter' || !weigh(p, o)) return [];
    if (/\bunsalted\b/i.test(p.rest)) return [{ id: 'salted', label: 'Salted butter', summary: 'Salted butter for unsalted' }];
    if (/\bsalted\b/i.test(p.rest)) return [{ id: 'unsalted', label: 'Unsalted butter', summary: 'Unsalted butter for salted' }];
    return [];
  },
  apply(id, p, m, o) {
    const w = weigh(p, o);
    if (!w) return null;
    const salt = w.g * BUTTER_SALT;
    if (id === 'salted') {
      const text = p.raw.replace(/\bunsalted\b/i, 'salted');
      // Keep the line's own key, so what Fond knows about it (its role, any correction) still applies.
      return { text, p: { ...parseIngredient(text), raw: p.raw }, why: [{ t: 'for', name: 'unsalted butter' }], salt, by: 'salted butter' };
    }
    const text = p.raw.replace(/\bsalted\b/i, 'unsalted');
    return { text, p: { ...parseIngredient(text), raw: p.raw }, why: [{ t: 'for', name: 'salted butter' }], salt: -salt, by: 'unsalted butter' };
  },
};

function saltKind(m: Match, o: WeighOptions): Salt | 'kosher' | null {
  const t = m.food?.c === 'salt' ? m.food.t : undefined;
  if (t === 'table' || t === 'dc' || t === 'morton') return t;
  if (t === 'kosher') return o.salt?.brand ?? 'kosher';
  return null;
}
const salts: Kind = {
  options(p, m, o) {
    const now = saltKind(m, o);
    if (!now || p.unit?.kind !== 'volume' || !weigh(p, o)) return [];
    const from = now === 'kosher' ? 'kosher salt' : SALTS[now].short;
    return (Object.keys(SALTS) as Salt[]).filter((k) => k !== now).map((k) => ({ id: `salt-${k}`, label: SALTS[k].label, summary: `${k === 'table' ? 'Table salt' : SALTS[k].short} for ${from}` }));
  },
  apply(id, p, m, o) {
    const to = SALTS[id.slice(5) as Salt];
    const w = weigh(p, o);
    const d = foodById(to?.food ?? '')?.d;
    if (!to || !w || !d) return null;
    const ml = w.g / d;
    const text = `${volumeText(ml, metricLine(p))} ${to.name}${tail(m)}`;
    return { text, p: exact(text, { ml }), why: [{ t: 'instead', was: p }, { t: 'note', text: `The same weight of salt, so it seasons the same.` }] };
  },
};

function yeastKind(p: Parsed, m: Match): Yeast | null {
  if (m.food?.id === 'yeast-fresh') return 'fresh';
  if (m.food?.id !== 'yeast') return null;
  if (/\bactive\b/i.test(p.rest)) return 'active';
  if (/instant|rapid|quick|bread machine|fast|easy|osmotolerant/i.test(p.rest)) return 'instant';
  return null;
}
const yeast: Kind = {
  options(p, m, o) {
    const now = yeastKind(p, m);
    if (!now || !weigh(p, o)) return [];
    return (Object.keys(YEAST_RATIO) as Yeast[]).filter((k) => k !== now).map((k) => ({ id: `yeast-${k}`, label: YEAST_LABEL[k], summary: `${YEAST_LABEL[k]} for ${YEAST_NAME[now]}` }));
  },
  apply(id, p, m, o) {
    const now = yeastKind(p, m);
    const to = id.slice(6) as Yeast;
    const w = weigh(p, o);
    if (!now || !w || !(to in YEAST_RATIO)) return null;
    const g = (w.g * YEAST_RATIO[to]) / YEAST_RATIO[now];
    let text: string;
    let q: Parsed;
    if (to === 'fresh') {
      text = `${weightText(g)} fresh yeast`;
      q = exact(text, { g });
    } else {
      text = `${volumeText(g / YEAST, metricLine(p))} ${YEAST_NAME[to]}`;
      q = exact(text, { ml: g / YEAST });
    }
    const tip =
      to === 'active' ? 'Dissolve it in some of the recipe’s warm liquid (about 105 °F / 40 °C) and let it foam for 5 to 10 minutes before mixing.'
      : to === 'fresh' ? 'Crumble it into some of the recipe’s lukewarm liquid and stir until it dissolves.'
      : 'It can go straight in with the flour, with no proofing. The dough may rise a little faster.';
    return { text, p: q, why: [{ t: 'instead', was: p }, { t: 'note', text: tip }] };
  },
};

const buttermilk: Kind = {
  options(p, m) {
    if (m.food?.id !== 'buttermilk' || p.qty == null || (p.unit?.kind !== 'volume' && p.unit?.kind !== 'weight')) return [];
    return [{ id: 'soured-milk', label: 'Milk and lemon juice', summary: 'Milk and lemon juice for buttermilk' }];
  },
  apply(_id, p, m) {
    const acid = 'lemon juice or white vinegar';
    const tip: Why = { t: 'note', text: 'Stir it into the milk and let it stand for 5 minutes, until it thickens a little.' };
    const why: Why[] = [{ t: 'for', name: 'buttermilk' }];
    if (p.unit!.kind === 'weight') {
      const g = weigh(p)!.g;
      const a = Math.max(5, Math.round(g / 16));
      return { text: `${weightText(g - a)} milk${tail(m)}`, why, adds: [{ text: `${weightText(a)} ${acid}`, why: [tip] }] };
    }
    const ml = mlOf(p);
    if (metricLine(p)) {
      const a = Math.max(5, Math.round(ml / 16 / 5) * 5);
      return { text: `${volumeText(ml - a, true)} milk${tail(m)}`, why, adds: [{ text: `${volumeText(a, true)} ${acid}`, why: [tip] }] };
    }
    // A tablespoon of acid in each cup, made up to the cup with milk.
    const tbsp = Math.max(Math.round((ml / 236.588) * 2) / 2, 1 / 3);
    const a = tbsp * 14.7868;
    return { text: `${volumeText(ml, false)} minus ${volumeText(a, false)} milk${tail(m)}`, why, adds: [{ text: `${volumeText(a, false)} ${acid}`, why: [tip] }] };
  },
};

const brownSugar: Kind = {
  options(p, m) {
    if (m.food?.id !== 'sugar-brown' || !/brown/i.test(p.rest) || p.qty == null || (p.unit?.kind !== 'volume' && p.unit?.kind !== 'weight')) return [];
    return [{ id: 'white-molasses', label: 'White sugar and molasses', summary: 'White sugar and molasses for brown sugar' }];
  },
  apply(_id, p, m) {
    const dark = /\bdark\b/i.test(p.rest);
    const tip: Why = { t: 'note', text: `Work it into the sugar with a fork, or add it with the wet ingredients. ${dark ? 'Twice the molasses makes it dark brown.' : ''}`.trim() };
    const why: Why[] = [{ t: 'for', name: dark ? 'dark brown sugar' : 'brown sugar' }];
    if (p.unit!.kind === 'weight') {
      const g = weigh(p)!.g;
      const mol = g * (dark ? 0.17 : 0.095);
      return { text: `${weightText(g - mol)} granulated sugar${tail(m)}`, why, adds: [{ text: `${weightText(mol)} molasses`, p: exact(`${weightText(mol)} molasses`, { g: mol }), why: [tip] }] };
    }
    // A cup of white sugar and a tablespoon of molasses (two for dark) for a cup of brown.
    const ml = mlOf(p);
    const mol = ml / (dark ? 8 : 16);
    const metric = metricLine(p);
    const text = `${volumeText(mol, metric)} molasses`;
    return { text: `${volumeText(ml, metric)} granulated sugar${tail(m)}`, why, adds: [{ text, p: exact(text, { ml: mol }), why: [tip] }] };
  },
};

const selfRising: Kind = {
  options(p, m, o) {
    if (m.food?.id !== 'flour-self' || !SELF_RISING.test(p.raw) || !weigh(p, o)) return [];
    return [{ id: 'ap-flour', label: 'All-purpose flour', summary: 'All-purpose flour for self-rising' }];
  },
  apply(_id, p, _m, o) {
    const text = p.raw.replace(SELF_RISING, 'all-purpose flour');
    // Leavened by the all-purpose flour going in: a cup of it is 120 g, a cup of self-rising flour less.
    const g = (weigh(parseIngredient(text), o) ?? weigh(p, o)!).g;
    // King Arthur: a cup (120 g) of all-purpose flour, 1½ tsp baking powder and ¼ tsp salt.
    const bpMl = (g / 120) * 1.5 * TSP;
    const saltMl = (g / 120) * 0.25 * TSP;
    const byWeight = p.unit?.kind === 'weight';
    const bp = byWeight ? `${weightText(bpMl * 0.9333)} baking powder` : `${volumeText(bpMl, metricLine(p))} baking powder`;
    const salt = byWeight ? `${weightText(saltMl * TABLE_SALT)} salt` : `${volumeText(saltMl, metricLine(p))} salt`;
    const mix: Why = { t: 'note', text: 'Whisk it into the flour so it is spread evenly.' };
    return {
      text,
      why: [{ t: 'for', name: 'self-rising flour' }],
      adds: [
        { text: bp, p: byWeight ? exact(bp, { g: bpMl * 0.9333 }) : exact(bp, { ml: bpMl }), why: [mix] },
        { text: salt, p: byWeight ? exact(salt, { g: saltMl * TABLE_SALT }) : exact(salt, { ml: saltMl }), why: [mix] },
      ],
    };
  },
};

function herbOf(p: Parsed, m: Match): { herb: string; dried: boolean } | null {
  if (p.unit?.kind !== 'volume' || p.qty == null) return null;
  const herb = p.rest.match(HERB)?.[1]?.toLowerCase();
  if (!herb) return null;
  if (m.food?.c === 'herb' && !/\bdried\b/i.test(p.rest)) return { herb, dried: false };
  if (m.food?.id === 'herbs-dried' && !/seasoning|herbes|mixed|italian/i.test(p.rest)) return { herb, dried: true };
  return null;
}
const herbs: Kind = {
  options(p, m) {
    const h = herbOf(p, m);
    if (!h) return [];
    return h.dried
      ? [{ id: 'herb-fresh', label: `Fresh ${h.herb}`, summary: `Fresh ${h.herb} for dried` }]
      : [{ id: 'herb-dried', label: `Dried ${h.herb}`, summary: `Dried ${h.herb} for fresh` }];
  },
  apply(id, p, m) {
    const h = herbOf(p, m);
    if (!h) return null;
    // A third as much dried as fresh.
    const ml = id === 'herb-dried' ? mlOf(p) / 3 : mlOf(p) * 3;
    const name = id === 'herb-dried' ? `dried ${h.herb}` : `chopped fresh ${h.herb}`;
    const text = `${volumeText(ml, metricLine(p))} ${name}`;
    const tip = id === 'herb-dried' ? 'A third as much, since dried herbs are stronger. Add them early so they have time to soften.' : 'Three times as much, since fresh herbs are milder. Stir them in near the end so they stay bright.';
    return { text, p: exact(text, { ml }), why: [{ t: 'instead', was: p }, { t: 'note', text: tip }] };
  },
};

const KINDS: Kind[] = [butter, salts, yeast, buttermilk, brownSugar, selfRising, herbs];

// ------------------------------------------------------------------ reading a recipe

/** The swaps on offer for each line that has any, by the line's index. */
export function swapOptions(lines: Line[], o: WeighOptions = {}): { index: number; line: string; options: SwapOption[] }[] {
  const out: { index: number; line: string; options: SwapOption[] }[] = [];
  lines.forEach((l, index) => {
    if (l.h || !l.text.trim()) return;
    const p = parseIngredient(l.text);
    if (p.qty == null) return;
    const m = lookup(p, o);
    if (m.skip) return;
    const options = KINDS.flatMap((k) => k.options(p, m, o));
    if (options.length) out.push({ index, line: l.text, options });
  });
  return out;
}

function mainSalt(p: Parsed, o: WeighOptions): number | null {
  if (p.qty == null || FINISHING.test(p.raw)) return null;
  const m = lookup(p, o);
  if (m.skip || m.food?.c !== 'salt' || m.food.t === 'flaky' || m.food.t === 'coarse') return null;
  return weigh(p, o)?.g ?? null;
}
const isSalt = (p: Parsed, o: WeighOptions) => {
  const m = lookup(p, o);
  return !m.skip && m.food?.c === 'salt' && !FINISHING.test(p.raw);
};

/**
 * The recipe's ingredients as they read today: swapped lines changed, lines the swaps add put after
 * them, and the salt rebalanced in each part of the recipe that a butter swap touches.
 */
export function applySwaps(lines: Line[], swaps: Swaps | undefined, o: WeighOptions = {}): { rows: Row[]; active: Active[] } {
  const rows: Row[] = lines.map((line, key) => ({ line, key, why: [] }));
  const adds = new Map<number, Row[]>();
  const active: Active[] = [];
  if (!swaps || !Object.keys(swaps).length) return { rows, active };

  // The heading each line sits under. A heading can name a part of the recipe ("For the crust", "Frosting")
  // or only group its ingredients ("Butter", "Dry"); the salt a butter swap changes depends on which.
  const section: number[] = [];
  const heading = new Map<number, string>([[0, '']]);
  let s = 0;
  lines.forEach((l, i) => {
    if (l.h) {
      s = i + 1;
      heading.set(s, l.text);
    }
    section.push(s);
  });
  const butters: { i: number; g: number; by: string }[] = [];
  const add = (i: number, row: Omit<Row, 'key'>) => {
    const list = adds.get(i) ?? [];
    list.push({ ...row, key: i });
    adds.set(i, list);
  };

  lines.forEach((l, i) => {
    const id = swaps[l.text];
    if (!id || l.h) return;
    const p = parseIngredient(l.text);
    if (p.qty == null) return;
    const m = lookup(p, o);
    for (const k of KINDS) {
      const opt = k.options(p, m, o).find((x) => x.id === id);
      if (!opt) continue;
      const c = k.apply(id, p, m, o);
      if (!c) break;
      rows[i] = { ...rows[i], line: { text: c.text }, p: c.p, changed: true, why: c.why };
      for (const a of c.adds ?? []) add(i, { line: { text: a.text }, p: a.p, added: true, changed: true, why: a.why });
      if (c.salt) butters.push({ i, g: c.salt, by: c.by ?? '' });
      active.push({ line: l.text, summary: opt.summary });
      break;
    }
  });

  // Salt: take out what salted butter brings, or put back what unsalted butter leaves out. It is the salt
  // beside the butter: under the same heading, or, when the headings only group the ingredients
  // ("Butter", "Dry"), the recipe's salt anywhere outside fillings, toppings and finishing.
  const saltsIn = (inSection: (sec: number) => boolean) =>
    rows
      .map((r, i) => ({ r, i }))
      .filter(({ r, i }) => !r.line.h && inSection(section[i]))
      .map(({ r, i }) => ({ i, p: r.p ?? parseIngredient(r.line.text) }))
      .map(({ i, p }) => ({ i, p, g: mainSalt(p, o) }))
      .filter((x): x is { i: number; p: Parsed; g: number } => x.g != null && x.g > 0);
  const MAIN = -1;
  const groups = new Map<number, { g: number; by: string; at: number[] }>();
  for (const b of butters) {
    const sec = section[b.i];
    const name = heading.get(sec) ?? '';
    const grouping = sec === 0 || !(PART.test(name) || OUTSIDE.test(name));
    const key = saltsIn((x) => x === sec).length || !grouping ? sec : MAIN;
    const at = groups.get(key) ?? { g: 0, by: b.by, at: [] };
    at.g += b.g;
    at.by = b.by;
    at.at.push(b.i);
    groups.set(key, at);
  }
  const inGroup = (key: number) => (x: number) => (key === MAIN ? !OUTSIDE.test(heading.get(x) ?? '') && !PART.test(heading.get(x) ?? '') : x === key);
  for (const [key, { g, by, at }] of groups) {
    if (Math.abs(g) < 0.05) continue;
    const here = rows.map((r, i) => ({ r, i })).filter(({ r, i }) => !r.line.h && inGroup(key)(section[i]));
    const mains = saltsIn(inGroup(key));
    const had = mains.reduce((t, x) => t + x.g, 0);
    if (mains.length) {
      const now = had - g;
      for (const x of mains) {
        const row = rows[x.i];
        if (now <= Math.max(0.06 * had, 0.2)) {
          rows[x.i] = { ...row, omit: true, changed: true, why: [...row.why, { t: 'omit', g, had, by }] };
        } else {
          const next = multiplied(x.p, now / had, o);
          rows[x.i] = { ...row, line: { text: next.text }, p: next.p, changed: true, why: [...row.why, g > 0 ? { t: 'less', was: x.p, g, by } : { t: 'more', was: x.p, g: -g, by }] };
        }
      }
      continue;
    }
    const toTaste = here.filter(({ r }) => isSalt(r.p ?? parseIngredient(r.line.text), o));
    if (toTaste.length) {
      for (const { i } of toTaste) rows[i] = { ...rows[i], changed: true, why: [...rows[i].why, { t: 'taste', less: g > 0, g: Math.abs(g), by }] };
    } else if (g < 0) {
      // No salt to add it to: add the salt the butter would have brought, after the butter.
      const ml = -g / TABLE_SALT;
      const text = `${volumeText(ml, false)} salt`;
      add(at[at.length - 1], { line: { text }, p: exact(text, { ml }), added: true, changed: true, why: [{ t: 'note', text: `For the ${by}: the salt that salted butter would have brought.` }] });
    } else {
      for (const i of at) rows[i] = { ...rows[i], why: [...rows[i].why, { t: 'saltier', by }] };
    }
  }

  const out: Row[] = [];
  rows.forEach((r, i) => {
    out.push(r);
    (adds.get(i) ?? []).forEach((a, k) => out.push({ ...a, key: i + (k + 1) / 10 }));
  });
  return { rows: out, active };
}

// ------------------------------------------------------------------ saying why

const grams = (g: number) => `${g >= 10 ? Math.round(g) : +g.toFixed(1)} g`;

/** Why a row reads as it does today, at the servings and units on screen. */
export function describe(row: Row, o: DisplayOptions): string {
  const measure = (p: Parsed) => show(p, o).measure;
  return row.why
    .map((w) => {
      switch (w.t) {
        case 'for':
          return `In place of ${w.name}.`;
        case 'instead': {
          const s = show(w.was, o);
          return `In place of ${`${s.measure} ${s.rest}`.trim()}.`;
        }
        case 'less':
          return `Was ${measure(w.was)}. The ${w.by} brings about ${grams(w.g * o.scale)} of salt.`;
        case 'more':
          return `Was ${measure(w.was)}. This makes up the ${grams(w.g * o.scale)} of salt that salted butter would have brought.`;
        case 'omit':
          return `Leave it out: the ${w.by} brings about ${grams(w.g * o.scale)} of salt, ${w.g >= w.had ? 'at least' : 'nearly all'} the ${grams(w.had * o.scale)} this called for.${w.g > w.had * 1.15 ? ' It will taste a little saltier than written.' : ''}`;
        case 'saltier':
          return `There is no salt here to take out, so this part will taste a little saltier.`;
        case 'taste':
          return w.less
            ? `Go lighter: the ${w.by} brings about ${grams(w.g * o.scale)} of salt.`
            : `Add a little more: about ${grams(w.g * o.scale)}, the salt that salted butter would have brought.`;
        case 'note':
          return w.text;
      }
    })
    .join(' ');
}
