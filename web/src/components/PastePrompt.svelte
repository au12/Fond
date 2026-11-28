<script lang="ts">
  // Coming back to Fond from Safari on a phone, the cook has often just copied a recipe's link. Fond offers
  // to save it; Safari shows its own Paste button before anything is read.
  import { fly } from 'svelte/transition';
  import { canReadClipboard, copiedLink } from '../lib/clipboard';
  import { app, openAdd, toast } from '../lib/state.svelte';
  import { ClipboardPaste, X } from '../lib/icons';

  const KEY = 'fond:paste-prompt';
  let show = $state(false);
  let hiddenAt = 0;
  let lastShown = 0;
  let timer = 0;
  const off = () => {
    try {
      return localStorage.getItem(KEY) === 'off';
    } catch {
      return false;
    }
  };
  const phone = matchMedia('(pointer: coarse)').matches && matchMedia('(max-width: 900px)').matches;

  function visibility() {
    if (document.visibilityState === 'hidden') {
      hiddenAt = Date.now();
      show = false;
      return;
    }
    const away = Date.now() - hiddenAt;
    const quiet = ['/login', '/setup'].includes(app.path) || /\/(print|read|cook)$/.test(app.path) || app.path.startsWith('/s/') || app.path.startsWith('/c/');
    if (!phone || !app.user || !hiddenAt || away < 2500 || away > 30 * 60 * 1000 || app.adding || quiet || off() || !canReadClipboard()) return;
    if (Date.now() - lastShown < 90 * 1000) return;
    lastShown = Date.now();
    show = true;
    clearTimeout(timer);
    timer = window.setTimeout(() => (show = false), 12000);
  }

  async function save() {
    show = false;
    const link = await copiedLink();
    if (link) openAdd(link);
    else toast('There’s no link on the clipboard. In Safari, tap Share, then Copy.');
  }
  function never() {
    show = false;
    try {
      localStorage.setItem(KEY, 'off');
    } catch {
      /* nothing to remember it in */
    }
    toast('Fond won’t ask again. You can still tap + and “Save the link you copied”.');
  }
</script>

<svelte:document onvisibilitychange={visibility} />

{#if show}
  <div class="dock" transition:fly={{ y: 24, duration: 220 }}>
    <div class="prompt" role="dialog" aria-label="Save a copied link">
      <button class="go" onclick={save}><ClipboardPaste /><span><b>Save a link you copied?</b><small>Tap here, then tap <b>Paste</b> when it appears.</small></span></button>
      <button class="icon-btn" onclick={() => (show = false)} aria-label="Not now"><X /></button>
      <button class="never" onclick={never}>Don’t ask again</button>
    </div>
  </div>
{/if}

<style>
  .dock { position: fixed; z-index: 46; left: 0; right: 0; bottom: calc(var(--nav-h) + var(--safe-b) + 12px); display: grid; justify-items: center; gap: 6px; pointer-events: none; }
  .prompt { pointer-events: auto; display: flex; flex-wrap: wrap; align-items: center; gap: 0 4px; width: min(440px, calc(100vw - 24px)); padding: 6px 6px 6px 4px; border-radius: 18px; background: var(--surface); box-shadow: var(--shadow-lg), inset 0 0 0 1px var(--line); }
  .go { flex: 1; min-width: 0; display: flex; align-items: center; gap: 12px; padding: 6px 10px; text-align: left; }
  .go > :global(svg) { width: 22px; height: 22px; color: var(--bay); flex: none; }
  .go span { display: grid; }
  .go b { font-size: 0.98rem; }
  .go small { font-size: 0.8rem; color: var(--ink-3); }
  .go small b { font-size: inherit; color: var(--ink-2); }
  .never { flex-basis: 100%; margin: 2px 0 0 44px; padding: 6px 10px 4px 0; text-align: left; font-size: 0.8rem; font-weight: 600; color: var(--ink-3); border-top: 1px solid var(--line); }
</style>
