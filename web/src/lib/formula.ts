// Baker's maths: a recipe read the way a bakeshop writes a formula.
//
// Every ingredient is weighed and given a role: flour, liquid, eggs, fat, sugar and so on. Its
// percentage is its weight against the total flour, which is always 100 %, so a formula adds up to
// well over 100. From the roles come the figures bakers compare formulas by: each group as weighed,
// the formula total, and what is really in the dough, counting the water, fat and sugar inside
// butter, eggs, milk and syrups.
//
// The method is the standard bakeshop one, as taught in Wayne Gisslen's "Professional Baking":
// all the flours together are 100 %; a starter is part of the formula, its flour counted with the
// rest; butter is fat and water, milk is water and fat, and the eggs are counted on their own
// because they are balanced against the fat. What each food contains comes from the ingredient
// dictionary (USDA figures).

import type { Food, Match } from './foods';
import { lookup, weigh, type Parsed, type WeighOptions } from './ingredients';
import type { Line } from './types';

/** How one ingredient line counts in the formula. */
export type Role = 'flour' | 'starter' | 'liquid' | 'egg' | 'fat' | 'sugar' | 'leaven' | 'salt' | 'other' | 'addin' | 'apart';

/** The roles in the order a formula lists them, with their names for one line and for the group. */
export const ROLES: { role: Role; label: string; group: string; hint: string }[] = [
  { role: 'flour', label: 'Flour', group: 'Flour', hint: 'Part of the 100% everything else is measured against.' },
  { role: 'starter', label: 'Starter', group: 'Starter', hint: 'A starter or pre-ferment, split into its flour and its water.' },
  { role: 'liquid', label: 'Liquid', group: 'Liquids', hint: 'Water, milk, cream, juice. Its water counts towards hydration.' },
  { role: 'egg', label: 'Eggs', group: 'Eggs', hint: 'Whole eggs, yolks and whites.' },
  { role: 'fat', label: 'Fat', group: 'Fats', hint: 'Butter, shortening, lard and oil.' },
  { role: 'sugar', label: 'Sugar', group: 'Sugars', hint: 'Sugars and syrups.' },
  { role: 'leaven', label: 'Leavening', group: 'Leavening', hint: 'Yeast, baking powder and baking soda.' },
  { role: 'salt', label: 'Salt', group: 'Salt', hint: '' },
  { role: 'other', label: 'Other', group: 'Other', hint: 'Starch, cocoa, milk powder, spices, purées: anything else mixed in.' },
  { role: 'addin', label: 'Add-in', group: 'Add-ins', hint: 'Chips, nuts and fruit folded in. Kept out of hydration, fat and sugar.' },
  { role: 'apart', label: 'On the side', group: 'On the side', hint: 'A filling, frosting, glaze or topping. Left out of the formula.' },
];
const KNOWN = new Set(ROLES.map((r) => r.role));
export const roleLabel = (role: Role | null) => ROLES.find((r) => r.role === role)?.label ?? 'Left out';

/** Roles nobody means when they mark a line as flour: an old stray tap, not a decision. */
const NEVER_FLOUR = new Set<Role>(['liquid', 'egg', 'fat', 'sugar', 'leaven', 'salt']);

const NOT_FLOUR = /tortilla|for dusting|for the (work )?surface|for rolling|for kneading|to dust/i;
export function looksLikeFlour(name: string): boolean {
  return /flour|semolina|\bmeal\b/i.test(name) && !NOT_FLOUR.test(name);
}

/** Dry goods: the little moisture in them is not water a dough can use. */
const DRY = new Set(['flour', 'starch', 'sugar', 'salt', 'leaven', 'spice', 'herb', 'nut', 'seed', 'grain', 'baking', 'bread', 'misc']);
/** Foods whose fat stays inside them. Chocolate and cocoa are not here: cocoa butter shortens like any fat. */
const FAT_STAYS = new Set(['flour', 'starch', 'sugar', 'salt', 'leaven', 'spice', 'herb', 'nut', 'seed', 'grain', 'bread', 'misc']);
/** Ingredients that are sweetened before they reach the bowl; their sugar is counted with the rest. */
const SWEETENED = new Set(['milk-condensed', 'chocolate', 'marshmallow-creme', 'cream-of-coconut']);

// For ingredients the dictionary does not know, by name. First match wins.
const BY_NAME: [RegExp, Role][] = [
  [/starter|levain|poolish|biga|pre-?ferment|p[aâ]te ferment[eé]e|old dough/, 'starter'],
  [/(peanut|almond|cashew|hazelnut|nut|seed|cookie|biscoff|apple|pumpkin) butter|tahini|nutella|praline|marzipan|almond paste/, 'other'],
  [/milk powder|powdered milk|dry milk|dried milk|milk solids|malted milk/, 'other'],
  [/\b(chips?|chunks?|morsels|sprinkles|nibs|toffee|cand(y|ies)|raisins?|currants?|sultanas?|cranberr(y|ies)|cherr(y|ies)|nuts?|walnuts?|pecans?|almonds?|hazelnuts?|pistachios?|macadamias?|peanuts?|cashews?|seeds?)\b/, 'addin'],
  [/buttermilk/, 'liquid'],
  [/\beggs?\b|yolks?\b|egg whites?/, 'egg'],
  [/butter|margarine|shortening|lard|ghee|\boil\b|tallow|schmaltz|dripping/, 'fat'],
  [/sugar|honey|syrup|molasses|treacle|glucose|agave|nectar|jaggery|sweetener/, 'sugar'],
  [/cream cheese|mascarpone|ricotta|quark|cottage cheese|pur[eé]e|mashed|applesauce/, 'other'],
  [/cheese/, 'addin'],
  [/milk|cream|yogh?urt|kefir|water|juice|coffee|espresso|beer|\bale\b|stout|cider|wine|stock|broth|extract|\brum\b|brandy|bourbon|whisk(e)?y|liqueur|vodka|vinegar|\btea\b/, 'liquid'],
  [/\bsalt\b/, 'salt'],
  [/yeast|baking powder|baking soda|bicarb|ammoni/, 'leaven'],
];
const WATER_BY_NAME: [RegExp, number][] = [
  [/yolk/, 0.5], [/white/, 0.88], [/\beggs?\b/, 0.75], [/buttermilk/, 0.9], [/butter|margarine/, 0.16], [/cream cheese|mascarpone/, 0.5],
  [/ricotta|quark|cottage/, 0.75], [/pur[eé]e|mashed|applesauce/, 0.85], [/(heavy|double|whipping) cream/, 0.58], [/sour cream|cr[eè]me fra[iî]che/, 0.72],
  [/yogh?urt|kefir/, 0.85], [/condensed/, 0.27], [/milk/, 0.88], [/honey|syrup|molasses|treacle|agave|nectar|glucose/, 0.2], [/extract/, 0.5],
  [/\brum\b|brandy|bourbon|whisk(e)?y|liqueur|vodka/, 0.65],
];
const FAT_BY_NAME: [RegExp, number][] = [
  [/butter(?!milk)|margarine/, 0.8], [/yolk/, 0.27], [/white/, 0], [/\beggs?\b/, 0.1], [/(heavy|double|whipping) cream/, 0.36], [/sour cream|cr[eè]me fra[iî]che/, 0.19],
  [/half.and.half/, 0.12], [/coconut (milk|cream)/, 0.21], [/cream cheese|mascarpone/, 0.34], [/chocolate/, 0.3], [/cocoa|cacao/, 0.12],
  [/(peanut|almond|cashew|hazelnut|nut|seed) butter|tahini|praline/, 0.5], [/whole milk|\bmilk\b/, 0.035], [/cream/, 0.3],
];
const share = (table: [RegExp, number][], name: string) => table.find(([re]) => re.test(name))?.[1] ?? null;

/** Chocolate in pieces is an add-in; melted into a batter it brings fat and sugar. */
const PIECES = /\b(chips?|chunks?|morsels|shards|wafers|callets|f[eè]ves|discs|pieces|curls|shavings)\b/;
const MELTED_IN = /brownie|cake|torte|fondant|lava|molten|souffl|mousse|ganache|truffle|pudding|fudg|flourless/;
const MOIST = new Set(['mashed', 'pureed', 'shredded', 'crushed']);
const SOFT_CHEESE = new Set(['cream-cheese', 'mascarpone', 'ricotta', 'cottage-cheese']);
/** Fruit and vegetables that go in as a purée even when the line does not say so. */
const PUREES = new Set(['applesauce', 'pumpkin-puree', 'banana', 'zest']);
const BAKING_OTHER = new Set(['cocoa', 'espresso-powder', 'protein-powder', 'nutritional-yeast', 'marshmallow-creme']);

/** A line that says it belongs to something made alongside the dough. */
const APART_NOTE = /\bfor (?:the |an? )?(?:egg ?wash|wash|glaze|glazing|icing|frosting|filling|drizzle|syrup|soak|streusel|ganache|buttercream|caramel|sauce|assembly|tops?|decoration)\b|\bto (?:glaze|finish|fill|decorate|top|drizzle|sprinkle|dip|coat|roll)\b|\begg wash\b/;
/** Section names for the parts of a recipe that are not the dough or batter itself. */
const OUTSIDE = /\b(fillings?|frosting|icing|glaze|ganache|buttercream|toppings?|streusel|crumble|crumbs?(?! (?:crust|base|shell))|drizzle|syrup|soak|wash|garnish|serve|serving|finish|finishing|decorat\w*|assembl\w*|sauce|compote|curd|custard|pastry cream|cr[eè]me p[aâ]tissi[eè]re|whipped cream|chantilly|caramel|coating|rolling|dusting|sprinkling|dip|dipping|pan|tin|mou?ld)\b/i;

function chocolate(text: string, title: string): Role {
  if (/\bmelt/.test(text)) return 'other';
  if (PIECES.test(text)) return 'addin';
  return MELTED_IN.test(title) ? 'other' : 'addin';
}

/** What a line is in the formula, read from the food it matched or, failing that, from its name. */
function roleFor(p: Parsed, m: Match, title: string): Role {
  const text = p.rest.toLowerCase();
  if (APART_NOTE.test(text)) return 'apart';
  const food = m.food;
  if (!food) {
    const name = (m.name || p.rest).toLowerCase();
    if (looksLikeFlour(name)) return 'flour';
    if (/chocolate/.test(name) && !PIECES.test(name)) return chocolate(text, title);
    return BY_NAME.find(([re]) => re.test(name))?.[1] ?? 'other';
  }
  if (food.f || food.id === 'flour-gf') return 'flour';
  switch (food.c) {
    case 'sugar': case 'syrup': return 'sugar';
    case 'salt': return 'salt';
    case 'fat': case 'oil': return 'fat';
    case 'liquid': return 'liquid';
    case 'leaven': return food.id === 'starter' ? 'starter' : food.id === 'gelatin' ? 'other' : 'leaven';
    // Powdered whites and milk powder are dry goods; the rest pour.
    case 'egg': return (food.w ?? 1) < 0.25 ? 'other' : 'egg';
    case 'dairy': return (food.w ?? 1) < 0.25 ? 'other' : 'liquid';
    case 'baking':
      if (food.id === 'vanilla' || food.id === 'extract') return 'liquid';
      if (food.id === 'chocolate') return chocolate(text, title);
      return BAKING_OTHER.has(food.id) ? 'other' : 'addin';
    case 'nut': case 'seed': return m.state === 'ground' || food.id === 'flax-meal' ? 'other' : 'addin';
    case 'fruit': case 'veg':
      if (MOIST.has(m.state)) return 'other';
      return PUREES.has(food.id) && !m.state ? 'other' : 'addin';
    case 'cheese': return SOFT_CHEESE.has(food.id) ? 'other' : 'addin';
    case 'grain': return food.id === 'cereal' ? 'addin' : 'other';
    case 'sauce': return food.id === 'jam' ? 'addin' : 'other';
    case 'flour': case 'starch': case 'spice': case 'herb': case 'bread': return 'other';
    default: return 'addin';
  }
}

/** Water a line brings to the dough, as a share of its weight. */
function waterIn(role: Role, food: Food | null, name: string): number {
  switch (role) {
    case 'liquid': return food?.w ?? share(WATER_BY_NAME, name) ?? 1;
    case 'egg': return food?.w ?? share(WATER_BY_NAME, name) ?? 0.75;
    case 'fat': return food ? food.w ?? 0 : /butter|margarine/.test(name) ? 0.16 : 0;
    // Syrups carry water; the trace in a dry sugar is not worth counting.
    case 'sugar': return food ? ((food.w ?? 0) >= 0.1 ? food.w! : 0) : /honey|syrup|molasses|treacle|agave|nectar|glucose/.test(name) ? 0.2 : 0;
    case 'other': return food ? (!DRY.has(food.c) && (food.w ?? 0) >= 0.2 ? food.w! : 0) : /cream cheese|mascarpone|ricotta|quark|cottage|pur[eé]e|mashed|applesauce/.test(name) ? share(WATER_BY_NAME, name) ?? 0 : 0;
    default: return 0;
  }
}

/** Fat a line brings to the dough, as a share of its weight. Butter is about four-fifths fat. */
function fatIn(role: Role, food: Food | null, name: string): number {
  const known = food?.nu ? food.nu[2] / 100 : null;
  switch (role) {
    case 'fat': return known ?? (food ? 1 : share(FAT_BY_NAME, name) ?? 1);
    case 'egg': case 'liquid': return known ?? (food ? 0 : share(FAT_BY_NAME, name) ?? 0);
    case 'other': return food ? (FAT_STAYS.has(food.c) ? 0 : known ?? 0) : share(FAT_BY_NAME, name) ?? 0;
    default: return 0;
  }
}

/** Sugar a line brings to the dough: a sugar whole, a syrup less its water, and what a sweetened ingredient holds. */
function sugarIn(role: Role, food: Food | null, name: string): number {
  if (role === 'sugar') return 1 - waterIn(role, food, name);
  if ((role === 'liquid' || role === 'other') && food?.nu && SWEETENED.has(food.id)) return food.nu[6] / 100;
  if ((role === 'liquid' || role === 'other') && !food && /condensed/.test(name)) return 0.45;
  return 0;
}

export interface BakerRow {
  /** The ingredient's name, without its measure or notes. */
  name: string;
  grams: number | null;
  /** How the line counts in the formula; null when it is left alone ("for dusting"). */
  role: Role | null;
  /** What Fond reads the line as when nobody has said otherwise. */
  auto: Role | null;
  /** The role was chosen by the cook rather than read from the line. */
  chosen: boolean;
  flour: boolean;
  percent: number | null;
  /** The line has an amount but Fond cannot weigh it, so the totals leave it out. */
  missing: boolean;
  salt: boolean;
  /** Grams of water, fat and sugar this line brings to the dough. */
  water: number;
  fat: number;
  sugar: number;
}

export interface BakerOptions extends WeighOptions {
  /** How each line counts, where the cook has said, keyed by the line as written. */
  roles?: Record<string, Role>;
  /** Flour marks from before roles: true counts a line as flour, false keeps a flour out. */
  flourLines?: Record<string, boolean>;
  /** Hydration of a starter or preferment, in percent of its flour. Default 100. */
  starter?: number;
  /** The section each line sits under ("For the frosting"), in step with the lines. */
  sections?: string[];
  /** The recipe's title and tags: whether chocolate is melted in or folded in depends on what is being made. */
  title?: string;
}

export interface Baker {
  rows: BakerRow[];
  /** Total flour in grams, including the flour inside a starter. */
  flour: number;
  /** Everything in the formula, in grams: the yield of dough or batter. */
  total: number;
  /** Every percentage added up. Flour needed for a yield is the yield divided by this. */
  totalPercent: number | null;
  /** Each group as weighed, in grams. */
  groups: Record<Role, number>;
  /** What the dough holds, in grams, counted from inside each ingredient. Add-ins are left out. */
  water: number;
  fat: number;
  sugar: number;
  /** Water in the dough as a percentage of the flour. */
  hydration: number | null;
  /** Salt in grams and as a share of flour. */
  salt: number;
  saltPercent: number | null;
  /** Flour that comes in a starter or preferment, in grams. */
  starterFlour: number;
  /** Every flour line could be weighed, so the percentages can be trusted. */
  complete: boolean;
  /** Names of lines the totals had to leave out. */
  missing: string[];
  hasStarter: boolean;
}

/** The section heading each ingredient line sits under, for the lines that are not headings. */
export function sectionsOf(lines: Line[]): string[] {
  const out: string[] = [];
  let section = '';
  for (const l of lines) {
    if (l.h) section = l.text;
    else out.push(section);
  }
  return out;
}

/**
 * Baker's percentages: every ingredient as a share of total flour weight.
 * A starter counts partly as flour and partly as water, by its hydration.
 */
export function bakers(items: Parsed[], o: BakerOptions = {}): Baker {
  const h = Math.max(0, o.starter ?? 100) / 100;
  const title = (o.title ?? '').toLowerCase();
  const read = items.map((p, i) => {
    const w = weigh(p, o);
    const m = w?.match ?? lookup(p, o);
    const section = o.sections?.[i] ?? '';
    return { p, w, m, section, natural: m.skip ? null : roleFor(p, m, title), outside: OUTSIDE.test(section) };
  });
  // The formula is the part of the recipe with the flour in it. When the only flour sits under a
  // heading like "For the crumble", that part is what is being made, not something on the side.
  if (!read.some((x) => !x.outside && (x.natural === 'flour' || x.natural === 'starter'))) {
    const held = new Map<string, number>();
    for (const x of read) if (x.outside && x.natural === 'flour' && x.w) held.set(x.section, (held.get(x.section) ?? 0) + x.w.g);
    const main = [...held].sort((a, b) => b[1] - a[1])[0]?.[0];
    if (main != null) for (const x of read) if (x.section === main) x.outside = false;
  }

  const groups = Object.fromEntries(ROLES.map((r) => [r.role, 0])) as Record<Role, number>;
  let flourTotal = 0, starterFlour = 0, total = 0, water = 0, fat = 0, sugar = 0, salt = 0;
  let complete = true;
  let hasStarter = false;
  const missing: string[] = [];
  const rows: BakerRow[] = read.map(({ p, w, m, natural, outside }) => {
    const food = m.food;
    const auto: Role | null = natural && outside ? 'apart' : natural;
    const said = o.roles?.[p.raw];
    const mark = o.flourLines?.[p.raw];
    let role = auto;
    if (auto && said && KNOWN.has(said)) role = said;
    else if (auto && mark === true && !NEVER_FLOUR.has(auto)) role = 'flour';
    else if (mark === false && auto === 'flour') role = 'other';
    const g = w ? w.g : null;
    const wants = p.qty != null && !m.skip && (p.unit?.kind === 'volume' || p.unit?.kind === 'weight' || (!p.unit && !!food));
    const row: BakerRow = {
      name: m.name || p.rest, grams: g, role, auto, chosen: role !== auto, flour: role === 'flour', percent: null,
      missing: g == null && wants, salt: role === 'salt', water: 0, fat: 0, sugar: 0,
    };
    if (g == null) {
      if (role === 'flour') complete = false;
      if (row.missing && role !== 'apart') missing.push(row.name);
      return row;
    }
    if (!role || role === 'apart') return row;
    total += g;
    groups[role] += g;
    if (role === 'flour') flourTotal += g;
    else if (role === 'starter') {
      hasStarter = true;
      starterFlour += g / (1 + h);
      flourTotal += g / (1 + h);
      row.water = (g * h) / (1 + h);
    } else {
      const name = row.name.toLowerCase();
      row.water = g * waterIn(role, food, name);
      row.fat = g * fatIn(role, food, name);
      row.sugar = g * sugarIn(role, food, name);
      if (role === 'salt') salt += g;
    }
    water += row.water;
    fat += row.fat;
    sugar += row.sugar;
    return row;
  });
  if (flourTotal > 0) for (const r of rows) if (r.grams != null && r.role && r.role !== 'apart') r.percent = (r.grams / flourTotal) * 100;
  return {
    rows,
    flour: flourTotal,
    total,
    totalPercent: flourTotal > 0 ? (total / flourTotal) * 100 : null,
    groups,
    water,
    fat,
    sugar,
    hydration: flourTotal > 0 ? (water / flourTotal) * 100 : null,
    salt,
    saltPercent: flourTotal > 0 && salt > 0 ? (salt / flourTotal) * 100 : null,
    starterFlour,
    complete,
    missing,
    hasStarter,
  };
}

/** A weight as a share of the formula's flour, or null when there is no flour to measure against. */
export const ofFlour = (b: Baker, grams: number): number | null => (b.flour > 0 ? (grams / b.flour) * 100 : null);

/** "7.9%" under ten, "72%" above: how a formula sheet writes a percentage. */
export function percentText(v: number | null): string {
  if (v == null) return '–';
  return (v < 10 ? +v.toFixed(1) : Math.round(v)) + '%';
}
