Fond 3.1 — cook a recipe one step at a time, save from an iPhone without setup, and share one shopping list that keeps up.

- **Cook mode.** **Start cooking** opens the recipe full screen, one step at a time in big type, with the ingredients that step uses beside it and its timers front and centre. Swipe, tap **Next** or use the arrow keys. Fond picks up at the first step not yet done, and keeps the screen awake.
- **Saving from an iPhone, no setup.** Copy a recipe's link in Safari and switch back to Fond: it offers to save it. **+ → Save the link you copied** does the same any time.
- **“Save to Fond” in two taps.** An admin builds the Shortcut once and saves its iCloud link in **Settings → Save from your phone**. Everyone else copies their key and adds it.
- **Shop for this week, once.** The plan remembers what it put on the shopping list. Meals already there are marked and left out, and a meal whose servings changed replaces its lines instead of adding them again.
- **One list, every phone.** The shopping list and the plan update live everywhere you're signed in. With no signal in the shop, ticks and new lines wait on the phone and sync when it reconnects. **Share** sends the list as text to Messages or Reminders.

```sh
docker run -d --name fond -p 8080:8080 -v ./data:/data ghcr.io/au12/fond:3.1.0
```

Upgrading from 3.0 needs nothing but the new image: the database is migrated on first start. Live updates use a long-lived connection; behind nginx, Nginx Proxy Manager or SWAG they work as is, and the list still catches up every 20 seconds if a proxy holds the connection back.

See the [README](https://github.com/au12/fond#readme) and the [changelog](https://github.com/au12/fond/blob/main/CHANGELOG.md) for details.
