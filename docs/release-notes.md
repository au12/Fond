Fond 3.2.0 — edit a recipe like a list.

- **Rows, not a text box.** Every ingredient and every step is a row you type straight into. Return starts the next one; steps number themselves.
- **Sections are a button.** **Add section** makes “For the filling”. No `#` to type.
- **Drag to reorder.** Drag a row by its handle with a finger or the mouse; drag a section name and its whole section comes along.
- **Paste a list** and it becomes rows. **×** removes a row, with Undo.
- **Nothing lost.** An interrupted edit is kept on that device and picked up next time; Cancel offers Undo.
- **Tidier on a phone.** “What changed?” opens in the middle of the screen. Servings, Baker's %, units and Weigh sit in an even grid, and the baker's figures are an even table.

```sh
docker run -d --name fond -p 8080:8080 -v ./data:/data ghcr.io/au12/fond:3.2.0
```

Upgrading needs nothing but the new image.

See the [changelog](https://github.com/au12/fond/blob/main/CHANGELOG.md) for details.
