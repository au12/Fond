<p align="center"><img src="icon.png" width="112" alt="Fond icon"></p>
<h1 align="center">Fond</h1>
<p align="center">A fast, uncluttered, self-hosted recipe keeper.<br>Save, cook, plan the week, shop, and keep your recipes in cookbooks that read like books.<br>One small container. One SQLite file. No ingredient database to manage. Smart where it counts.</p>

![The recipe library](docs/screenshots/desktop-library.jpg)

![A recipe](docs/screenshots/desktop-recipe.jpg)

*Fond* is the browned, caramelized layer left in the pan: the part every good sauce is built on.

## Why Fond

- **Save a recipe from anywhere in one step.** Paste a link, share it from your phone, or press <kbd>Ctrl</kbd>/<kbd>⌘</kbd> <kbd>V</kbd> on the library page. Fond reads the page, keeps the photo, and links back to the original.
- **Ingredients are just text.** Type or paste `2 1/2 cups flour, sifted` and Fond understands it. Scaling, unit conversion, weights and baker's percentages work without building a database of foods and units.
- **Edit it like a list, not a form.** Every ingredient and every step is a row you type straight into: Return starts the next one, a section like “For the filling” is one button, and a row drags to a new place by its handle, a whole section at once. Paste a block of text and it becomes rows. On a phone, an edit that gets interrupted is kept and picked up where it stopped.
- **Weigh instead of scooping.** One tap turns cups and spoons into grams, from a built-in table of about 250 foods drawn from USDA and Australian laboratory data and cross-checked against King Arthur's and America's Test Kitchen's charts. Estimates are marked ≈, anything Fond cannot place is left as written and marked **?**, and one more tap teaches it for every recipe. See [Weighing](#weighing).
- **Made for cooking, not filing.** Tick off ingredients as you measure them and steps as you finish them. Times in a step become one-tap timers that complete the step when they ring. The screen stays awake while a recipe is open, and your place survives a reload. **Start cooking** turns the recipe into one step at a time in big type, with the ingredients that step uses beside it and its timers front and centre; swipe to move on.
- **Swap what you're out of.** Using salted butter where a recipe wants unsalted? Swap it for today and the salt line drops by what the butter brings, or goes away entirely; the reverse puts the salt back. Kosher and table salt, instant, active dry and fresh yeast, buttermilk, brown sugar, self-rising flour and fresh or dried herbs swap too. The recipe itself never changes. See [Swapping an ingredient](#swapping-an-ingredient).
- **Your units.** Show every recipe as written, in metric, or in US measures. When an author gives both (`1 cup (120 g)`), Fond uses the author's number instead of doing arithmetic.
- **Baker's percentages.** For any recipe with flour, the formula as a bakeshop writes it: every ingredient against total flour, the sugar, fat, salt and hydration, and "make it with 800 g of flour" or "make 1,500 g of dough" scaling. The full formula adds up each group and leaves fillings and frostings out. See [Baker's percentages](#bakers-percentages).
- **Every version kept.** Change the ingredients or the method and the recipe as it was is kept. The history shows what changed, line by line, and brings any version back.
- **Plan the week.** Put recipes, or notes like “Leftovers”, on the days and meals of the week, for as many servings as you are cooking. Drag a meal to another day on a desktop. One button puts the week's ingredients on the shopping list, scaled to the servings planned.
- **A shopping list that adds itself up.** The same ingredient from different recipes becomes one line: a cup of flour and 200 g of flour are 320 g of flour, two recipes' eggs are counted together, and cups and spoons stay exact. Lines are sorted into aisles. Merge any lines by hand, keep them apart, delete them one at a time or several at once.
- **Nutrition, worked out.** Calories, protein, fat, carbohydrate, fibre, sugars and sodium per serving, estimated from the ingredients with USDA FoodData Central figures, with a plain note of what was counted. Turn it off in Settings if you would rather not see it.
- **Cookbooks that read like books.** Collect recipes into books with chapters; a recipe can live in as many books as you like. Open one and it reads like a real cookbook: the leather cover opens, pages turn on the spine, the contents page jumps to a recipe, and every photograph faces its recipe. Two pages at a time on a wide screen, one at a time with a swipe on a phone. Every book is bound in a leather of its own, drawn from a random seed when the book is made, so no two covers match.
- **Printed beautifully, at any size.** A printed recipe or cookbook is laid out as real pages at the size of the paper, and the preview shows exactly those pages. Letter, A4, legal, half letter and A5; 6 × 9, 7 × 10 and 8 × 10 book pages; 5 × 7, 4 × 6 and 3 × 5 cards. Classic or modern, three text sizes, the photo on top, on its own page or left out, with notes, weights, nutrition, the source and a QR code back to the recipe. A whole cookbook prints as its book, with covers, contents and mirrored margins for printing on both sides. Recipes also export as Markdown, plain text or schema.org JSON.
- **Move in from anywhere.** Import from Mealie (backup, export or a running server), Tandoor, Paprika and Recipe Sage. Fond's own backups restore with one upload, into an empty Fond or merged into one you already use.
- **Light.** A ~21 MB image, about 30 MB of RAM, and a 158 KB (gzipped) web app, plus 26 KB for the ingredient table. No external database, cache or queue.
- **Safe to put on the internet.** Two-step sign-in with an authenticator app, and more. See [Security](#security).

| Cooking | Cook mode |
| --- | --- |
| ![Ticked ingredients, a completed step and a running timer](docs/screenshots/desktop-cooking.jpg) | ![Cook mode: one step in big type, its ingredients beside it and its timer running](docs/screenshots/desktop-cookmode.jpg) |
| **Nutrition** | **The week's plan** |
| ![Nutrition per serving, worked out from the ingredients](docs/screenshots/desktop-nutrition.jpg) | ![A week of meals](docs/screenshots/desktop-plan.jpg) |
| **A shopping list that adds up** | **Cookbooks** |
| ![The shopping list, with lines for the same food joined](docs/screenshots/desktop-shopping.jpg) | ![Cookbook shelf](docs/screenshots/desktop-cookbooks.jpg) |
| **Reading a cookbook** | **A cover that opens** |
| ![A cookbook open at a recipe, the photograph on the facing page](docs/screenshots/desktop-book.jpg) | ![A leather-bound cookbook, closed](docs/screenshots/desktop-book-cover.jpg) |
| **A cookbook shared by link** | **Printing a recipe** |
| ![A shared cookbook, read by a guest](docs/screenshots/desktop-shared-cookbook.jpg) | ![Print preview of a recipe on letter paper](docs/screenshots/desktop-print.jpg) |
| **Printing a cookbook** | **A recipe's history** |
| ![Print preview of a cookbook on 6 x 9 pages](docs/screenshots/desktop-print-book.jpg) | ![A recipe's history, showing what changed in one version](docs/screenshots/desktop-history.jpg) |

| **Weighing** | **Where each weight comes from** |
| --- | --- |
| ![A recipe written in cups, shown in grams with baker's percentages](docs/screenshots/desktop-weigh.jpg) | ![The Weights sheet, with the kosher salt judgement](docs/screenshots/desktop-weights.jpg) |
| **Baker's percentages** | **The full formula** |
| ![A cookie recipe with each ingredient as a percentage of the flour, and its sugar, fat, salt and hydration](docs/screenshots/desktop-bakers.jpg) | ![The baker's formula: each group of ingredients with its weight and percentage](docs/screenshots/desktop-formula.jpg) |
| **Editing a recipe** | **Dragging a step to a new place** |
| ![Editing a recipe: ingredients and steps as rows, with sections](docs/screenshots/desktop-edit.jpg) | ![A step being dragged up the method, the others making room](docs/screenshots/desktop-edit-drag.jpg) |

<p align="center">
  <img src="docs/screenshots/mobile-library.jpg" width="13.5%" alt="Library on a phone">
  <img src="docs/screenshots/mobile-recipe.jpg" width="13.5%" alt="Recipe on a phone">
  <img src="docs/screenshots/mobile-weigh.jpg" width="13.5%" alt="A recipe shown by weight on a phone">
  <img src="docs/screenshots/mobile-bakers.jpg" width="13.5%" alt="Baker's percentages on a phone">
  <img src="docs/screenshots/mobile-formula.jpg" width="13.5%" alt="The full baker's formula on a phone">
  <img src="docs/screenshots/mobile-cooking.jpg" width="13.5%" alt="Cooking with a timer running on a phone">
  <img src="docs/screenshots/mobile-cookmode.jpg" width="13.5%" alt="Cook mode on a phone">
</p>
<p align="center">
  <img src="docs/screenshots/mobile-edit.jpg" width="13.5%" alt="Editing a recipe on a phone, an ingredient being dragged">
  <img src="docs/screenshots/mobile-add.jpg" width="13.5%" alt="Adding a recipe on a phone">
  <img src="docs/screenshots/mobile-plan.jpg" width="13.5%" alt="The meal plan on a phone">
  <img src="docs/screenshots/mobile-shopping.jpg" width="13.5%" alt="The shopping list on a phone">
  <img src="docs/screenshots/mobile-book.jpg" width="13.5%" alt="Reading a cookbook on a phone">
  <img src="docs/screenshots/mobile-print.jpg" width="13.5%" alt="Print preview on a phone">
  <img src="docs/screenshots/mobile-history.jpg" width="13.5%" alt="A recipe's history on a phone">
</p>

## Fond, Mealie and Tandoor

Mealie and Tandoor are good, mature projects, and both do things Fond does not. Fond exists for people who want less of an application and more of a cookbook. Checked against the source of Mealie 3.31 and Tandoor 2.6 in November 2026.

| | Fond | Mealie | Tandoor |
| --- | --- | --- | --- |
| What you run | One container, one SQLite file | One container (SQLite) or app + PostgreSQL | App + PostgreSQL in the official setup |
| Memory | About 30 MB measured | Docs suggest a 1000 MB container limit | No figure published |
| Ingredients | Plain text, parsed on the fly | Foods and units kept in a database | Foods and units kept in a database |
| Scaling and unit conversion | Yes, with no setup | Yes, once ingredients are parsed and linked | Yes, with unit conversions you define |
| Baker's percentages and hydration | **Yes** | No | No |
| Step timers | **Yes**, and they complete the step | No | Yes |
| Tick off ingredients and steps | **Yes**, and it survives a reload | Yes | Yes |
| Screen stays awake | Yes | Yes | Yes |
| Cookbooks | Hand-arranged, with chapters; a recipe can be in many | Saved filters over categories and tags | Hand-arranged books |
| Typeset print and share pages | **Real pages at 11 paper and card sizes, QR code** | Print view | Print view |
| Read a cookbook like a book | **Yes**: page turns, contents, facing photographs | No | No |
| Share a whole cookbook by link | **Yes**, per cookbook | Only by making the group public | With other accounts |
| Android share sheet | Yes | No | Yes |
| iPhone share sheet | Shortcut | Shortcut | Shortcut |
| Sites that block servers | Browser bookmark sends the loaded page | Paste the page's HTML by hand | Bookmarklet |
| Imports from Mealie | **Yes**: backup, export or live API | n/a | Yes |
| Meal planner | Yes | Yes | Yes |
| Shopping list joins the same ingredient | Yes, with no setup | Yes, for linked foods | Yes, for linked foods |
| Single sign-on (OIDC) | No | **Yes** | **Yes** |
| Two-step sign-in | **Authenticator codes, built in** | Through your single sign-on provider | Through your single sign-on provider |
| Nutrition | Estimated per serving from USDA data, with no setup | **Yes**, per food you fill in | **Yes**, per food and property |
| Importers from other apps | Mealie, Tandoor, Paprika, Recipe Sage | **Many** | **Many** |

Pick Mealie or Tandoor if you want single sign-on, many importers or nutrition tracked food by food. Pick Fond if you want to save recipes quickly, cook from them comfortably, plan the week without a database of foods to keep, and keep cookbooks that look and print like books.

## Install

### Unraid

Add the template URL under **Docker → Add Container → Template repositories**, or download it into `/boot/config/plugins/dockerMan/templates-user/`:

```
https://raw.githubusercontent.com/au12/fond/main/unraid/fond.xml
```

The defaults (port `8080`, data in `/mnt/user/appdata/fond`, `PUID=99`, `PGID=100`) work as they are. Open the web UI and create the first account; it becomes the admin.

### Docker

```sh
docker run -d --name fond -p 8080:8080 -v ./data:/data \
  -e PUID=1000 -e PGID=1000 ghcr.io/au12/fond:latest
```

Or use the [`docker-compose.yml`](docker-compose.yml) in this repository. Images are published for `amd64` and `arm64`.

The container starts as root only long enough to make `/data` writable, then drops to `PUID:PGID`. To skip that step entirely, run it as the final user with a read-only root filesystem:

```sh
docker run -d --user 1000:1000 --read-only --cap-drop ALL \
  --security-opt no-new-privileges:true -p 8080:8080 -v ./data:/data ghcr.io/au12/fond:latest
```

### Behind a reverse proxy

Point the proxy at port `8080` and set `FOND_BASE_URL` to the public address so share links and link previews use it. With Nginx Proxy Manager no custom configuration is needed. Fond trusts `X-Forwarded-*` headers only from private-range addresses by default; narrow that with `FOND_TRUSTED_PROXIES` if you like. HTTPS is required for installing Fond as an app and for the Android share target.

## Phone apps

Native apps for iPhone and iPad and for Android: timers that ring with the screen off, cook mode, the shopping list and plan in your pocket, and **Save to Fond** in the share sheet. They read every recipe exactly as the web app does. Each [release](https://github.com/au12/Fond/releases/latest) carries the APK and the `.ipa`; install and setup: [docs/apps.md](docs/apps.md).

<p>
<img src="https://raw.githubusercontent.com/au12/Fond/screenshots-ios/iphone-2-recipe.png" width="24%" alt="A recipe on iPhone">
<img src="https://raw.githubusercontent.com/au12/Fond/screenshots-ios/iphone-5-cook-step.png" width="24%" alt="Cook mode on iPhone">
<img src="https://raw.githubusercontent.com/au12/Fond/screenshots-android/1-library.png" width="24%" alt="The library on Android">
<img src="https://raw.githubusercontent.com/au12/Fond/screenshots-android/6-shopping.png" width="24%" alt="The shopping list on Android">
</p>

## Save recipes from your phone

**Android.** Open Fond in Chrome and choose **Add to Home screen → Install**. Fond then appears in the share sheet of every app.

**iPhone and iPad, no setup.** In Safari tap **Share → Copy** and switch back to Fond: it offers to save the link you copied (tap **Paste** when the iPhone asks). **+ → Save the link you copied** does the same at any time.

**iPhone and iPad, from the Share menu.** Safari does not let web apps into the Share menu, so Fond uses a Shortcut, the same one for every Fond: it holds no address and no key, and asks each person for their own *save link*, a link that can save recipes as them and do nothing else. In **Settings → Save from your phone**, **Set up Save to Fond** copies that link and opens the Shortcut; tap **Add Shortcut** and paste. After that it's **Share → Save to Fond** on any recipe, with a notification when it's saved. An admin makes the Shortcut available once, from [shortcut/](shortcut/README.md) or by building it from the steps in Settings.

**Desktop.** Drag the “Save to Fond” bookmark from the same settings page to your bookmarks bar, or just paste a link on the library page. The bookmark hands Fond the page your browser has already loaded, so it also works behind logins and on sites that refuse requests from servers.

## Weighing

Turn on **Weigh** on a recipe (or make it the default in **Settings → Weighing**) and volumes become weights:

- `1 cup all-purpose flour` reads `120 g`; `1/4 teaspoon instant yeast` reads `0.77 g`. Counted things keep their count and gain a weight beside it: `3 large eggs · 150 g`.
- A weight the recipe already gives, `2 cups (250 g) flour`, always wins over arithmetic.
- An estimate is marked **≈**: the sources disagree by more than a tenth, or the amount depends on how something is cut or packed (fresh herbs, "1 onion").
- A line Fond cannot place stays exactly as written and gets a **?**. Tap it to pick the closest food, to weigh it once yourself, or to say it should be left alone, for every recipe in the household or only this one. The edit page shows each line's weight as you type and flags the same lines, and **Settings → Weighing** lists everything in your library that still has no weight, most used first.
- **Weights** shows every line with its figure and where it comes from, and can write the weights into the recipe (`1 cup (120 g) flour`) so they travel into print, sharing and export. That becomes a new version, so it can be undone.

Three things are matters of judgement, and Fond says so rather than hiding them:

- **A cup of flour** is 120 g, spooned and levelled, as King Arthur measures it. If you dip the cup into the bag, switch **Settings → Weighing** to 142 g. Recipes saved from King Arthur Baking and from America's Test Kitchen (with Cook's Illustrated and Cook's Country) are weighed the way those kitchens say they fill a cup, whichever you chose.
- **Kosher salt** is two different salts: a teaspoon of Diamond Crystal weighs 2.8 g and a teaspoon of Morton 4.8 g. When a recipe does not say which, Fond works it out from the amount: a loaf with 500 g of flour and a tablespoon of kosher salt is 1.7 % salt with Diamond Crystal and 2.9 % with Morton, and bread is made at about 2 %. It shows that reasoning, marks the weight ≈, and lets you overrule it. When the amount fits both, it says it cannot tell.
- **Fractions of a gram** need a scale that reads to 0.01 g. Fond mentions that once.

### Where the numbers come from

The table (`web/src/data/foods.json`, about 250 foods and 3,500 names) is built by [`scripts/foods`](scripts/foods) from USDA FoodData Central (SR Legacy and FNDDS) and the AUSNUT 2023 food measures, each food cross-checked across those sources and against the weight charts published by King Arthur Baking and America's Test Kitchen. [`scripts/foods/report.md`](scripts/foods/report.md) lists every food with what each source says.

Matching is deliberately cautious. A line is tied to a food by the head noun of its name, so "boiling water" is water, "butternut squash" is squash and "water, for the sugar syrup" is still water; "dried", "cooked", "powdered" and the name of a second food stop a match rather than risk a wrong one. On 11,000 ingredient lines from recipe sites it weighs 97.5 % of cup measures and 98.3 % of spoon measures, and a golden set of 529 lines in the test suite pins the answers.

USDA data is in the public domain. AUSNUT 2023 is © Food Standards Australia New Zealand, used under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).

## Baker's percentages

Turn on **Baker's %** on any recipe with flour. Every figure follows one convention, the one in chapter 2 of Wayne Gisslen's *Professional Baking*: an ingredient's weight divided by the weight of the flour, times 100.

- **Flour is 100%.** All the flours and meals together are the 100% every other ingredient is measured against, so a formula adds up to well over 100. A starter is part of the formula: its flour counts with the rest and its water with the liquids, at the hydration you keep it at.
- **Every ingredient has a role**: flour, starter, liquid, eggs, fat, sugar, leavening, salt, other, add-in, or on the side. Fond reads the role from the line. Tap an ingredient's percentage to see how it is counted and to overrule it for that recipe: oats in a multigrain loaf can count as flour.
- **The box** shows the flour, the total, hydration, sugar, fat and salt. Type a weight of flour, or the total weight of dough you want, and the recipe scales to it.
- **Full formula** lists each group with its ingredients, weights and percentages, and the formula total: the flour for any yield is the yield divided by it.
- **Sugar, fat and the other groups are as weighed**: 180 g of butter against 250 g of flour is 72% fat, the figure a baker would write on the formula.
- **Hydration** is the one figure that looks inside an ingredient: it counts the water in eggs, butter, milk and syrups as well as the water poured in. Chips, nuts and fruit folded in are left out.
- **Balance** gives four figures for a batter or a cookie dough, each as a ratio and a percentage: tougheners to tenderizers (flour, egg whites and milk solids against sugar, fat, yolks and leavening), sugar to fat (with brown to white sugar when a recipe has both), eggs to fat, and liquid to sugar with the eggs counted as liquid. A whole egg is split into white and yolk by weight.
- **Fillings, frostings, glazes and toppings are left out.** Ingredients under a heading such as "For the frosting", or a line that says it is "for the egg wash", are made on the side and are not part of the formula. When the only flour is under such a heading (a crumble), that part is the formula.

## Swapping an ingredient

Out of something? **Swap an ingredient**, under the ingredients or in the **⋯** menu, lists the lines Fond knows a swap for. Pick one and the ingredients change for today: each changed line says why, and **Swapped for today** above the list undoes a swap with one tap. A swap is kept on the device with your ticks and servings, carries into cook mode, the baker's percentages and nutrition, and is forgotten after a day or with **Clear my progress**. The recipe, its history and everyone else's view stay as written. The iPhone and Android apps have the same swaps, worked out by the same code.

| Swap | What changes |
| --- | --- |
| Salted butter for unsalted | The butter brings about 1.6% of its weight in salt (USDA: 643 mg of sodium per 100 g), so the salt in the same part of the recipe goes down by that much. If that is all of it, the salt line says to leave it out. Salt to taste asks for a lighter hand; salt for finishing is left alone. |
| Unsalted butter for salted | The salt the butter would have brought goes back into the recipe's salt, or onto a new line of salt after the butter when there is none. |
| Kosher salt and table salt | Measured by weight, so it seasons the same: a tablespoon of Diamond Crystal is 1⅜ teaspoons of table salt. |
| Instant, active dry and fresh yeast | By weight: active dry is 1¼ times the instant, fresh 2½ times. Each says how to use it. |
| Buttermilk | Milk soured with a tablespoon of lemon juice or vinegar to each cup. |
| Brown sugar | White sugar with a tablespoon of molasses to each cup (two for dark brown). |
| Self-rising flour | All-purpose flour with 1½ teaspoons of baking powder and ¼ teaspoon of salt to each cup (King Arthur's ratio). |
| Fresh and dried herbs | A third as much dried; three times as much fresh. |

Each part of a recipe is treated on its own: salted butter in the filling changes the filling's salt, not the crust's. Amounts follow the servings, units and weights like everything else.

## Meal plan and shopping list

**Plan** shows a week at a time, starting on the day your week starts. Add a recipe or a note to any day, as breakfast, lunch, dinner or a snack, for a number of servings; on a recipe, the calendar button puts it straight on the plan. **Shop for this week** adds the ingredients of the meals you pick, scaled to the servings planned, leaving out the days already past. It remembers what it put on the list: tapping it again adds only new meals, and a meal whose servings changed has its unticked lines replaced, so nothing is added twice.

The shopping list keeps each line as written and works out the rest when it is shown. Lines Fond can tie to the same food in its ingredient table are joined and added up: weights add to a weight, cups and spoons to an exact measure (`1 cup + 2 tbsp`), counts to a count, and different kinds of measure of a food it can weigh to one weight. Lines it can't join are kept as they are, so nothing is lost. Each joined line shows which recipes it came from and opens to the lines inside it. **Select** picks lines to merge by hand or delete together; a joined line can be kept apart again.

The list stays in step between phones: a tick or a new line on one shows up on the others straight away. In a shop with no signal, ticks and additions are kept on the phone and sent when it reconnects. **Share** sends the list as text to Messages, Reminders or anywhere else.

## Nutrition

Every food in the ingredient table carries USDA FoodData Central (SR Legacy, FNDDS) figures per 100 g. Fond weighs each ingredient line the way it does for **Weigh**, adds the lines up, and divides by the servings. The panel at the foot of a recipe says how many ingredients were counted and what share of the recipe by weight that covers, and lists any it could not count. Lines without an amount ("salt to taste"), fat for frying and flour for dusting are left out. Figures are for the raw ingredients, so treat them as a guide. **Settings → Preferences → Nutrition** turns the panel off; a recipe's own figures from its source are shown beside the estimate.

## Printing

Printing lays a recipe or a cookbook out as real pages at the size of the paper, and the preview is those pages, so what you see is what prints. Type is set for the sheet: 11 pt on a letter page at the medium size, smaller on a card. A recipe takes the fewest pages it can at a comfortable size: the layout is tightened a little at a time, and only when it still won't fit does the method continue on another page, never below a readable size. Use **Print or save as PDF**; every browser can save the result as a PDF. Your choices are remembered for next time.

## Recipe history

Every recipe has a version number, shown at the foot of the page. A save that changes the ingredients or the method starts a new version and keeps the old one; edits to the title, notes, tags or photo do not. **History** lists each version with who saved it, when, and the note they left, shows what changed down to the word, and restores any version as a new one, so nothing is ever overwritten. The first version and the latest hundred are kept.

## How importing works

Fond tries, in order: schema.org JSON-LD, schema.org microdata and RDFa, the markup of common recipe plugins, and finally "Ingredients" / "Instructions" headings (in several languages). Truncated structured data is detected and replaced by a richer list found further down the page.

Measured against the 1,149 saved real-world pages from 659 sites in the [recipe-scrapers](https://github.com/hhursev/recipe-scrapers) test corpus, with no AI and no per-site code:

| | |
| --- | --- |
| Ingredients and steps both extracted | **91.7 %** |
| Title correct | 97.8 % |
| Nothing found | 1.5 % |

Reproduce it with `FOND_CORPUS=/path/to/recipe-scrapers/tests/test_data go test ./internal/scrape -run Corpus -v`.

Some large sites turn away requests that come from servers. Fond does not pose as a search crawler to get around that. It tells you, and the bookmark (or an optional extra step in the iOS Shortcut) sends the page your own browser loaded instead.

**Optional AI assist.** Connect any OpenAI-compatible API (Ollama works) in **Settings → AI assist** and Fond will use it for the pages that have no recipe markup at all, for messy pasted text, and to read recipes from photos with a vision model. With it on, Fond can also ask the model which known food an unfamiliar ingredient weighs like; it only ever suggests, and you confirm. Nothing is sent anywhere unless you configure this.

## Moving from another app

**Settings → Import** (admin) takes an export from any of these and works out which app made it:

- **Mealie**: a backup zip (*Settings → Backups*), a recipe export zip (*Data Management*), or the address and an API token of a running Mealie server.
- **Tandoor**: the zip from *Import/Export → Export* in the Default format.
- **Paprika**: a `.paprikarecipes` file (*File → Export → Paprika Recipe Format*), or a single `.paprikarecipe`.
- **Recipe Sage**: the JSON-LD export (*Settings → Export your data*). Photos are fetched from the links in the export.

From Mealie, recipes, photos, categories, tags, tools, favorites, ratings and notes come across. Mealie's structured ingredients are turned back into plain lines exactly as Mealie displayed them, and Mealie cookbooks (which are saved filters) become real Fond cookbooks. Importing twice is safe: recipes already imported are skipped. For multi-gigabyte backups, drop the zip into the `import` folder inside Fond's data folder instead of uploading through your proxy.

The Mealie importer is tested against the backup fixtures in Mealie's own repository (nine schema versions, 1,021 recipes). Tandoor's named steps become headings in both lists, Paprika's photos and ratings come across, and Recipe Sage's notes and labels do too.

## Configuration

Everything is optional.

| Variable | Default | Purpose |
| --- | --- | --- |
| `PORT` | `8080` | Port to listen on |
| `PUID` / `PGID` | `99` / `100` | User and group that own `/data` |
| `TZ` | `UTC` | Time zone |
| `FOND_BASE_URL` | | Public address, e.g. `https://recipes.example.com` |
| `FOND_TRUSTED_PROXIES` | private ranges | IPs or CIDRs allowed to set `X-Forwarded-*` |
| `FOND_SECURE_COOKIES` | `auto` | `auto` marks cookies Secure over HTTPS; or `always` / `never` |
| `FOND_HSTS` | `false` | Send `Strict-Transport-Security` |
| `FOND_SESSION_DAYS` | `90` | How long a device stays signed in (sliding) |
| `FOND_ALLOW_PRIVATE_IMPORT` | `false` | Allow importing recipe links that point at your LAN |
| `FOND_AI_BASE_URL`, `FOND_AI_MODEL`, `FOND_AI_API_KEY` | | AI assist defaults (can also be set in the app) |
| `FOND_DATA` | `/data` | Data folder |

Locked out? `docker exec fond /fond reset-password <username>` prints a new password, and `docker exec fond /fond reset-2fa <username>` turns off two-step sign-in for someone who has lost their phone and their recovery codes.

## Security

Fond is built to be reachable from the internet behind a reverse proxy.

- Passwords are hashed with argon2id. Sessions are random 256-bit tokens, stored hashed, in `HttpOnly`, `SameSite=Lax` cookies that are `Secure` over HTTPS.
- Login is rate limited per address and per account, with identical timing for unknown users.
- Two-step sign-in: each person can turn on authenticator codes (RFC 6238) in **Settings → Account**, with ten single-use recovery codes. A code works once; the password step waits five minutes and five tries for its code. An admin can turn it off for someone in **Settings → Household**.
- State-changing requests are checked for cross-origin use (CSRF); API tokens are separate, revocable, and shown once.
- A strict Content Security Policy with no inline scripts and no third-party requests, plus `frame-ancestors 'none'`, `nosniff` and a locked-down Permissions-Policy. Fonts and icons are self-hosted.
- Recipe links are fetched with a guard against server-side request forgery: private, loopback, link-local and metadata addresses are refused at connect time, including after redirects and DNS rebinding.
- Every photo is fully re-encoded, which strips location and camera metadata.
- Public sharing is off until you switch it on per recipe or cookbook, uses unguessable links, and is marked `noindex`.
- The image is `FROM scratch`: one static binary, no shell, no package manager, running as an unprivileged user.

Found a problem? Please open an issue, or a private security advisory for anything sensitive.

## Backups

Everything lives in the data folder: `fond.db`, `images/` and `leather/` (the cookbook covers as drawn). Back up that folder. **Settings → Import → Download a backup** also gives you a portable zip: every recipe with its history and photo, the cookbooks and their covers, favourites, the household's weighing corrections, the meal plan and the shopping list.

To restore it, choose the zip under **Restore a backup** on the same page. **Add to this library** brings in what isn't there yet and skips copies, so it is also how two Fonds become one. **Replace everything** clears the library first and puts the backup back exactly as it was. Accounts are not part of the backup; copy the data folder to keep those too.

## Development

```sh
cd web && npm install && npm run build && cd ..   # build the client into web/dist
FOND_DATA=./data go run ./cmd/fond                 # http://localhost:8080
```

Releases are cut by changing the number in `VERSION` (one version for the server and both apps) with its section at the top of [CHANGELOG.md](CHANGELOG.md); the workflow then publishes the versioned image and creates the GitHub release with the APK and the `.ipa` attached, and sends the iPhone build to TestFlight. What might come next is in [ROADMAP.md](ROADMAP.md).

For live reload, run `npm run dev` in `web/` (it proxies the API to port 8080). `go test ./...` and `npm test` run the server and parser tests. To change what an ingredient weighs, edit `scripts/foods/foods.txt` and run `python3 scripts/foods/build.py`; see [`scripts/foods/README.md`](scripts/foods/README.md). `scripts/seed_demo.py` fills a fresh instance with the demo recipes used in the screenshots.

Cookbook leather is drawn by `internal/leather`: a seed and a cover colour go in, a hide comes out, and the same seed always draws the same hide. To look at a spread of them while changing the drawing, `LEATHER_SHEET=/tmp/sheet.png go test ./internal/leather -run Sheet` writes a contact sheet (the test file lists the knobs). Hides already drawn are kept in `leather/` in the data folder, so a change to the drawing only shows on covers drawn afterwards.

The server is Go with SQLite (pure Go, FTS5 for search). The client is Svelte 5. Typefaces are Vollkorn and Figtree, icons are Lucide, all under open licenses. Demo photos in the screenshots are from Unsplash.

## License

[MIT](LICENSE)
