Fond 3.1.2 — a nudge to note what changed.

- **What changed?** Saving a new version of a recipe without a note now opens a small prompt asking for one. It's still optional: **Save without a note** saves as before, and **Keep editing** goes back to the recipe. Saves that don't start a new version (tags, notes, photo) aren't asked.

```sh
docker run -d --name fond -p 8080:8080 -v ./data:/data ghcr.io/au12/fond:3.1.2
```

Upgrading needs nothing but the new image.

See the [changelog](https://github.com/au12/fond/blob/main/CHANGELOG.md) for details.
