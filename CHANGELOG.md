# Changelog

## v3.4.3 — 2026-12-19

Fixes found by fuzzing: throwing hundreds of thousands of odd recipes, pages, backups and requests at Fond to see what breaks. The web app and both phone apps share the recipe maths, so the fixes reach all three.

- **“1,000 g flour” is a thousand grams.** The comma was read as a decimal point, so the line weighed 1 g, “2 cups (1,000 g) flour” showed 1 g in metric, and baker's percentages were thrown off. “1,5 kg” still reads as a kilo and a half.
- **“1 lb 8 oz” and “1 cup 2 tbsp” are one measure.** The second amount used to drop into the ingredient's name (“8 oz flour”), so the weight came out short. A smaller unit straight after now counts as “plus”: 1 lb 8 oz is 680 g.
- **Temperature ranges convert whole.** “Bake at 350–375°F” read in Celsius showed “350-190°C”; it now shows 175–190°C.
- **Freezer temperatures keep their minus sign.** “-40°F” came out as “-5°C”. Below-zero temperatures convert when the unit is written.
- **No more “425°F (425°F)”.** When a recipe gives both units, as in “425°F (220°C)”, neither is converted, whichever you read in.
- Odd amounts no longer print nonsense: “1 cup minus 2 cups” showed negative millilitres, a zero amount weighed “NaN g”, and a typo like “1 1/0” read as infinity.
- **Restoring a damaged backup can't empty the library.** A fond.json with a blank entry in it stopped the restore partway; with **Replace** it had already cleared the library first. Blank entries are now skipped, and **Replace** leaves the library alone when the backup holds no recipes.
- Mealie and Tandoor imports keep tiny amounts (they printed as “0”), and very large ones no longer turn negative. Cooking times read from recipe pages are kept within sense.
- Paprika imports read one recipe at a time instead of holding the whole export in memory.

## v3.4.2 — 2026-12-14

- **Swaps find the salt in recipes grouped by ingredient.** A recipe with headings like “Butter”, “Dry” and “Finishing” had its salted butter under one heading and its salt under another, so Fond said there was no salt to take out. Headings that only group ingredients now count as one recipe: the salt goes down wherever it is, leaving finishing salt alone. Headings that name a part of the recipe (“For the crust”, “Frosting”) still keep their salt to themselves.
- **Cookbooks in the apps:** **Change cover** picks the colour and deals a new leather, with **Previous** to go back, as on the web; **Delete cookbook** removes a book and leaves its recipes in the library. Both are in the cookbook's menu.
- **Android:** the servings and units no longer stick to the top of a recipe as you scroll. The buttons over the photo turn into a solid bar once the photo has scrolled under them, so nothing shows behind them.
- **iPhone:** the servings and units no longer stick to the top of a recipe as you scroll.

## v3.4.1 — 2026-12-13

- **Swap an ingredient for today.** Out of unsalted butter? Swap in salted butter and Fond takes the salt it brings out of the recipe's salt (about 1.6% of the butter's weight), or says to leave the salt out when the butter brings as much. Unsalted butter in place of salted puts that salt back, on the salt line or a new one. Kosher and table salt, instant, active dry and fresh yeast, buttermilk (milk and lemon juice), brown sugar (white sugar and molasses), self-rising flour (all-purpose flour, baking powder and salt), and fresh or dried herbs swap as well. Under the ingredients, or in the ⋯ menu.
  - Each changed line says why, at the servings on screen; **Swapped for today** above the list undoes a swap in one tap.
  - The recipe never changes. A swap is kept on the device for a day with your ticks and servings, carries into cook mode, baker's percentages and nutrition, and goes with **Clear my progress**.
  - Salt is rebalanced in the part of the recipe the butter is in; finishing salt is left alone, and salt to taste asks for a lighter hand.
  - In the web app and both phone apps: **Swap an ingredient** under the ingredients or in the ⋯ menu. The apps use the web app's own swap maths, so all three agree.

## v3.4.0 — 2026-12-13

Fond now has phone apps, for iPhone and iPad and for Android, attached to this release. The server learns one thing so they can sign in.

### Added
- **Phone apps.** Native apps for the kitchen: timers that ring with the screen off, cook mode in big type, the shopping list and meal plan in your pocket, the cookbooks on their shelf, and **Save to Fond** in the share sheet of Safari and Chrome. They read every recipe exactly as the web app does, because the ingredient maths is the web app's own code, bundled into each app. Install and setup: [docs/apps.md](docs/apps.md).
  - **Recipes**: the library with search, favorites, quick recipes, tags, four sorts and Surprise me. Everything last loaded opens instantly, even offline.
  - **A recipe page made for the kitchen**: scale by servings, switch between as written, metric and US, weigh cups and spoons in grams, and baker's percentages with flour and total you can type in. Tick ingredients and steps as you go; your place is kept for a day.
  - **Timers that ring**: tap any time in a step to start a timer. It rings on time with the phone locked, and floats above every screen while it runs.
  - **Cook mode**: one step at a time in big type, with that step's ingredients and timers, and the screen kept on.
  - **Shopping list and meal plan**: lines for the same food add up and update live when someone else changes the list; the week's recipes go on the list at the servings planned.
  - **Cookbooks** on their shelf, each with its own leather cover.
  - **Edit recipes like a document**, change the photo, note what changed, and put back any earlier version.
  - On iPhone the app keeps the traditional iOS look on iOS 26 (no Liquid Glass). On Android it offers each new release itself.
- **A sign-in of its own for each phone.** A phone signing in gets a token instead of a browser cookie, so it stays signed in however long it sits unopened. It shows under **Settings → API tokens** as “App · iPhone” or “App · Pixel 9”, where you can sign it out; signing out in the app deletes it. Browsers sign in as before.

## v3.3.1 — 2026-12-12

- **One convention for every baker's figure**: an ingredient's weight divided by the flour's, as in chapter 2 of *Professional Baking*. **In the mix** is gone. It counted the fat and sugar inside each ingredient, so the same recipe showed sugar at 110% in one place and 113% in another, and fat at 62% and 72%. Sugar and fat are now the as-weighed figures everywhere.
- **Balance** is four figures, each a ratio with its percentage, like `113 : 72 (157%)`: tougheners to tenderizers (flour, egg whites and milk solids against sugar, fat, yolks and leavening), sugar to fat, eggs to fat, and liquid to sugar with the eggs counted as liquid. Brown to white sugar shows under sugar to fat when a recipe has both. Each says what higher and lower mean, and what is usual for cakes, cookies and pastry.
- Hydration still counts the water inside eggs, butter, milk and syrups.

## v3.3.0 — 2026-12-12

Baker's percentages, read the way a bakeshop writes a formula.

### Baker's percentages

- **A stray tap can't move the flour.** Tapping an ingredient's percentage used to mark it as flour on the spot, which quietly changed every figure in the recipe. It now opens **How to count this**. Old flour marks on eggs, liquids, fats, sugars, salt and leavening are ignored, so a recipe that was knocked off puts itself right.
- **Every ingredient has a role**: flour, starter, liquid, eggs, fat, sugar, leavening, salt, other, add-in, or on the side. Fond reads it from the line and you can overrule it for the recipe. Chocolate is folded in for cookies and melted in for brownies and cakes.
- **Sugar and fat** join flour, hydration and salt in the baker's box, as weighed.
- **Type the total.** "Make 1,500 g of dough" scales the recipe, as typing the flour does.
- **Full formula** lists each group with its ingredients, weights and percentages, and the formula total. **In the mix** counts the water, fat and sugar inside each ingredient (butter is about 81% fat and 16% water), so two recipes compare on the same footing. **Balance** sets sugar against flour, fat against eggs, and eggs and liquids against flour.
- **Fillings, frostings, glazes and toppings are left out** of the formula: ingredients under a heading such as “For the frosting”, and lines that say they are “for the egg wash” or “to finish”.
- **Hydration counts what is wet.** Vanilla and other extracts now count. Cheese, and fruit and vegetables in pieces, no longer do; mashed, puréed and grated ones still do.
- A gluten-free flour blend counts as flour. A starter shows how much of the flour it brings.

The method follows Wayne Gisslen's *Professional Baking*.

## v3.2.0 — 2026-12-11

Editing a recipe is rebuilt: ingredients and steps are rows you type into and drag. The phone layout is tidied along the way.

### Editing a recipe

- **Ingredients and steps are rows.** Each one is its own row, typed straight into, and steps number themselves. Return starts the next row, Backspace at the start of a row joins it to the one above, and the arrow keys move between rows.
- **Sections are a button.** **Add section** makes a section name such as “For the filling”; there is no `#` to type. Tap a row's handle to turn it into a section name or back, or to add a section above it. Typing `# ` at the start of a row still works.
- **Drag to reorder.** Drag any row by its handle, with a finger or the mouse. The other rows make room, step numbers follow, and the page scrolls when you reach its edge. Dragging a section name carries its whole section, folded to its name while it moves. Tapping the handle offers **Move up** and **Move down** instead, and <kbd>Alt</kbd> <kbd>↑</kbd> / <kbd>↓</kbd> does the same from the keyboard.
- **Paste a list.** Several pasted lines become a row each, without their bullets or step numbers, and a line like “For the sauce:” becomes a section.
- **One tap to remove.** The × at the end of a row removes it, with **Undo**.
- **Weights in the row.** An ingredient's weight shows at the end of its row, in place of the separate “How Fond reads them” panel. On a phone only the ingredients Fond can't weigh are marked, with a **?** to tap.
- **Nothing lost.** An edit that is interrupted (the phone drops the app, a swipe back) is kept on that device and picked up the next time the recipe is edited, with **Discard** to let it go. **Cancel** offers **Undo** for a few seconds.
- **Fewer taps.** Return in a one-line box moves to the next box instead of saving the recipe. The tab bar steps aside while editing, so Cancel and Save are the only ways out. A new recipe opens with the caret in its title on a desktop.
- **Makes.** Changing the number in **Makes** now changes the servings the recipe scales from, when the two were saying the same thing.

### On a phone

- **What changed?** opens in the middle of the screen with large buttons under the thumb, and leaves the keyboard down until you tap the note.
- **Servings, Baker's %, units and Weigh** sit in an even grid on a recipe, all the same height: servings beside Baker's %, units beside Weigh. A scaled recipe gets **Original amounts** on a line of its own. A shared recipe's bar is laid out the same way.
- **Baker's figures** (flour, hydration, salt, total, starter) are an even table instead of a wrapped line.
- Cover colours sit in even rows, Settings sections fade at the edge to show there are more, and the Cookbooks and Shopping list headings fit the narrowest phones.

## v3.1.2 — 2026-12-01

- **What changed?** Saving a new version of a recipe without a note now asks for one in a small prompt first. It's still optional: **Save without a note** goes ahead as before, and **Keep editing** goes back to the recipe.

## v3.1.1 — 2026-11-28

Saving from an iPhone, made plain: one button to set up, nothing to type.

### Saving from an iPhone, made plain

- **Save from your phone** shows your own phone's instructions first, as numbered steps, with what the iPhone will ask along the way (the **Paste** button, **Always Allow**) and how to use it once it's set up. Other devices fold away.
- **Set up Save to Fond** is one button: it copies your save link and opens the Shortcut, which asks for that one thing. Nothing to type.
- **Save links.** Each person has one: it saves recipes as them and can do nothing else, so it is safe inside a Shortcut. It stays the same on every phone, and **Make a new link** retires it.
- **One Shortcut for every Fond**, in `shortcut/`, to sign once on a Mac. It loads the page on the phone, so sites that turn servers away still save, and its notification says what happened: saved, already in Fond, or no recipe found (the link is then kept, to fill in later).
- Members no longer see the build-it-yourself steps; the copied-link card says to tap **Paste**.

## v3.1.0 — 2026-11-28

Cook mode, easier saving from an iPhone, and a shopping list that stays in step between phones.

### Cook mode

- **Start cooking** on a recipe opens it full screen, one step at a time in big type. Each step shows the ingredients it uses, with amounts in your units and scale, and ticks them off as you go. Swipe, tap **Next** or use the arrow keys; moving past a step marks it done, and Fond reopens at the first step not yet done.
- A step's times are big timer buttons with pause, a minute more and cancel. Timers running for other steps sit in a strip at the top; tap one to go to its step. The screen stays awake.

### Saving from an iPhone

- Copy a link in Safari and switch back to Fond: it offers to save it. **+ → Save the link you copied** does the same. **Don't ask again** turns the offer off.
- An admin can save the iCloud link of the “Save to Fond” Shortcut in **Settings → Save from your phone**. Everyone else then sets it up in two taps: copy your key, add the Shortcut.

### Shopping

- **Shop for this week** remembers what it put on the list. Meals already there start unticked and are marked **On the list**; a meal whose servings changed is marked and replaces its unticked lines instead of adding them again.
- The shopping list and the plan update live on every signed-in phone and browser.
- With no signal, ticks and new lines are kept on the phone and sent when it reconnects.
- **Share** sends the list as text to Messages, Reminders or any app.

## v3.0.0 — 2026-11-28

Fond plans the week, adds up the shopping, reads like a book and prints like one.

### Meal plan

- **Plan** shows a week: recipes, or notes like “Leftovers”, by day and meal (breakfast, lunch, dinner, snack), each for a number of servings. Add from the plan or from any recipe's calendar button, drag a meal to another day on a desktop, page between weeks.
- **Shop for this week** puts the ingredients of the meals you pick on the shopping list, scaled to the servings planned.

### Shopping list

- Lines for the same food are joined and added up: weights to a weight, cups and spoons to an exact measure, counts to a count, and mixed measures of a food Fond can weigh to one weight. Each joined line says which recipes it came from and opens to show its lines.
- Aisles come from the ingredient table. Delete a line (with undo), merge lines by hand, keep lines apart, or pick several to merge or delete at once.

### Nutrition

- Calories, protein, fat, saturated fat, carbohydrate, fibre, sugars and sodium, per serving or for the whole recipe, estimated from the ingredients. The ingredient table now carries USDA FoodData Central figures for its foods. The panel says what it counted and what it could not.
- **Settings → Preferences → Nutrition** turns it off.

### Cookbooks that read like books

- **Read the book** opens a cookbook as a book: the leather cover, endpapers, a title page, contents with page numbers that jump to the recipe, a spread to open each chapter, and every recipe set as a cookbook page with its photograph on the facing page. A recipe too long for a page continues on the next.
- Two pages at a time on a wide screen, the leaf turning on its spine; one at a time on a phone, with a swipe. Arrow keys, a page slider, units and weights, and **Open in Fond** for the recipe in front of you. The book remembers your page. Shared cookbook links open the same way.

### Printing and export

- Printing lays a recipe or a cookbook out as real pages at the size of the paper, and the preview shows exactly those pages. Letter, A4, legal, half letter, A5; 6 × 9, 7 × 10 and 8 × 10 book pages; 5 × 7, 4 × 6 and 3 × 5 cards. Classic or modern, three text sizes set for the sheet, white paper.
- A recipe's photo can go on top, on its own page or be left out; notes, weights, nutrition, source and a QR code can be included. A recipe that needs more than a page continues on the next.
- A cookbook prints as its book: covers and endpapers if you want them, contents, chapter spreads, photographs facing their recipes, page numbers, and mirrored margins with blank pages kept for printing on both sides.
- Options are remembered. Recipes also export as Markdown, plain text or schema.org JSON. Shared recipes and cookbooks print the same way.

### Importing and backups

- **Settings → Import** reads exports from Mealie, Tandoor, Paprika and Recipe Sage, working out which app made the file. Recipe Sage photos are fetched from the links in its export.
- Fond backups can be restored: added to the library (copies are skipped) or replacing it. Backups now also carry favourites, the meal plan, the shopping list and where each recipe came from.

### Two-step sign-in

- Turn on authenticator codes in **Settings → Account**: scan the QR code, confirm a code, keep the ten recovery codes. Signing in then asks for a code after the password. Each code works once.
- Admins can turn it off for someone in **Settings → Household**, and `fond reset-2fa <username>` does it from the command line.

### Fixed

- The top and tab bars showed the page through them on Chrome and Android: the build dropped the unprefixed `backdrop-filter`, so they had no blur.
- On a phone, sheets such as **New cookbook** could slip behind the keyboard and seem to vanish. They now stay in the part of the screen the keyboard leaves visible, and the tab bar steps aside while you type.
- The cookbook page's buttons wrapped into ragged rows on a phone.

### Also

- The tab bar on phones reads Recipes, Books, Add, Plan, List; Settings is in the top bar.
- New API: `GET|POST /api/plan`, `PUT|DELETE /api/plan/{id}`, `POST /api/plan/order`, `POST /api/shopping/group`, `POST /api/shopping/bulk`, `POST /api/import/file`, `POST /api/auth/code`, `GET /api/me/2fa`, `POST /api/me/2fa/{setup,enable,disable,recovery}`. Shopping items carry `group`; users carry `twoFactor`; exports are format 3.

### Upgrading from 2.x

Pull the new image and start it. The database gains the meal plan, shopping groups and two-step sign-in columns on first start. Back up the data folder first if you want a way back.

## v2.1.0 — 2026-11-28

Fond learns to set a page like a cookbook, and binds every book in leather.

- Fixed on phones: hover styles stuck after a tap, the bars jumping and the scroll position lost on page changes, the edit page jumping while typing in a long text box.
- **Cookbook pages are re-typeset** after a classic cookbook spread: the chapter as a running head, the title in letterspaced capitals, a justified headnote over a hairline, the yield and times above a narrow sans-serif ingredient column, the method beside it with small hanging step numbers, the notes in a tinted box at the foot of the page and the recipe's number beneath. Modern and Compact share the new structure.
- **A photograph faces its recipe.** In a shared cookbook each recipe is a spread, photo on the left; on a phone the photo sits above the recipe. Printed, the photo takes a page of its own, to the edges of the paper.
- **A printed recipe keeps to one sheet when it can.** The photo and the whole ingredient list stay on the first page. The print preview is now a scale model of the sheet: it sets the recipe at up to five tightnesses, uses the roomiest that fits one page, never goes below about 10 pt, and says how many pages will print.
- **Every cookbook is bound in a leather of its own.** The hide is drawn from a random seed when the book is made: its dye within the cover colour, how unevenly the dye took, where the leather has creased pale, and the grain, which may be fine, pebbled, open, long or pricked with hair pores. No two are alike. The look is new pull-up leather, distressed in colour and lightly creased, with no stains. One hide in five has picked up a few light scratches, pale and softened with age, in two or three places and not all over. It is all kept quiet: a crease has no hard edge and is only a little paler than the leather round it, and the colour varies across a cover in soft-edged shifts, enough to look worked and not enough to look blotched.
- **The finish is drawn too**: soft matte for about 65 books in 100, satin for 25, slightly shiny for 10.
- **A cover stays as it is once saved.** **New leather** in the cookbook's details deals another hide, **Previous** goes back to the one before, and nothing changes until you save. The same button is there when making a book.
- Cookbooks you already have are each dealt a hide the first time this version starts, and keep it.
- A new cover colour, **chestnut**, for the browns leather is known for. The seven others are deeper and more muted.
- Covers have a hinge by the spine and lettering stamped in gilt.
- New API: cookbooks carry `leather` (the seed); `GET /leather/{seed}-{colour}-{s|l}.jpg` serves the hide. Drawn hides are kept in `leather/` in the data folder.
- Fixed: printed notes could jump to a second page with room to spare; the Compact style drew a stray outline.

## v2.0.0 — 2026-11-25

Fond learns to weigh, and to remember.

### Weighing

- **Weigh** on any recipe shows cups and spoons as grams, from a built-in table of about 250 foods (3,500 names). Counted things keep their count and gain a weight beside it. A weight the recipe gives itself always wins.
- The table is built from USDA FoodData Central (SR Legacy, FNDDS) and the AUSNUT 2023 food measures, cross-checked against each other and against King Arthur Baking's and America's Test Kitchen's charts. Where sources disagree by more than a tenth the weight is shown with ≈. Wheat flour follows King Arthur's 120 g cup; dip-and-sweep (142 g) is a setting, and recipes from King Arthur Baking or America's Test Kitchen are weighed by that kitchen's own method.
- A new matcher ties a line to a food by the head noun of its name instead of by any word in it, so "boiling water" is no longer weighed as oil, "butternut squash" as butter or "sugar snap peas" as sugar. Notes after the comma are ignored, states are honoured (sifted, packed, chopped, sliced), and "dried", "cooked", "powdered" or the name of a second food stop a match rather than risk a wrong one. It weighs 97.5 % of cup measures and 98.3 % of spoon measures in an 11,000-line corpus of real recipes.
- The parser now reads `1 cup plus 2 tablespoons`, `1 packed cup`, `juice of 1 lemon`, `1 stick (113 g) butter`, egg sizes, cloves, packets and stated can sizes.
- Lines Fond cannot weigh stay as written and are marked **?**. Tapping one offers the closest foods, "weigh it yourself", or "don't weigh this", for the whole household or one recipe. Settings → Weighing lists what the library still cannot weigh, and the household's corrections.
- **Kosher salt** is inferred per recipe from its salt percentage (bread about 2 % of flour, cookies 0.5–1.5 %, and so on), with the reasoning shown, the weight marked ≈ and a one-tap override. When the amount fits both Diamond Crystal and Morton, Fond says it cannot tell.
- **Weights** lists every line with its figure and its sources, and can write the weights into the recipe as `1 cup (120 g) flour`.
- Baker's percentages use the table's flour and water figures, show salt, take the starter's hydration, and say when a line had to be left out.
- A one-time note that amounts under a gram or two need a 0.01 g scale.
- With AI assist on, the model can suggest which known food an unfamiliar ingredient weighs like. It never applies anything itself.
- The edit page shows each line's weight as you type and lets you teach Fond an ingredient on the spot. Print, shared links and cookbooks weigh the same way, and shared links carry the household's corrections.

### History

- Every recipe has a version number. A save that changes the ingredients or the method starts a new version and keeps the old one; other edits do not.
- A History page lists the versions with who saved each, when and why, shows what changed line by line and word by word, and restores any of them as a new version. The first version and the latest hundred are kept.
- Editing offers an optional "what changed" note.
- Existing libraries get a version 1 for every recipe on first start. No action is needed.

### Also

- Weights a recipe gives in grams are no longer rounded to the nearest five when shown or scaled; ounces are shown to the quarter.
- "2 large eggs" halves to "1 large egg".
- The export includes each recipe's history and the household's weighing corrections.
- New API: `GET /api/recipes/{id}/versions`, `POST /api/recipes/{id}/versions/{n}/restore`, `GET|PUT /api/food-rules`, `DELETE /api/food-rules/{id}`, `POST /api/food-rules/suggest`, `GET /api/ingredient-lines`.

### Upgrading from 1.0

Pull the new image and start it. The database is migrated in place; back up the data folder first if you want a way back, because 1.0 does not know the new tables. "Weigh instead of scooping" has moved from Preferences to Settings → Weighing and keeps its setting.

AUSNUT 2023 is © Food Standards Australia New Zealand, used under CC BY 4.0. USDA data is in the public domain.

## v1.0.0 — 2026-11-25

First release.

- Recipe library with instant search (titles and tags locally, full text of ingredients and steps on the server), filters, favorites, ratings and a cooking log.
- Save from a link, pasted text, or a photo (with AI assist); Android share target, iOS Shortcut and desktop bookmarklet; duplicate detection.
- Extraction from schema.org JSON-LD, microdata and RDFa, recipe-plugin markup and headings; optional OpenAI-compatible fallback.
- Plain-text ingredients with on-the-fly parsing: scaling, metric and US conversion, weight preference, author-supplied alternates, baker's percentages and hydration.
- Cooking view: tick-off ingredients and steps, step timers that complete their step, wake lock, saved progress, inline temperature conversion.
- Cookbooks with chapters; public share links for recipes and cookbooks with link previews and schema.org markup.
- Typeset print preview in three styles and four paper sizes, with QR codes.
- Shopping list grouped by aisle.
- Migration from Mealie: backup zip, recipe export zip, or live API.
- Multi-user household with roles, API tokens, session management, light and dark themes, installable PWA with offline reading.
- Hardened for public exposure: argon2id, rate limiting, CSRF protection, strict CSP, SSRF guard, scratch-based image running unprivileged.
