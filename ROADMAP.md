# Roadmap

What Fond has, what might come next, and what was decided against for now (with why, so it isn't argued again from scratch). The details of each release are in [CHANGELOG.md](CHANGELOG.md).

## Shipped

- **v3.4.3** — Fixes found by fuzzing: thousands separators, compound measures (“1 lb 8 oz”), temperature ranges and freezer temperatures, and a damaged backup can no longer empty the library on restore.
- **v3.4.2** — Swaps find the salt in recipes grouped by ingredient; change a cookbook's cover or delete it in the apps; recipe controls no longer stick to the top in the apps.
- **v3.4.1** — Swap an ingredient for today (salted and unsalted butter rebalance the salt), on the web and in the apps.
- **v3.4.0** — Native apps for iPhone, iPad and Android, attached to each release; a revocable sign-in token for each phone.
- **v3.3.0 – v3.3.1** — Baker's percentages read the way a bakeshop writes a formula (Gisslen, *Professional Baking*, chapter 2): a role for every ingredient, the full formula, and a four-figure Balance.
- **v3.2.0** — Recipe editing rebuilt: rows to type into and drag, sections as a button, nothing lost when an edit is interrupted; a tidier phone layout.
- **v3.1.0 – v3.1.2** — Cook mode with big timers, saving from an iPhone made plain, a smarter weekly shop, a note prompt for new versions.
- **v3.0.0** — Meal plan, a shopping list that adds up, nutrition (can be switched off), cookbooks that read like books, printing and export at several sizes, imports from Paprika, Tandoor and Recipe Sage, restore from a Fond backup, two-step sign-in.
- **v2.1.0** — Cookbook pages typeset like a printed book, with a leather cover of their own for every book.
- **v2.0.0** — One-tap weights for cups and spoons, cross-checked from several sources; recipe history with versions to go back to; baker's percentages.
- **v1.0.0** — The first public release: import from any recipe page, save from a phone's share sheet, typeset recipes for sharing and printing, check-off ingredients and steps, step timers, metric and US units, Mealie import.

## Ideas

- The web-only screens in the apps: teaching Fond an ingredient it can't weigh, choosing how a line counts in the baker's formula, the full formula sheet, printing.
- Sharing a photo to the apps to import a recipe from it.

## Deferred

- **Regional measures** (Australian tablespoons, UK pints and the like). Not wanted for now; revisit if someone asks for them.
- **AI suggestions for ingredients Fond can't weigh.** Only behind an AI setting, and low priority, since there are no plans to use an AI API.
- **A Play Store or App Store listing.** The apps come from this repository's releases (and TestFlight). A store listing would change how Android updates arrive; revisit if the apps are offered to people outside the household.
