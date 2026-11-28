// The quickest way to save a recipe from an iPhone needs no setup: copy the link in Safari, come back
// to Fond, tap once. Safari asks before a page reads the clipboard, so it is always on the cook's say-so.

/** The first web link on the clipboard, or null when there is none or the browser said no. */
export async function copiedLink(): Promise<string | null> {
  try {
    const text = (await navigator.clipboard.readText()).trim();
    const m = text.match(/https?:\/\/[^\s<>"']+/i);
    return m ? m[0].replace(/[).,;!?]+$/, '') : null;
  } catch {
    return null;
  }
}

export const canReadClipboard = () => typeof navigator !== 'undefined' && !!navigator.clipboard?.readText;

/**
 * Copies text that is still on its way (a token being made, say). Safari only allows a copy during the
 * tap itself, so the copy starts at once with a promise and the text arrives when it's ready.
 */
export async function copyLater(text: Promise<string>): Promise<void> {
  if (typeof ClipboardItem !== 'undefined' && navigator.clipboard?.write) {
    try {
      await navigator.clipboard.write([new ClipboardItem({ 'text/plain': text.then((t) => new Blob([t], { type: 'text/plain' })) })]);
      return;
    } catch {
      /* fall back below */
    }
  }
  await navigator.clipboard.writeText(await text);
}
