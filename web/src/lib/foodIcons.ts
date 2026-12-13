// Which food glyph stands in for a recipe with no photo, by lucide icon name. Pure, so the phone
// apps' shared core (mobile/core) hands the same rules to the native screens.

export const FOOD_ICONS: [RegExp, string][] = [
  [/pizza|flatbread|focaccia/, 'pizza'], [/cookie|biscotti|shortbread|snickerdoodle/, 'cookie'], [/donut|doughnut|bagel/, 'donut'],
  [/croissant|pastry|danish|scone|brioche/, 'croissant'], [/bread|loaf|sourdough|baguette|roll|bun|dough|tortilla|naan|pita/, 'wheat'],
  [/ice cream|gelato|sorbet|popsicle/, 'ice-cream-cone'], [/cake|brownie|cupcake|muffin|cheesecake|torte|blondie/, 'cake-slice'],
  [/pudding|custard|mousse|tiramisu|panna cotta|trifle|dessert|pie|tart|crumble|cobbler/, 'dessert'],
  [/cocktail|margarita|martini|negroni|spritz|sangria|mojito/, 'martini'], [/beer|ale\b/, 'beer'], [/coffee|latte|espresso|tea\b|chai|cocoa|hot chocolate/, 'coffee'],
  [/smoothie|lemonade|juice|lemon|lime|orange|citrus/, 'citrus'], [/soup|stew|chili|chowder|broth|ramen|pho|curry|dal|bisque|gumbo|risotto/, 'soup'],
  [/salad|slaw|bowl/, 'salad'], [/sandwich|burger|wrap|taco|burrito|quesadilla|panini|toast|slider|hot dog/, 'sandwich'],
  [/shrimp|prawn|scampi|lobster|crab|scallop|clam|mussel/, 'shrimp'], [/fish|salmon|tuna|cod|trout|halibut|tilapia|seafood|sushi/, 'fish'],
  [/chicken|turkey|wings|drumstick|duck|poultry/, 'drumstick'], [/beef|steak|brisket|meatball|meatloaf|lamb|ribs|roast|short rib/, 'beef'],
  [/pork|ham|bacon|sausage|carnitas|prosciutto/, 'ham'], [/egg|omelet|frittata|quiche|scramble|benedict|shakshuka|pancake|waffle|french toast|crepe/, 'egg-fried'],
  [/bean|lentil|chickpea|hummus|falafel|tofu|tempeh/, 'bean'], [/apple|pear|peach|berry|fruit|plum|cherry|banana|mango|jam|compote/, 'apple'],
  [/carrot|squash|pumpkin|potato|beet|root|parsnip|sweet potato|fries/, 'carrot'],
  [/kale|spinach|broccoli|greens|vegetable|veggie|zucchini|asparagus|cabbage|cauliflower|brussels|pesto|herb/, 'leafy-green'],
];

/** The lucide icon name for a recipe: "pizza", "soup" ... or "utensils" when nothing matches. */
export function foodIconName(title: string, tags: string[] = []): string {
  const hay = (title + ' ' + tags.join(' ')).toLowerCase();
  for (const [re, name] of FOOD_ICONS) if (re.test(hay)) return name;
  return 'utensils';
}
