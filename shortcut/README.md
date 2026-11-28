# Save to Fond, the Shortcut

`Save to Fond.shortcut` puts **Save to Fond** in the iPhone and iPad Share menu. It holds no address and
no key, so every Fond can share the same one: when someone adds it, it asks for their **save link**
(Fond → Settings → Save from your phone → Your save link), and that is all it needs.

What it does when shared a page: takes the link, loads the page on the phone (which gets past sites that
turn servers away), sends both to the save link, and shows Fond's answer as a notification, such as
“Saved “Butter Chicken” to Fond.”

## Signing it (once, on a Mac)

Apple only imports signed Shortcuts, and only a Mac signed in to iCloud can sign one.

```sh
python3 shortcut/build.py          # only if build.py changed; the .shortcut file is already built
cd shortcut
shortcuts sign --mode anyone --input "Save to Fond.shortcut" --output "Save to Fond (signed).shortcut"
open "Save to Fond (signed).shortcut"
```

The Shortcuts app opens it and asks for a save link. **Leave the answer empty** and add it: this copy is
only for sharing, and an empty answer keeps your own save link out of it. Then right-click **Save to
Fond** → **Share** → **Copy iCloud Link**.

Paste that link into **Settings → Save from your phone → The household's Shortcut**. Everyone in the
house then sets up with one button. To ship it with Fond for every install, put the link in
`DefaultShortcut` in `internal/app/events.go`.

Set up your own phone afterwards the same way as everyone else, with **Set up Save to Fond** in Settings.
You can delete the empty copy from the Mac once the link is saved.
