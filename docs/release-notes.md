Fond 3.3.1 — one convention for every baker's figure.

- **Sugar and fat read the same everywhere.** Every figure is an ingredient's weight divided by the flour's, as weighed. **In the mix**, which counted the fat and sugar inside each ingredient and so showed a second, different figure for each, is gone.
- **Balance** is four figures, each a ratio with its percentage: tougheners to tenderizers, sugar to fat, eggs to fat, and liquid to sugar. Each says what higher and lower mean, and what is usual for cakes, cookies and pastry.

```sh
docker run -d --name fond -p 8080:8080 -v ./data:/data ghcr.io/au12/fond:3.3.1
```

Upgrading needs nothing but the new image.

See the [changelog](https://github.com/au12/fond/blob/main/CHANGELOG.md) for details.
