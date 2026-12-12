Fond 3.3.0 — baker's percentages, read the way a bakeshop writes a formula.

- **A stray tap can't move the flour.** Tapping an ingredient's percentage opens **How to count this** instead of marking it as flour on the spot. Recipes that were knocked off by an old tap put themselves right.
- **Every ingredient has a role**: flour, starter, liquid, eggs, fat, sugar, leavening, salt, other, add-in, or on the side. Fond reads it from the line; you can overrule it for the recipe.
- **Sugar and fat** sit beside flour, hydration and salt. Type the **total** to make exactly that much dough.
- **Full formula.** Each group with its ingredients, weights and percentages, and the formula total. **In the mix** counts the water, fat and sugar inside butter, eggs and syrups, so two recipes compare on the same footing. **Balance** sets sugar against flour, fat against eggs, and liquid against flour.
- **Fillings, frostings, glazes and toppings are left out** of the formula.

```sh
docker run -d --name fond -p 8080:8080 -v ./data:/data ghcr.io/au12/fond:3.3.0
```

Upgrading needs nothing but the new image.

See the [changelog](https://github.com/au12/fond/blob/main/CHANGELOG.md) for details.
