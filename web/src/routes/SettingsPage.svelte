<script lang="ts">
  import ResolveSheet from '../components/ResolveSheet.svelte';
  import TwoFactor from '../components/TwoFactor.svelte';
  import { api, del, get, post, put } from '../lib/api';
  import { allFoods, foodById, type Rule } from '../lib/foods';
  import { lookup, parseIngredient, show } from '../lib/ingredients';
  import { dict, ensureFoods, removeRule, saveRule } from '../lib/weigh.svelte';
  import { app, go, loadCookbooks, loadRecipes, logout, oops, prefs, savePrefs, setSession, timeAgo, toast } from '../lib/state.svelte';
  import { wakeSupported } from '../lib/wake';
  import { Bot, ChevronRight, Copy, Download, KeyRound, Loader, Plus, LogOut, Scale, Settings, Share, Smartphone, Trash, Upload, Users, Wand, X } from '../lib/icons';
  import type { User } from '../lib/types';

  let { tab }: { tab: string } = $props();
  const admin = $derived(app.user?.role === 'admin');
  const pf = $derived(prefs());
  const origin = $derived(app.origin || location.origin);
  const current = $derived(tab || 'prefs');
  const tabs = $derived([
    ['prefs', 'Preferences', Settings], ['weigh', 'Weighing', Scale], ['share', 'Save from your phone', Smartphone],
    ...(admin ? ([['import', 'Import', Upload], ['people', 'Household', Users], ['ai', 'AI assist', Bot]] as const) : []),
    ['account', 'Account', KeyRound],
  ] as const);

  // ---- account
  let name = $state(app.user?.name ?? '');
  let curPw = $state('');
  let newPw = $state('');
  let sessions = $state<any[]>([]);
  let tokens = $state<any[]>([]);
  let freshToken = $state('');
  // ---- people
  let users = $state<User[]>([]);
  let nu = $state({ username: '', name: '', password: '', role: 'member' });
  // ---- import
  let mealieUrl = $state('');
  let mealieToken = $state('');
  let localFiles = $state<{ name: string; size: number; kind: string; app: string }[]>([]);
  // A Fond backup is merged into the library, or replaces it.
  let restoreMode = $state<'merge' | 'replace'>('merge');
  let jobApp = $state('');
  let job = $state<any>(null);
  let uploading = $state(0);
  // ---- ai
  let ai = $state({ baseUrl: '', model: '', apiKey: '', hasKey: false });
  // ---- weighing
  let libraryLines = $state<{ t: string; n: number; r: number[] }[] | null>(null);
  let fixing = $state(false);
  let fixLine = $state('');
  let asking = $state(false);
  let hints = $state<Record<string, string>>({});

  /** Every measured line in the library, sorted into what Fond can weigh and what it cannot. */
  const audit = $derived.by(() => {
    dict.rev;
    if (!libraryLines || !dict.ready) return null;
    const o = { scale: 1, system: 'metric' as const, weigh: true, fractions: true, flour: pf.flour };
    let measured = 0;
    let weighed = 0;
    const missed = new Map<string, { name: string; shown: string; n: number; line: string; top: number; recipes: Set<number> }>();
    for (const l of libraryLines) {
      const p = parseIngredient(l.t);
      const s = show(p, o);
      if (!s.measurable) continue;
      measured += l.n;
      if (s.weighed) {
        weighed += l.n;
        continue;
      }
      const m = lookup(p);
      const name = m.phrase || p.rest.toLowerCase();
      const e = missed.get(name) ?? { name, shown: name, n: 0, line: l.t, top: 0, recipes: new Set<number>() };
      e.n += l.n;
      if (l.n > e.top) [e.top, e.line, e.shown] = [l.n, l.t, (m.name || name).toLowerCase()];
      l.r.forEach((id) => e.recipes.add(id));
      missed.set(name, e);
    }
    return { measured, weighed, missed: [...missed.values()].sort((a, b) => b.n - a.n) };
  });
  const describe = (r: Rule) =>
    r.action === 'skip' ? 'left as written' : r.action === 'map' ? `weighed like ${foodById(r.foodId ?? '')?.n ?? r.foodId}` : r.gPerMl ? `${Math.round(r.gPerMl * 236.588)} g a cup` : `${r.gEach} g each`;

  async function askAll() {
    if (!audit) return;
    asking = true;
    try {
      const names = audit.missed.slice(0, 40).map((x) => x.name);
      const res = await post<{ suggestions: Record<string, string> }>('/food-rules/suggest', { phrases: names, foods: allFoods().filter((f) => !f.z).map((f) => [f.id, f.n]) });
      hints = res.suggestions;
      const n = Object.keys(hints).length;
      toast(n ? `${n} suggestion${n === 1 ? '' : 's'} to look over` : 'The model found nothing close enough');
    } catch (err) {
      oops(err);
    } finally {
      asking = false;
    }
  }
  async function accept(name: string) {
    try {
      await saveRule({ phrase: audit?.missed.find((x) => x.name === name)?.shown ?? name, action: 'map', foodId: hints[name], source: 'ai' });
      delete hints[name];
    } catch (err) {
      oops(err);
    }
  }

  $effect(() => {
    if (current === 'account' || current === 'share') {
      get('/me/sessions').then((x) => (sessions = x)).catch(() => {});
      get('/me/tokens').then((x) => (tokens = x)).catch(() => {});
    }
    if (current === 'share' && !saveUrl) loadSaveLink().catch(() => {});
    if (current === 'people' && admin) get('/users').then((x) => (users = x)).catch(oops);
    if (current === 'import' && admin) get('/import/local').then((x) => (localFiles = x)).catch(() => {});
    if (current === 'ai' && admin) get('/settings/ai').then((x) => (ai = { ...x, apiKey: '' })).catch(() => {});
    if (current === 'weigh') {
      ensureFoods();
      get('/ingredient-lines').then((x) => (libraryLines = x.lines)).catch(() => {});
    }
  });

  async function saveName(e: SubmitEvent) {
    e.preventDefault();
    try {
      setSession(await put('/me', { name }));
      toast('Name updated');
    } catch (err) {
      oops(err);
    }
  }
  async function changePw(e: SubmitEvent) {
    e.preventDefault();
    try {
      await put('/me/password', { current: curPw, password: newPw });
      curPw = newPw = '';
      toast('Password changed. Other devices were signed out.');
    } catch (err) {
      oops(err);
    }
  }
  async function makeToken(label: string) {
    try {
      const t = await post('/me/tokens', { name: label });
      freshToken = t.token;
      tokens = await get('/me/tokens');
    } catch (err) {
      oops(err);
    }
  }
  // Each person's save link: the one thing the "Save to Fond" Shortcut needs. It can save recipes and
  // nothing else, and stays the same on every phone until it is replaced.
  let saveUrl = $state('');
  let setupFailed = $state(false);
  const loadSaveLink = (fresh = false) =>
    (fresh ? post('/me/savelink') : get('/me/savelink')).then((x) => (saveUrl = (app.origin || location.origin) + x.path));
  async function setUpShortcut() {
    if (!saveUrl || !app.shortcut) return;
    try {
      await navigator.clipboard.writeText(saveUrl);
    } catch {
      setupFailed = true;
      toast('Fond couldn’t copy your save link. Copy it from the box below, then tap the button again.', { bad: true });
      return;
    }
    toast('Save link copied. Tap Add Shortcut, then paste.');
    setTimeout(() => (location.href = app.shortcut), 350);
  }
  async function newSaveLink() {
    if (!confirm('Make a new save link? “Save to Fond” stops working on every phone until it’s set up again with the new link.')) return;
    try {
      await loadSaveLink(true);
      toast('New save link made. Set up Save to Fond again on each phone.');
    } catch (err) {
      oops(err);
    }
  }
  const ua = navigator.userAgent;
  const ios = /iPhone|iPad|iPod/.test(ua) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
  const android = /Android/.test(ua);
  const mine = ios ? 'ios' : android ? 'android' : '';
  let shortcutLink = $state(app.shortcut);
  async function saveShortcut(e: SubmitEvent) {
    e.preventDefault();
    try {
      app.shortcut = (await put('/settings/shortcut', { url: shortcutLink })).url;
      toast(shortcutLink ? 'Everyone can now set up “Save to Fond” in one tap' : 'Back to the Shortcut that comes with Fond');
    } catch (err) {
      oops(err);
    }
  }
  async function copy(text: string, what = 'Copied') {
    await navigator.clipboard.writeText(text);
    toast(what);
  }
  async function addUser(e: SubmitEvent) {
    e.preventDefault();
    try {
      await post('/users', nu);
      nu = { username: '', name: '', password: '', role: 'member' };
      users = await get('/users');
      toast('Account created');
    } catch (err) {
      oops(err);
    }
  }
  async function removeUser(u: User) {
    if (!confirm(`Remove ${u.name}’s account? Their recipes stay in the library.`)) return;
    await del(`/users/${u.id}`).catch(oops);
    users = await get('/users');
  }
  async function reset2fa(u: User) {
    if (!confirm(`Turn off two-step sign-in for ${u.name}? They can sign in with just their password, and turn it on again.`)) return;
    try {
      await put(`/users/${u.id}`, { resetTwoFactor: true });
      users = await get('/users');
      toast('Two-step sign-in is off for ' + u.name);
    } catch (err) {
      oops(err);
    }
  }
  async function resetPw(u: User) {
    const pw = prompt(`New password for ${u.name} (at least 8 characters)`);
    if (!pw) return;
    try {
      await put(`/users/${u.id}`, { password: pw });
      toast('Password reset');
    } catch (err) {
      oops(err);
    }
  }

  function watch(id: string) {
    job = { state: 'running', done: 0, total: 0, current: '', problems: [] };
    const poll = async () => {
      try {
        job = await get(`/jobs/${id}`);
      } catch {
        return;
      }
      if (job.state === 'running') setTimeout(poll, 500);
      else {
        loadRecipes();
        loadCookbooks();
      }
    };
    poll();
  }
  function upload(e: Event, mode: 'merge' | 'replace' = 'merge') {
    const input = e.target as HTMLInputElement;
    const f = input.files?.[0];
    input.value = '';
    if (!f) return;
    if (mode === 'replace' && !confirm('Replace everything in this library with the backup? Every recipe, cookbook, correction, meal plan and shopping list here now is deleted first. This can’t be undone.')) return;
    const fd = new FormData();
    fd.append('mode', mode);
    fd.append('file', f);
    const xhr = new XMLHttpRequest();
    xhr.open('POST', '/api/import/file');
    xhr.upload.onprogress = (ev) => (uploading = ev.lengthComputable ? Math.max(0.01, ev.loaded / ev.total) : 0.01);
    xhr.onload = () => {
      uploading = 0;
      try {
        const res = JSON.parse(xhr.responseText);
        if (xhr.status < 300) {
          jobApp = res.name ?? '';
          watch(res.job);
        } else toast(res.error ?? 'Upload failed', { bad: true, ms: 8000 });
      } catch {
        toast(xhr.status === 413 ? 'Your reverse proxy rejected the upload as too large. Put the file in Fond’s import folder instead.' : 'Upload failed', { bad: true, ms: 8000 });
      }
    };
    xhr.onerror = () => { uploading = 0; toast('Upload failed', { bad: true }); };
    uploading = 0.01;
    xhr.send(fd);
  }
  async function fromApi(e: SubmitEvent) {
    e.preventDefault();
    try {
      jobApp = 'Mealie';
      watch((await post('/import/mealie-api', { url: mealieUrl, token: mealieToken })).job);
    } catch (err) {
      oops(err);
    }
  }
  async function fromLocal(file: string, kind: string) {
    const mode = kind === 'fond' ? restoreMode : 'merge';
    if (mode === 'replace' && !confirm('Replace everything in this library with the backup? This can’t be undone.')) return;
    try {
      const res = await post('/import/local', { file, mode });
      jobApp = res.name ?? '';
      watch(res.job);
    } catch (err) {
      oops(err);
    }
  }
  async function saveAI(e: SubmitEvent) {
    e.preventDefault();
    try {
      const res = await put('/settings/ai', { baseUrl: ai.baseUrl, model: ai.model, apiKey: ai.apiKey, keepKey: !ai.apiKey && ai.hasKey });
      ai = { ...res, apiKey: '' };
      setSession(await get('/me'));
      toast(res.baseUrl ? 'AI assist is on' : 'AI assist is off');
    } catch (err) {
      oops(err);
    }
  }
  const bookmarklet = $derived(
    `javascript:(()=>{const f=document.createElement('form');f.method='POST';f.action='${origin}/share';f.target='_blank';for(const[k,v]of[['url',location.href],['html',document.documentElement.outerHTML.slice(0,3500000)]]){const i=document.createElement('input');i.type='hidden';i.name=k;i.value=v;f.appendChild(i)}document.body.appendChild(f);f.submit();f.remove()})()`,
  );
  const device = (ua: string) => (/iPhone|iPad/.test(ua) ? 'iPhone or iPad' : /Android/.test(ua) ? 'Android' : /Mac/.test(ua) ? 'Mac' : /Windows/.test(ua) ? 'Windows PC' : 'Browser');
</script>

<div class="page settings">
  <h1 class="page-title">Settings</h1>
  <div class="layout">
    <nav aria-label="Settings sections">
      {#each tabs as [key, label, Icon]}
        <a href={`/settings/${key}`} class:on={current === key}><Icon />{label}</a>
      {/each}
      <button onclick={logout}><LogOut />Sign out</button>
    </nav>

    <div class="pane">
      {#if current === 'prefs'}
        <section>
          <h2>How recipes are shown</h2>
          <p class="muted">These are your defaults. You can still switch units on any recipe while you cook.</p>
          <div class="opt">
            <div><b>Measurements</b><span>Convert every recipe, or leave them as the author wrote them.</span></div>
            <div class="seg">
              {#each [['original', 'As written'], ['metric', 'Metric'], ['us', 'US']] as [v, l]}<button class:on={pf.system === v} onclick={() => savePrefs({ system: v as any })}>{l}</button>{/each}
            </div>
          </div>
          <div class="opt">
            <div><b>Oven temperatures</b><span>Convert temperatures written inside the steps.</span></div>
            <div class="seg">
              {#each [['original', 'Follow units'], ['C', '°C'], ['F', '°F']] as [v, l]}<button class:on={pf.temp === v} onclick={() => savePrefs({ temp: v as any })}>{l}</button>{/each}
            </div>
          </div>
          <div class="opt">
            <div><b>Fractions</b><span>Write 1½ cups instead of 1.5 cups.</span></div>
            <button class="switch" role="switch" aria-checked={pf.fractions} aria-label="Use fractions" onclick={() => savePrefs({ fractions: !pf.fractions })}></button>
          </div>
          <div class="opt">
            <div><b>Nutrition</b><span>Show calories, protein, fat and carbohydrate on each recipe, estimated from its ingredients with USDA data.</span></div>
            <button class="switch" role="switch" aria-checked={pf.nutrition} aria-label="Show nutrition" onclick={() => savePrefs({ nutrition: !pf.nutrition })}></button>
          </div>
          <div class="opt">
            <div><b>Baker’s percentages</b><span>Remember when you turn them on for a bread or pastry recipe.</span></div>
            <button class="switch" role="switch" aria-checked={pf.baker} aria-label="Baker's percentages" onclick={() => savePrefs({ baker: !pf.baker })}></button>
          </div>
        </section>
        <section>
          <h2>While you cook</h2>
          <div class="opt">
            <div><b>Keep the screen awake</b><span>{wakeSupported ? 'The screen stays on while a recipe is open.' : 'This browser doesn’t support keeping the screen awake.'}</span></div>
            <button class="switch" role="switch" aria-checked={pf.awake} aria-label="Keep screen awake" onclick={() => savePrefs({ awake: !pf.awake })}></button>
          </div>
          <div class="opt">
            <div><b>Appearance</b></div>
            <div class="seg">
              {#each [['auto', 'Match device'], ['light', 'Light'], ['dark', 'Dark']] as [v, l]}<button class:on={pf.theme === v} onclick={() => savePrefs({ theme: v as any })}>{l}</button>{/each}
            </div>
          </div>
        </section>
      {:else if current === 'weigh'}
        <section>
          <h2>Weighing</h2>
          <p class="muted">Fond can show cups and spoons as grams. The <b>Weigh</b> button on a recipe does it for that recipe; this sets how recipes open.</p>
          <div class="opt">
            <div><b>Weigh instead of scooping</b><span>Open every recipe with volumes shown as weights. Counted things, like 3 eggs, keep their count and gain a weight beside it.</span></div>
            <button class="switch" role="switch" aria-checked={pf.weigh} aria-label="Prefer weights" onclick={() => savePrefs({ weigh: !pf.weigh })}></button>
          </div>
          <div class="opt">
            <div><b>A cup of flour</b><span>How you fill the cup when a recipe gives no weight. Spooned and levelled is King Arthur’s standard. Dipping the cup into the bag packs in about a fifth more.</span></div>
            <div class="seg">
              {#each [['spoon', 'Spooned · 120 g'], ['dip', 'Dipped · 142 g']] as [v, l]}<button class:on={pf.flour === v} onclick={() => savePrefs({ flour: v as any })}>{l}</button>{/each}
            </div>
          </div>
        </section>
        <section>
          <h2>What Fond couldn’t weigh</h2>
          {#if !audit}
            <p class="muted">Looking through your recipes…</p>
          {:else if audit.measured === 0}
            <p class="muted">No recipe measures anything by volume yet.</p>
          {:else}
            <p class="muted">
              Fond can weigh <b class="num">{audit.weighed.toLocaleString()} of {audit.measured.toLocaleString()}</b> measured lines in your recipes ({Math.floor((100 * audit.weighed) / audit.measured)}%).
              {#if audit.missed.length}Teach it one of these and every recipe that uses it follows.{:else}Nothing is missing.{/if}
            </p>
            {#if audit.missed.length}
              <ul class="list queue">
                {#each audit.missed.slice(0, 60) as x (x.name)}
                  <li>
                    <button class="grow qrow" onclick={() => { fixLine = x.line; fixing = true; }}>
                      <b>{x.shown}</b>
                      <span class="hint">{x.n === 1 ? 'Once' : `${x.n} times`}, as in “{x.line}”</span>
                    </button>
                    {#if hints[x.name]}
                      <span class="suggest"><Wand />like {foodById(hints[x.name])?.n}?</span>
                      <button class="btn sm" onclick={() => accept(x.name)}>Use</button>
                      <button class="icon-btn" onclick={() => delete hints[x.name]} aria-label="Dismiss suggestion"><X /></button>
                    {:else}
                      <button class="icon-btn" onclick={() => { fixLine = x.line; fixing = true; }} aria-label={`Tell Fond how to weigh ${x.name}`}><ChevronRight /></button>
                    {/if}
                  </li>
                {/each}
              </ul>
              {#if audit.missed.length > 60}<p class="hint">And {audit.missed.length - 60} more, each used less often.</p>{/if}
              {#if app.features.ai}
                <button class="btn sm" style:width="fit-content" onclick={askAll} disabled={asking}>{#if asking}<span class="spin" style:display="inline-grid"><Loader /></span>{:else}<Wand />{/if}Suggest matches with AI</button>
                <p class="hint">The model only suggests. Nothing changes until you choose <b>Use</b>.</p>
              {/if}
            {/if}
          {/if}
        </section>
        <section>
          <h2>Your corrections</h2>
          <p class="muted">What your household has taught Fond. Everyone here sees the same weights, and so does anyone you share a recipe with.</p>
          {#if dict.rules.length}
            <ul class="list">
              {#each dict.rules as rule (rule.phrase)}
                <li>
                  <div class="grow"><b>{rule.phrase}</b><span class="hint">{(dict.rev, describe(rule))}{rule.source === 'ai' ? ' · suggested by AI' : ''}</span></div>
                  <button class="icon-btn" onclick={() => removeRule(rule).catch(oops)} aria-label={`Remove the correction for ${rule.phrase}`}><Trash /></button>
                </li>
              {/each}
            </ul>
          {:else}
            <p class="hint">None yet. When Fond marks an ingredient with a <b>?</b>, tap it to say what it is.</p>
          {/if}
        </section>
        <section>
          <h2>Where the weights come from</h2>
          <p class="muted">
            Fond carries its own table of {(dict.rev, allFoods().length) || 'about 250'} foods, built from laboratory measurements in USDA FoodData Central (SR Legacy and FNDDS) and the AUSNUT 2023 food measures, cross-checked against each other and against the weight charts King Arthur Baking and America’s Test Kitchen publish. Where the sources disagree by more than a tenth, Fond shows the weight with ≈.
          </p>
          <p class="hint">USDA data is in the public domain. AUSNUT 2023 is © Food Standards Australia New Zealand, used under CC BY 4.0. {dict.version}</p>
        </section>
      {:else if current === 'share'}
        {#snippet iphone()}
          <div class="ways">
            <div class="way">
              <span class="tag">Easiest · no setup</span>
              <b>Copy the link, come back to Fond</b>
              <ol class="steps tight">
                <li>On the recipe in Safari, tap <b>Share</b> <span class="glyph" aria-hidden="true"><Share /></span>, then <b>Copy</b>.</li>
                <li>Switch back to Fond.</li>
                <li>Tap <b>Save a link you copied?</b> at the bottom of the screen. When your iPhone shows a small <b>Paste</b> button, tap it.</li>
              </ol>
              <p class="hint">No card? Tap <b>+</b>, then <b>Save the link you copied</b>. Works from any app that can copy a link.</p>
              {#if ios && !matchMedia('(display-mode: standalone)').matches}
                <p class="hint">Tip: put Fond on your Home Screen so it’s one tap away. In Safari, tap <b>Share</b>, then <b>Add to Home Screen</b>.</p>
              {/if}
            </div>
            <div class="way">
              <span class="tag">Set up once · then one tap</span>
              <b>“Save to Fond” in Safari’s Share menu</b>
              {#if app.shortcut}
                <ol class="steps tight">
                  <li>
                    <button class="btn primary" onclick={setUpShortcut} disabled={!saveUrl}><Smartphone />Set up Save to Fond</button>
                    <span class="hint block">Fond copies your save link and opens the Shortcut.</span>
                  </li>
                  <li>Tap <b>Add Shortcut</b>. It asks for your save link: tap the box, tap <b>Paste</b>, then <b>Done</b>.</li>
                </ol>
                <div class="using">
                  <b>Using it</b>
                  <p>On a recipe in Safari, tap <b>Share</b> and scroll down to <b>Save to Fond</b>. The first time, your iPhone asks if it can connect to Fond: tap <b>Always Allow</b>. A notification says when the recipe is saved.</p>
                  <p class="hint">To keep it near the top, scroll to the bottom of the Share menu, tap <b>Edit Actions</b> and add <b>Save to Fond</b> to Favorites.</p>
                </div>
              {:else if admin}
                <p>Needs one step from you first, below. After that everyone in the house sets it up with one button.</p>
              {:else}
                <p>Not ready yet: whoever runs Fond needs to finish setting it up. Until then, the copy-and-come-back way works just as well.</p>
              {/if}
              {#if saveUrl && (app.shortcut || admin)}
                <details class="mylink" open={setupFailed}>
                  <summary>Your save link</summary>
                  <p class="hint">The Shortcut uses this to save recipes as you. It can save recipes and do nothing else. Keep it to yourself.</p>
                  <div class="row">
                    <input class="input code" readonly value={saveUrl} onfocus={(e) => e.currentTarget.select()} aria-label="Your save link" />
                    <button class="btn sm" onclick={() => copy(saveUrl, 'Save link copied')}><Copy />Copy</button>
                  </div>
                  <button class="btn sm quiet" onclick={newSaveLink}>Make a new link</button>
                </details>
              {/if}
            </div>
          </div>
          {#if admin}
            <details class="build" open={!app.shortcut}>
              <summary>{app.shortcut ? 'The household’s Shortcut (admin)' : 'Finish setting up Save to Fond (admin, once)'}</summary>
              <p class="muted">Every Fond can use the same “Save to Fond”: it holds no address and no key, and asks each person for their save link when they add it. Fond’s repository has it ready to sign in <code class="code">shortcut/</code>. Or build it on your iPhone:</p>
              <ol class="steps">
                <li>In <b>Shortcuts</b>, tap <b>+</b> and name it <b>Save to Fond</b>. Tap <b>ⓘ</b>, turn on <b>Show in Share Sheet</b>, and let it receive <b>URLs</b> and <b>Safari web pages</b>.</li>
                <li>Add a <b>Text</b> action and leave it empty.</li>
                <li>Add <b>Get Contents of URL</b>. URL: the <b>Text</b>. Method: <code class="code">POST</code>. Request Body: <b>JSON</b>, with a text field <code class="code">url</code> set to <b>Shortcut Input</b>.</li>
                <li>Add <b>Get Dictionary Value</b> for the key <code class="code">message</code>, then <b>Show Notification</b> with that value.</li>
                <li>Tap <b>ⓘ</b> → <b>Setup</b>, add an <b>Import Question</b> for the <b>Text</b> action, and ask “Paste your save link from Fond”.</li>
                <li>Tap <b>Share</b> → <b>Copy iCloud Link</b>, and paste it here:</li>
              </ol>
              <form class="row wrap" onsubmit={saveShortcut}>
                <input class="input grow" bind:value={shortcutLink} placeholder="https://www.icloud.com/shortcuts/…" inputmode="url" autocomplete="off" />
                <button class="btn">{shortcutLink && shortcutLink === app.shortcut ? 'Saved' : 'Save'}</button>
              </form>
              <p class="hint">Leave the Text action empty when you share it, so your own save link doesn’t travel with the Shortcut.</p>
            </details>
          {/if}
        {/snippet}
        {#snippet droid()}
          <ol class="steps">
            <li>Open Fond in Chrome, tap the <b>⋮</b> menu and choose <b>Add to Home screen</b>, then <b>Install</b>.</li>
            <li>On any recipe page, tap <b>Share</b> and pick <b>Fond</b>. The recipe is saved and opens straight away.</li>
          </ol>
        {/snippet}
        {#snippet desk()}
          <p class="muted">Drag this button to your bookmarks bar. Click it on a recipe page to save it.</p>
          <!-- svelte-ignore a11y_invalid_attribute -->
          <a class="btn" style:justify-self="start" style:width="fit-content" href={bookmarklet} onclick={(e) => e.preventDefault()}>Save to Fond</a>
          <p class="hint" style:margin-top="10px">The bookmark sends Fond the page your browser has already loaded, so it also works on sites that turn away automated requests and on pages behind a login. On the Recipes page you can also just paste a link with Ctrl/⌘ V.</p>
        {/snippet}
        {@const parts = [['ios', 'iPhone and iPad', iphone], ['android', 'Android', droid], ['desk', 'Computer', desk]] as const}
        {#if mine}
          {@const first = parts.find((p) => p[0] === mine)!}
          <section><h2>{first[1]}</h2>{@render first[2]()}</section>
          <section>
            <h2 class="small-h">Other devices</h2>
            {#each parts.filter((p) => p[0] !== mine) as p}
              <details class="other"><summary>{p[1]}</summary>{@render p[2]()}</details>
            {/each}
          </section>
        {:else}
          {#each parts as p}
            <section><h2>{p[1]}</h2>{@render p[2]()}</section>
          {/each}
        {/if}
      {:else if current === 'import' && admin}
        {#if job}
          <div class="job" aria-live="polite">
            {#if job.state === 'running'}
              <b>{jobApp ? `Importing from ${jobApp}` : 'Importing'}{job.total ? ` · ${job.done} of ${job.total}` : ''}</b>
              <div class="meter"><i style:width={`${job.total ? (100 * job.done) / job.total : 4}%`}></i></div>
              <span class="hint">{job.current}</span>
            {:else if job.state === 'done'}
              <b>{jobApp === 'Fond backup' ? 'Backup restored' : 'Import finished'}</b>
              <span>{job.imported} recipe{job.imported === 1 ? '' : 's'} added{job.skipped ? `, ${job.skipped} already here` : ''}{job.cookbooks ? `, ${job.cookbooks} cookbook${job.cookbooks === 1 ? '' : 's'}` : ''}{job.failed ? `, ${job.failed} couldn’t be read` : ''}.</span>
              {#each job.problems as p}<span class="hint">{p}</span>{/each}
              <div class="row"><button class="btn primary sm" onclick={() => go('/')}>See your recipes</button><button class="btn quiet sm" onclick={() => (job = null)}>Close</button></div>
            {:else}
              <b class="error-text">Import stopped</b><span>{job.error}</span>
              <div><button class="btn quiet sm" onclick={() => (job = null)}>Close</button></div>
            {/if}
          </div>
        {/if}
        <section>
          <h2>Move from another app</h2>
          <p class="muted">Choose an export and Fond works out which app made it. Recipes, photos, tags, ratings and notes come across, and running an import twice is safe: recipes already here are skipped.</p>
          <ul class="apps">
            <li><b>Mealie</b><span>Settings → Backups → Create, then download the zip. The recipe export from Data Management works too.</span></li>
            <li><b>Tandoor</b><span>Import/Export → Export, choose Default format and all recipes, then download the zip.</span></li>
            <li><b>Paprika</b><span>Select all recipes, then File → Export → Paprika Recipe Format. You get a .paprikarecipes file.</span></li>
            <li><b>Recipe Sage</b><span>Settings → Export your data → JSON-LD. Photos are fetched from Recipe Sage as the recipes come in.</span></li>
          </ul>
          <label class="btn primary" class:busy={!!uploading} style:width="fit-content">
            <Upload />{uploading ? `Uploading ${Math.round(uploading * 100)}%` : 'Choose an export'}
            <input type="file" accept=".zip,.paprikarecipes,.paprikarecipe,.json,application/zip,application/json" hidden onchange={(e) => upload(e)} disabled={!!uploading} />
          </label>
          {#if localFiles.length}
            <p class="hint">Or use a file from Fond’s <code class="code">import</code> folder:</p>
            <div class="row wrap">{#each localFiles as f}<button class="btn sm" onclick={() => fromLocal(f.name, f.kind)}>{f.name} <span class="faint">{f.app} · {(f.size / 1048576).toFixed(1)} MB</span></button>{/each}</div>
          {:else}
            <p class="hint">Very large file? Drop it into the <code class="code">import</code> folder inside Fond’s data folder and reload this page.</p>
          {/if}
          <h3>Straight from a running Mealie</h3>
          <form class="stack" onsubmit={fromApi}>
            <label class="field"><span>Mealie address</span><input class="input" bind:value={mealieUrl} placeholder="http://10.0.10.20:9925" required /></label>
            <label class="field"><span>API token</span><input class="input" bind:value={mealieToken} type="password" autocomplete="off" required /><span class="hint">In Mealie: your profile → <b>Manage Your API Tokens</b>.</span></label>
            <button class="btn" style:width="fit-content">Import from Mealie</button>
          </form>
        </section>
        <section>
          <h2>Back up and restore</h2>
          <p class="muted">Download everything as one zip: every recipe with its history and photo, the cookbooks and their covers, favourites, the household’s weighing corrections, the meal plan and the shopping list.</p>
          <a class="btn" href="/api/export" download style:width="fit-content"><Download />Download a backup</a>
          <h3>Restore a backup</h3>
          <div class="modes" role="radiogroup" aria-label="How to restore">
            <button role="radio" aria-checked={restoreMode === 'merge'} class:on={restoreMode === 'merge'} onclick={() => (restoreMode = 'merge')}>
              <b>Add to this library</b><span>Recipes and cookbooks already here are kept and not doubled. Good for bringing two Fonds together.</span>
            </button>
            <button role="radio" aria-checked={restoreMode === 'replace'} class:on={restoreMode === 'replace'} onclick={() => (restoreMode = 'replace')}>
              <b>Replace everything</b><span>Clears this library first, then puts the backup back exactly as it was. Accounts stay as they are.</span>
            </button>
          </div>
          <label class="btn" class:danger={restoreMode === 'replace'} style:width="fit-content">
            <Upload />{uploading ? `Uploading ${Math.round(uploading * 100)}%` : 'Choose a Fond backup'}
            <input type="file" accept=".zip,application/zip" hidden onchange={(e) => upload(e, restoreMode)} disabled={!!uploading} />
          </label>
          <p class="hint">For a copy of everything, accounts included, back up Fond’s data folder as well.</p>
        </section>
      {:else if current === 'people' && admin}
        <section>
          <h2>Household</h2>
          <p class="muted">Everyone shares one recipe library. Favorites and preferences are personal.</p>
          <ul class="list">
            {#each users as u (u.id)}
              <li>
                <div class="grow"><b>{u.name}</b><span class="hint">{u.username}{u.role === 'admin' ? ', admin' : ''}{u.twoFactor ? ', two-step sign-in' : ''}</span></div>
                {#if u.twoFactor && u.id !== app.user?.id}<button class="btn sm quiet" onclick={() => reset2fa(u)}>Turn off two-step</button>{/if}
                <button class="btn sm quiet" onclick={() => resetPw(u)}>Reset password</button>
                {#if u.id !== app.user?.id}<button class="icon-btn" onclick={() => removeUser(u)} aria-label={`Remove ${u.name}`}><Trash /></button>{/if}
              </li>
            {/each}
          </ul>
          <h3>Add someone</h3>
          <form class="stack" onsubmit={addUser}>
            <div class="two">
              <label class="field"><span>Name</span><input class="input" bind:value={nu.name} required /></label>
              <label class="field"><span>Username</span><input class="input" bind:value={nu.username} autocapitalize="none" required /></label>
            </div>
            <div class="two">
              <label class="field"><span>Password</span><input class="input" type="text" bind:value={nu.password} minlength="8" required autocomplete="off" /></label>
              <label class="field"><span>Role</span><select class="input" bind:value={nu.role}><option value="member">Member</option><option value="admin">Admin</option></select></label>
            </div>
            <button class="btn primary" style:width="fit-content">Create account</button>
          </form>
        </section>
      {:else if current === 'ai' && admin}
        <section>
          <h2>AI assist</h2>
          <p class="muted">Optional. Fond reads most recipe pages on its own. With a model connected it can also rescue pages that have no recipe markup, tidy pasted text, and read recipes from photos (with a vision model). Works with any OpenAI-compatible API, including Ollama on your own server.</p>
          <form class="stack" onsubmit={saveAI}>
            <label class="field"><span>API address</span><input class="input" bind:value={ai.baseUrl} placeholder="http://10.0.10.20:11434/v1" /><span class="hint">Leave empty to turn AI assist off.</span></label>
            <label class="field"><span>Model</span><input class="input" bind:value={ai.model} placeholder="gemma3:12b" /></label>
            <label class="field"><span>API key</span><input class="input" type="password" bind:value={ai.apiKey} placeholder={ai.hasKey ? 'Saved. Type to replace it.' : 'Not needed for Ollama'} autocomplete="off" /></label>
            <button class="btn primary" style:width="fit-content">Save</button>
          </form>
        </section>
      {:else}
        <section>
          <h2>Your account</h2>
          <form class="row" onsubmit={saveName}>
            <label class="field grow"><span>Name</span><input class="input" bind:value={name} required /></label>
            <button class="btn" style:align-self="end">Save</button>
          </form>
          <h3>Change password</h3>
          <form class="stack" onsubmit={changePw}>
            <div class="two">
              <label class="field"><span>Current password</span><input class="input" type="password" bind:value={curPw} autocomplete="current-password" required /></label>
              <label class="field"><span>New password</span><input class="input" type="password" bind:value={newPw} autocomplete="new-password" minlength="8" required /></label>
            </div>
            <button class="btn" style:width="fit-content">Change password</button>
          </form>
        </section>
        <TwoFactor />
        <section>
          <h2>Signed-in devices</h2>
          <ul class="list">
            {#each sessions as s (s.id)}
              <li>
                <div class="grow"><b>{device(s.userAgent)}{s.current ? ' (this device)' : ''}</b><span class="hint">Last used {timeAgo(s.lastSeen)} from {s.ip}</span></div>
                {#if !s.current}<button class="btn sm quiet" onclick={async () => { await del(`/me/sessions/${s.id}`); sessions = await get('/me/sessions'); }}>Sign out</button>{/if}
              </li>
            {/each}
          </ul>
        </section>
        <section>
          <h2>Access tokens</h2>
          <p class="muted">Tokens let shortcuts and scripts save recipes as you. Remove one to cut off whatever uses it.</p>
          <ul class="list">
            {#each tokens as t (t.id)}
              <li>
                <div class="grow"><b>{t.name}</b><span class="hint">{t.lastUsed ? `Last used ${timeAgo(t.lastUsed)}` : 'Never used'}</span></div>
                <button class="icon-btn" onclick={async () => { await del(`/me/tokens/${t.id}`); tokens = await get('/me/tokens'); }} aria-label="Remove token"><Trash /></button>
              </li>
            {/each}
          </ul>
          <div class="row wrap">
            <button class="btn sm" onclick={() => makeToken('Token')}><KeyRound />Create token</button>
            {#if freshToken}<code class="code">{freshToken}</code><button class="btn sm quiet" onclick={() => copy(freshToken, 'Token copied')}><Copy />Copy</button>{/if}
          </div>
        </section>
        <p class="faint small">Fond {app.version}</p>
      {/if}
    </div>
  </div>
</div>

<ResolveSheet bind:open={fixing} line={fixLine} options={{ flour: pf.flour }} />

<style>
  .settings { width: min(1040px, 100%); }
  .layout { display: grid; grid-template-columns: 230px minmax(0, 1fr); gap: 40px; margin-top: 24px; align-items: start; }
  nav { position: sticky; top: 84px; display: grid; gap: 2px; }
  nav a, nav button { display: flex; align-items: center; gap: 10px; padding: 10px 12px; border-radius: 10px; font-weight: 600; font-size: 0.95rem; color: var(--ink-2); text-align: left; }
  nav a:hover, nav button:hover { background: var(--sunk); color: var(--ink); }
  nav a.on { background: var(--wash); color: var(--bay); }
  nav :global(svg) { width: 18px; height: 18px; }
  .pane { display: grid; gap: 34px; min-width: 0; }
  section { display: grid; gap: 14px; }
  h2 { font: 600 1.5rem/1.2 var(--serif); }
  h3 { font: 600 1.1rem/1.2 var(--serif); margin-top: 12px; }
  .opt { display: flex; align-items: center; justify-content: space-between; gap: 18px; padding: 14px 0; border-bottom: 1px solid var(--line); }
  .opt > div:first-child { display: grid; gap: 2px; }
  .opt span { font-size: 0.875rem; color: var(--ink-2); max-width: 52ch; }
  .two { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
  .list li { display: flex; align-items: center; gap: 10px; padding: 12px 0; border-bottom: 1px solid var(--line); }
  .list li > div { display: grid; }
  .qrow { display: grid; text-align: left; }
  .opt .seg { flex: none; }
  .opt .seg button { white-space: nowrap; }
  .queue li { padding: 9px 0; }
  .queue :global(.icon-btn) { width: 36px; height: 36px; }
  .suggest { display: inline-flex; align-items: center; gap: 5px; padding: 3px 10px; border-radius: 999px; background: var(--butter-soft); font-size: 0.84rem; font-weight: 600; white-space: nowrap; }
  .suggest :global(svg) { width: 13px; height: 13px; }
  .steps { list-style: decimal; padding-left: 22px; display: grid; gap: 14px; line-height: 1.55; }
  .steps li::marker { font: 600 1.1rem var(--serif); color: var(--bay); }
  .code { display: inline-block; padding: 3px 8px; border-radius: 6px; background: var(--sunk); font: 500 0.82rem ui-monospace, 'SF Mono', Menlo, Consolas, monospace; word-break: break-all; }
  .kv { display: grid; grid-template-columns: auto 1fr; gap: 8px 14px; margin-top: 10px; align-items: center; font-size: 0.92rem; }
  .kv dt { font-weight: 600; color: var(--ink-2); }
  .kv dd { display: flex; flex-wrap: wrap; align-items: center; gap: 6px; }
  .ways { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
  .way { display: grid; gap: 8px; align-content: start; padding: 16px 18px; border-radius: var(--r-l); background: var(--surface); box-shadow: inset 0 0 0 1px var(--line); }
  .way > b { font: 600 1.08rem/1.25 var(--serif); }
  .way p { font-size: 0.9rem; color: var(--ink-2); line-height: 1.5; }
  .tag { justify-self: start; padding: 2px 9px; border-radius: 999px; background: var(--wash); color: var(--bay); font-size: 0.72rem; font-weight: 700; letter-spacing: 0.03em; text-transform: uppercase; }
  .steps.tight { gap: 12px; }
  .steps.tight li { display: list-item; }
  .build { margin-top: 6px; padding: 14px 16px; border-radius: var(--r-l); background: var(--sunk); }
  .build summary { cursor: pointer; font-weight: 650; }
  .build[open] summary { margin-bottom: 12px; }
  .build form { margin: 4px 0 10px; }
  .build > p.muted { margin-bottom: 12px; font-size: 0.92rem; }
  .hint.block { display: block; margin-top: 6px; }
  .glyph :global(svg) { width: 1em; height: 1em; vertical-align: -0.12em; color: var(--bay); }
  .using { display: grid; gap: 6px; margin-top: 4px; padding: 12px 14px; border-radius: var(--r-m); background: var(--sunk); }
  .using b { font-size: 0.9rem; }
  .using p { font-size: 0.88rem; }
  .mylink { margin-top: 4px; font-size: 0.9rem; }
  .mylink summary { cursor: pointer; font-weight: 600; color: var(--ink-2); }
  .mylink[open] { display: grid; gap: 8px; }
  .mylink .row input { font-size: 0.8rem; min-height: 38px; }
  .mylink .btn.quiet { justify-self: start; padding-left: 0; color: var(--tomato); }
  .other { padding: 12px 0; border-top: 1px solid var(--line); }
  .other summary { cursor: pointer; font-weight: 650; }
  .other[open] summary { margin-bottom: 12px; }
  .small-h { font-size: 1.15rem !important; }
  .job { display: grid; gap: 8px; padding: 16px 18px; border-radius: var(--r-l); background: var(--butter-soft); animation: rise 0.3s var(--ease) both; }
  .apps { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; }
  .apps li { display: grid; gap: 4px; padding: 13px 15px; border-radius: var(--r-m); background: var(--surface); box-shadow: inset 0 0 0 1px var(--line); }
  .apps b { font: 600 1.02rem/1.2 var(--serif); }
  .apps span { font-size: 0.85rem; color: var(--ink-2); line-height: 1.45; }
  .modes { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
  .modes button { display: grid; gap: 4px; padding: 14px 16px; border-radius: var(--r-m); text-align: left; background: var(--surface); box-shadow: inset 0 0 0 1px var(--line-2); transition: box-shadow 0.15s, background 0.15s; }
  .modes button.on { box-shadow: inset 0 0 0 2px var(--bay); background: var(--wash); }
  .modes b { font-size: 0.95rem; }
  .modes span { font-size: 0.84rem; color: var(--ink-2); line-height: 1.45; }
  label.btn.busy { pointer-events: none; opacity: 0.7; }
  .meter { height: 8px; border-radius: 999px; background: color-mix(in srgb, var(--ink) 12%, transparent); overflow: hidden; }
  .meter i { display: block; height: 100%; border-radius: 999px; background: var(--bay); transition: width 0.4s var(--ease); }
  @media (max-width: 820px) {
    .layout { grid-template-columns: 1fr; gap: 20px; }
    /* The sections scroll sideways; the fade at the right edge says there are more. */
    nav { position: static; display: flex; overflow-x: auto; scrollbar-width: none; margin: 0 -16px; padding: 0 44px 0 16px; -webkit-mask-image: linear-gradient(to right, #000 calc(100% - 44px), transparent); mask-image: linear-gradient(to right, #000 calc(100% - 44px), transparent); }
    nav::-webkit-scrollbar { display: none; }
    nav a, nav button { white-space: nowrap; }
    .two, .apps, .modes, .ways { grid-template-columns: 1fr; }
    .opt { flex-wrap: wrap; }
  }
</style>
