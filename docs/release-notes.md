Fond 3.1.1 — saving from an iPhone, made plain.

- **One button to set up “Save to Fond”.** **Settings → Save from your phone → Set up Save to Fond** copies your save link and opens the Shortcut. Tap **Add Shortcut**, paste, done. Nothing to type.
- **Save links.** Each person has one. It saves recipes as them and can do nothing else, so it's safe inside a Shortcut, and **Make a new link** retires it.
- **One Shortcut for every Fond.** It holds no address and no key, loads the page on the phone (so sites that turn servers away still save) and says what happened in a notification: saved, already in Fond, or no recipe found, in which case the link is kept to fill in later. It's in [`shortcut/`](https://github.com/au12/fond/tree/main/shortcut) to sign once on a Mac.
- **Clearer steps.** Your own phone's instructions come first, numbered, with what the iPhone will ask along the way (**Paste**, **Always Allow**) and how to use it afterwards. Other devices fold away, and members no longer see the build-it-yourself steps.

```sh
docker run -d --name fond -p 8080:8080 -v ./data:/data ghcr.io/au12/fond:3.1.1
```

Upgrading needs nothing but the new image. An admin makes the Shortcut available once: sign `shortcut/Save to Fond.shortcut` on a Mac and paste its iCloud link into Settings (see [shortcut/README.md](https://github.com/au12/fond/blob/main/shortcut/README.md)). Shortcuts set up with an address and key before 3.1.1 keep working.

See the [changelog](https://github.com/au12/fond/blob/main/CHANGELOG.md) for details.
