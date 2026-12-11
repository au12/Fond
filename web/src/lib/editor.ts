// The recipe editor's lists: ingredients and steps as rows that can be typed, split, joined, pasted
// into and dragged about. Everything here is plain data, so the rules can be tested without a page.

import type { Line } from './types';

/** One editable line. The id only keeps a row's place on screen while it moves; it is never saved. */
export interface Row { id: number; text: string; h: boolean }
export type Kind = 'ingredient' | 'step';

let nextId = 1;
export const newRow = (text = '', h = false): Row => ({ id: nextId++, text, h });

/** A recipe's lines as rows, with one empty row to type in when there are none. */
export function toRows(lines: Line[] | null | undefined): Row[] {
  const rows = (lines ?? []).map((l) => newRow(l.text, !!l.h));
  return rows.length ? rows : [newRow()];
}

/** The rows as they are saved: tidied, and without the ones left empty. */
export function toLines(rows: { text: string; h: boolean }[]): Line[] {
  const out: Line[] = [];
  for (const r of rows) {
    let text = r.text.replace(/\s+/g, ' ').trim();
    if (r.h) text = text.replace(/^#+\s*/, '').replace(/\s*:$/, '');
    if (text) out.push({ text, h: r.h });
  }
  return out;
}

const BULLET = /^(?:[-–—*•·◦▪■□▢☐]|\[\s?\])\s+/;
const NUMBER = /^(?:step\s*)?\d{1,2}[.):]\s+/i;

/** A line that names a section: "# For the filling", or a short "For the filling:" with no amounts in it. */
function asHeading(line: string): string | null {
  if (/^#+\s*\S/.test(line)) return line.replace(/^#+\s*/, '').replace(/\s*:$/, '');
  if (/:$/.test(line) && !/\d/.test(line) && line.length < 60) return line.replace(/\s*:$/, '');
  return null;
}

/**
 * Pasted text as rows. Ingredients are one per line. Steps are one per paragraph when the text has
 * blank lines between them, otherwise one per line. Bullets and step numbers are dropped.
 */
export function parsePasted(text: string, kind: Kind): { text: string; h: boolean }[] {
  const lines = text.replace(/\r\n?/g, '\n').split('\n').map((l) => l.replace(/\s+/g, ' ').trim());
  const paragraphs = kind === 'step' && lines.join('\n').trim().includes('\n\n');
  const out: { text: string; h: boolean }[] = [];
  let open = false; // the last row is a paragraph still being gathered
  for (const raw of lines) {
    if (!raw) {
      open = false;
      continue;
    }
    const heading = asHeading(raw);
    if (heading != null) {
      if (heading) out.push({ text: heading, h: true });
      open = false;
      continue;
    }
    let line = raw.replace(BULLET, '');
    if (kind === 'step') line = line.replace(NUMBER, '');
    if (!line) continue;
    if (paragraphs && open) out[out.length - 1].text += ' ' + line;
    else out.push({ text: line, h: false });
    open = paragraphs;
  }
  return out;
}

/** Where the rows that move with row i end: a heading takes its section along, anything else moves alone. */
export function blockEnd(rows: { h: boolean }[], i: number): number {
  if (!rows[i]?.h) return i + 1;
  let j = i + 1;
  while (j < rows.length && !rows[j].h) j++;
  return j;
}

export interface Unit { start: number; end: number }

/**
 * What a drag of row i moves among. A plain row moves among single rows. A heading moves its whole
 * section among the other sections; rows above the first heading belong to no section and stay on top,
 * so `min` is the first place a section may land.
 */
export function dragUnits(rows: { h: boolean }[], i: number): { units: Unit[]; u: number; min: number } {
  if (!rows[i].h) return { units: rows.map((_, k) => ({ start: k, end: k + 1 })), u: i, min: 0 };
  const units: Unit[] = [];
  let k = 0;
  if (!rows[0].h) {
    k = rows.findIndex((r) => r.h);
    units.push({ start: 0, end: k });
  }
  const min = units.length;
  let u = min;
  while (k < rows.length) {
    const end = blockEnd(rows, k);
    if (k === i) u = units.length;
    units.push({ start: k, end });
    k = end;
  }
  return { units, u, min };
}

export interface Box { top: number; height: number }

/**
 * Where unit u lands when it has been dragged dy from its place. Going down it passes a unit once its
 * bottom edge crosses that unit's middle; going up, once its top edge does.
 */
export function dropTarget(boxes: Box[], u: number, dy: number, min = 0): number {
  const top = boxes[u].top + dy;
  const bottom = top + boxes[u].height;
  let t = u;
  for (let k = u + 1; k < boxes.length && bottom > boxes[k].top + boxes[k].height / 2; k++) t = k;
  if (t === u) for (let k = u - 1; k >= min && top < boxes[k].top + boxes[k].height / 2; k--) t = k;
  return t;
}

/** How far unit u travels to settle in place t. */
export function settleOffset(boxes: Box[], u: number, t: number): number {
  let dy = 0;
  for (let k = u + 1; k <= t; k++) dy += boxes[k].height;
  for (let k = t; k < u; k++) dy -= boxes[k].height;
  return dy;
}

/** The rows with unit u moved to where unit t was. */
export function moveUnit<T>(rows: T[], units: Unit[], u: number, t: number): T[] {
  if (t === u || !units[u] || !units[t]) return rows;
  const block = rows.slice(units[u].start, units[u].end);
  const rest = [...rows.slice(0, units[u].start), ...rows.slice(units[u].end)];
  rest.splice(t > u ? units[t].end - block.length : units[t].start, 0, ...block);
  return rest;
}

/** The rows with row i (and its section, for a heading) moved one place up or down. */
export function nudge<T extends { h: boolean }>(rows: T[], i: number, by: -1 | 1): T[] {
  const { units, u, min } = dragUnits(rows, i);
  const t = u + by;
  return t < min || t >= units.length ? rows : moveUnit(rows, units, u, t);
}
