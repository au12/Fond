// Live updates between the household's phones. The server says what changed ("shopping", "plan") and
// the pages that show it fetch it again. Changes this tab made are not echoed back to it.
//
// A phone in a shop drops in and out of signal, and a phone in a pocket suspends the page, so the stream
// is reopened whenever the app comes back to the front, and checked by polling while it can't connect.

import { CLIENT } from './api';

export const live = $state({ shopping: 0, plan: 0, connected: false });

let es: EventSource | null = null;
let poll = 0;
let running = false;

function bump() {
  live.shopping++;
  live.plan++;
}

function connect() {
  es?.close();
  es = new EventSource('/api/events');
  es.addEventListener('open', () => {
    // Whatever happened while the stream was down is fetched now.
    if (!live.connected) bump();
    live.connected = true;
  });
  es.addEventListener('change', (e) => {
    try {
      const d = JSON.parse((e as MessageEvent).data);
      if (d.by === CLIENT) return;
      if (d.topic === 'shopping') live.shopping++;
      else if (d.topic === 'plan') live.plan++;
    } catch {
      /* a malformed event is ignored */
    }
  });
  es.addEventListener('error', () => {
    live.connected = false;
    // The browser retries on its own unless the stream was refused outright.
    if (es?.readyState === EventSource.CLOSED) setTimeout(() => running && document.visibilityState === 'visible' && connect(), 5000);
  });
}

function visible() {
  if (document.visibilityState !== 'visible') return;
  if (!es || es.readyState === EventSource.CLOSED) connect();
  // Back from the background: the stream may have been quietly cut, so catch up either way.
  bump();
}

export function startLive() {
  if (running || typeof EventSource === 'undefined') return;
  running = true;
  connect();
  document.addEventListener('visibilitychange', visible);
  window.addEventListener('online', visible);
  poll = window.setInterval(() => {
    if (!live.connected && document.visibilityState === 'visible') bump();
  }, 20000);
}

export function stopLive() {
  running = false;
  es?.close();
  es = null;
  live.connected = false;
  clearInterval(poll);
  document.removeEventListener('visibilitychange', visible);
  window.removeEventListener('online', visible);
}
