// Changes to the shopping list made without signal. A tick in the back of a shop with no reception is
// kept here and sent when the phone is back online, and the list shows it as made in the meantime.

import { api, ApiError } from './api';

export interface Sent { method: string; path: string; body?: unknown; at: number }

const KEY = 'fond:outbox';

function load(): Sent[] {
  try {
    return JSON.parse(localStorage.getItem(KEY) ?? '[]');
  } catch {
    return [];
  }
}
function store(list: Sent[]) {
  try {
    localStorage.setItem(KEY, JSON.stringify(list));
  } catch {
    /* private mode: the change is lost if the app is closed before it's sent */
  }
  outbox.pending = list.length;
}

export const outbox = $state({ pending: load().length });

/** Sends a change, or keeps it to send later when the phone can't reach Fond. Returns null when kept. */
export async function send<T = any>(method: string, path: string, body?: unknown): Promise<T | null> {
  if (outbox.pending) {
    // Older changes go first, so the server sees them in the order they were made.
    store([...load(), { method, path, body, at: Date.now() }]);
    flush();
    return null;
  }
  try {
    return await api<T>(method, path, body);
  } catch (e) {
    if (e instanceof ApiError && e.status === 0) {
      store([...load(), { method, path, body, at: Date.now() }]);
      return null;
    }
    throw e;
  }
}

let flushing: Promise<boolean> | null = null;

/** Sends what is waiting. True when nothing is left. */
export function flush(): Promise<boolean> {
  if (flushing) return flushing;
  flushing = (async () => {
    let list = load();
    while (list.length) {
      const [first, ...rest] = list;
      try {
        await api(first.method, first.path, first.body);
      } catch (e) {
        if (e instanceof ApiError && e.status === 0) return false; // still offline
        // The server refused it (the line was deleted on another phone, say): drop it and go on.
      }
      list = rest;
      store(list);
    }
    return true;
  })().finally(() => (flushing = null));
  return flushing;
}

/** What is waiting, for showing the list as it will be. */
export const waiting = () => load();

if (typeof window !== 'undefined') {
  window.addEventListener('online', () => flush());
  document.addEventListener('visibilitychange', () => document.visibilityState === 'visible' && outbox.pending && flush());
}
