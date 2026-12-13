Fond 3.4.0 — phone apps.

- **Fond for iPhone and iPad, and for Android.** Native apps with timers that ring with the screen off, cook mode, the shopping list and meal plan, the cookbooks, and **Save to Fond** in the share sheet. They read recipes exactly as the web app does. Get them from the [android-latest](https://github.com/au12/Fond/releases/tag/android-latest) and [ios-latest](https://github.com/au12/Fond/releases/tag/ios-latest) releases; setup is in [docs/apps.md](https://github.com/au12/Fond/blob/main/docs/apps.md).
- **Each phone signs in with a token of its own**, listed under **Settings → API tokens**, where you can sign it out. The apps need this release or later.

```sh
docker run -d --name fond -p 8080:8080 -v ./data:/data ghcr.io/au12/fond:3.4.0
```

Upgrading needs nothing but the new image.

See the [changelog](https://github.com/au12/fond/blob/main/CHANGELOG.md) for details.
