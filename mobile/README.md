# The phone apps' shared core

The iPhone and Android apps draw every screen natively. What an ingredient line *means* is not reimplemented in Swift or Kotlin: it comes from the web app's own code in `web/src/lib`, bundled here into one script, `core.js` (about 150 KB with the ingredient dictionary), which the iPhone runs in JavaScriptCore and Android in QuickJS.

That covers parsing a line ("2 1/2 cups (300 g) flour, sifted"), scaling, converting between as written, metric and US, weighing (the dictionary, the household's corrections, kosher salt, a test kitchen's cup of flour), baker's percentages, nutrition, the timers and oven temperatures inside a step, which ingredients each step uses, adding up the shopping list, and shopping for planned meals. A change to any of that in the web app reaches both apps on their next build, and the CI for both apps runs whenever `web/src/lib` changes.

## How the apps call it

One function, with JSON in and JSON out: `FondCore.call(name, json)`. See `core/index.ts` for each function and the exact shapes. A call takes a few milliseconds (about 7 ms for a whole recipe in QuickJS on a desktop CPU, more on a phone), always off the main thread.

| Function | In | Out |
| --- | --- | --- |
| `recipe` | a recipe, the reader's settings, scale, units, weigh | every line ready to show, steps as tokens, baker's figures, nutrition |
| `shopping` | the list's lines, settings | lines added up and sorted into aisles |
| `planItems` | planned meals and their recipes | shopping lines at the servings planned |
| `rules` | the household's ingredient corrections | (kept for later calls) |
| `iconRules` | | the food glyphs' patterns, compiled natively |

## Building

```sh
cd mobile/core
npm ci
npm run build   # dist/core.js, copied to apple/Resources/core.js and android/app/src/main/assets/core.js
npm test        # builds, then runs core.js in a bare JavaScript context, as the apps do
```

Neither copy is kept in git; the Xcode project and the Gradle build both stop with a message if it's missing.

## Other scripts

- `scripts/demo-server.sh [port]` builds the server and starts it with the demo recipes, for the apps' tests in CI.
- `scripts/food-icons.mjs` copies the food glyphs (Lucide, ISC licence) named in `web/src/lib/foodIcons.ts` into both apps. Its output is kept in git; run it only when that list changes.
