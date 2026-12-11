<script lang="ts">
  import { fly } from 'svelte/transition';
  import { flip } from 'svelte/animate';
  import Logo from './components/Logo.svelte';
  import AddSheet from './components/AddSheet.svelte';
  import TimerDock from './components/TimerDock.svelte';
  import Login from './routes/Login.svelte';
  import Library from './routes/Library.svelte';
  import RecipePage from './routes/RecipePage.svelte';
  import EditPage from './routes/EditPage.svelte';
  import HistoryPage from './routes/HistoryPage.svelte';
  import Cookbooks from './routes/Cookbooks.svelte';
  import CookbookPage from './routes/CookbookPage.svelte';
  import Shopping from './routes/Shopping.svelte';
  import PlanPage from './routes/PlanPage.svelte';
  import PastePrompt from './components/PastePrompt.svelte';
  import SettingsPage from './routes/SettingsPage.svelte';
  import PrintPage from './routes/PrintPage.svelte';
  import PublicPage from './routes/PublicPage.svelte';
  import ReadPage from './routes/ReadPage.svelte';
  import CookMode from './routes/CookMode.svelte';
  import { app, dismiss, isPublicPath, openAdd, toasts, go } from './lib/state.svelte';
  import { BookOpen, CalendarDays, Plus, Settings, ShoppingBasket, Utensils } from './lib/icons';

  let scrolled = $state(false);
  const seg = $derived(app.path.split('/').filter(Boolean));
  const idOf = (s: string | undefined) => parseInt(s ?? '', 10) || 0;
  const section = $derived(seg[0] === 'books' ? 'books' : seg[0] === 'list' ? 'list' : seg[0] === 'plan' ? 'plan' : seg[0] === 'settings' ? 'settings' : 'recipes');
  const printing = $derived(seg[2] === 'print');
  // Editing is a job with its own two buttons, Cancel and Save; the tab bar steps out of its way.
  const editing = $derived(seg[0] === 'new' || (seg[0] === 'r' && seg[2] === 'edit'));

  // Android "Share to Fond" lands on /share?url=…; some apps put the link in text.
  $effect(() => {
    if (app.user && app.path === '/share') {
      const q = new URLSearchParams(app.query);
      const raw = [q.get('url'), q.get('text'), q.get('title')].filter(Boolean).join(' ');
      const link = raw.match(/https?:\/\/\S+/)?.[0] ?? '';
      go('/', { replace: true });
      openAdd(link || raw, q.get('clip') ?? '');
    }
  });
</script>

<svelte:window
  onscroll={() => (scrolled = scrollY > 4)}
  onfocusin={(e) => {
    // While typing on a phone the tab bar steps aside, instead of riding up on top of the keyboard.
    const t = e.target as HTMLElement;
    if (t.matches?.('input:not([type=checkbox]):not([type=radio]):not([type=range]):not([type=file]), textarea, select, [contenteditable]') && matchMedia('(max-width: 820px)').matches) document.documentElement.classList.add('typing');
  }}
  onfocusout={() => document.documentElement.classList.remove('typing')}
/>

{#if !app.ready}
  <div style="display:grid;place-items:center;height:100dvh;color:var(--bay)"><Logo size={44} /></div>
{:else if isPublicPath(app.path)}
  <PublicPage kind={seg[0] === 's' ? 'recipe' : 'cookbook'} token={seg[1] ?? ''} />
{:else if !app.user}
  <Login />
{:else if seg[0] === 'books' && seg[2] === 'read'}
  {#key idOf(seg[1])}<ReadPage id={idOf(seg[1])} />{/key}
{:else if seg[0] === 'r' && seg[2] === 'cook'}
  {#key idOf(seg[1])}<CookMode id={idOf(seg[1])} />{/key}
{:else if printing}
  <PrintPage kind={seg[0] === 'books' ? 'cookbook' : 'recipe'} id={idOf(seg[1])} />
{:else}
  <div class="shell" class:editing>
    <header class="topbar" class:scrolled>
      <a href="/" class="wordmark" aria-label="Fond, all recipes"><Logo />Fond</a>
      <nav class="topnav" aria-label="Main">
        <a href="/" class:on={section === 'recipes'}>Recipes</a>
        <a href="/books" class:on={section === 'books'}>Cookbooks</a>
        <a href="/plan" class:on={section === 'plan'}>Meal plan</a>
        <a href="/list" class:on={section === 'list'}>Shopping list</a>
      </nav>
      <div class="grow"></div>
      {#if !app.online}<span class="chip" style="color:var(--tomato)">Offline</span>{/if}
      <button class="btn primary desk" onclick={() => openAdd()}><Plus />Add recipe</button>
      <a href="/settings" class="icon-btn" class:on={section === 'settings'} aria-label="Settings"><Settings /></a>
    </header>

    <main>
      {#if seg[0] === 'r' && seg[2] === 'edit'}
        <EditPage id={idOf(seg[1])} />
      {:else if seg[0] === 'r' && seg[2] === 'history'}
        {#key idOf(seg[1])}<HistoryPage id={idOf(seg[1])} />{/key}
      {:else if seg[0] === 'r'}
        {#key idOf(seg[1])}<RecipePage id={idOf(seg[1])} />{/key}
      {:else if seg[0] === 'new'}
        <EditPage id={0} />
      {:else if seg[0] === 'books' && seg[1]}
        {#key idOf(seg[1])}<CookbookPage id={idOf(seg[1])} />{/key}
      {:else if seg[0] === 'books'}
        <Cookbooks />
      {:else if seg[0] === 'list'}
        <Shopping />
      {:else if seg[0] === 'plan'}
        <PlanPage />
      {:else if seg[0] === 'settings'}
        <SettingsPage tab={seg[1] ?? ''} />
      {:else}
        <Library />
      {/if}
    </main>

    <nav class="tabbar" aria-label="Main">
      <a href="/" class:on={section === 'recipes'}><Utensils />Recipes</a>
      <a href="/books" class:on={section === 'books'}><BookOpen />Books</a>
      <button class="add" onclick={() => openAdd()} aria-label="Add recipe"><Plus /></button>
      <a href="/plan" class:on={section === 'plan'}><CalendarDays />Plan</a>
      <a href="/list" class:on={section === 'list'}><ShoppingBasket />List</a>
    </nav>
    <TimerDock />
    <AddSheet />
    <PastePrompt />
  </div>
{/if}

<div class="toasts" aria-live="polite">
  {#each toasts.list as t (t.id)}
    <div class="toast" class:bad={t.bad} animate:flip={{ duration: 200 }} in:fly={{ y: 16, duration: 220 }} out:fly={{ y: 8, duration: 160 }}>
      <span>{t.msg}</span>
      {#if t.action}<button onclick={() => { t.action!.run(); dismiss(t.id); }}>{t.action.label}</button>{/if}
    </div>
  {/each}
</div>
