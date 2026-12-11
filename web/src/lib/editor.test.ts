import { describe, expect, it } from 'vitest';
import { blockEnd, dragUnits, dropTarget, moveUnit, nudge, parsePasted, settleOffset, toLines, toRows } from './editor';

const rows = (...texts: string[]) => texts.map((t) => ({ text: t.replace(/^# /, ''), h: t.startsWith('# ') }));
const names = (r: { text: string; h: boolean }[]) => r.map((x) => (x.h ? '# ' : '') + x.text);

describe('rows and lines', () => {
  it('always gives one row to type in', () => {
    expect(toRows([]).map((r) => r.text)).toEqual(['']);
    expect(toRows(null)).toHaveLength(1);
  });

  it('keeps headings and gives every row its own id', () => {
    const r = toRows([{ text: 'For the dough', h: true }, { text: '500 g flour' }]);
    expect(r.map((x) => x.h)).toEqual([true, false]);
    expect(new Set(r.map((x) => x.id)).size).toBe(2);
  });

  it('saves tidy lines and drops empty rows', () => {
    expect(toLines(rows('  2  cups   flour ', '', '   ', '# For the filling:', '# ', '6 apples'))).toEqual([
      { text: '2 cups flour', h: false },
      { text: 'For the filling', h: true },
      { text: '6 apples', h: false },
    ]);
  });

  it('round-trips a recipe untouched', () => {
    const lines = [{ text: 'Dough', h: true }, { text: '500 g flour', h: false }, { text: '10 g salt', h: false }];
    expect(toLines(toRows(lines))).toEqual(lines);
  });
});

describe('pasting', () => {
  it('takes ingredients one per line and drops bullets', () => {
    expect(names(parsePasted('• 2 cups flour\r\n- 1 tsp salt\n\n▢ 3 eggs\n', 'ingredient'))).toEqual(['2 cups flour', '1 tsp salt', '3 eggs']);
  });

  it('keeps an amount that looks like a list number', () => {
    expect(names(parsePasted('1 egg\n2 cups milk\n10 g salt', 'ingredient'))).toEqual(['1 egg', '2 cups milk', '10 g salt']);
  });

  it('reads section names', () => {
    expect(names(parsePasted('# Dough\n500 g flour\nFor the filling:\n6 apples\nSalt: 1 tsp', 'ingredient'))).toEqual([
      '# Dough', '500 g flour', '# For the filling', '6 apples', 'Salt: 1 tsp',
    ]);
  });

  it('takes steps one per line when there are no blank lines, without their numbers', () => {
    expect(names(parsePasted('1. Heat the oven.\n2) Mix.\nStep 3: Bake for 20 minutes.', 'step'))).toEqual(['Heat the oven.', 'Mix.', 'Bake for 20 minutes.']);
  });

  it('takes steps one per paragraph when there are blank lines', () => {
    expect(names(parsePasted('Heat the oven\nto 375°F.\n\nMix the flour\nand salt.\n\n\nBake.', 'step'))).toEqual(['Heat the oven to 375°F.', 'Mix the flour and salt.', 'Bake.']);
  });

  it('lifts a section name out of the paragraph under it', () => {
    expect(names(parsePasted('For the sauce:\nSimmer the tomatoes.\n\nServe.', 'step'))).toEqual(['# For the sauce', 'Simmer the tomatoes.', 'Serve.']);
  });

  it('gives nothing for blank text', () => {
    expect(parsePasted(' \n \n', 'step')).toEqual([]);
  });
});

describe('moving', () => {
  const list = rows('salt', '# Dough', 'flour', 'water', '# Filling', 'apples', '# Glaze');

  it('moves a heading with its section and a plain row alone', () => {
    expect(blockEnd(list, 1)).toBe(4);
    expect(blockEnd(list, 6)).toBe(7);
    expect(blockEnd(list, 2)).toBe(3);
  });

  it('drags a plain row among single rows', () => {
    const d = dragUnits(list, 2);
    expect(d.units).toHaveLength(7);
    expect([d.u, d.min]).toEqual([2, 0]);
  });

  it('drags a section among sections, below the rows that have none', () => {
    const d = dragUnits(list, 4);
    expect(d.units).toEqual([{ start: 0, end: 1 }, { start: 1, end: 4 }, { start: 4, end: 6 }, { start: 6, end: 7 }]);
    expect([d.u, d.min]).toEqual([2, 1]);
  });

  it('lets a section go first when every row has one', () => {
    const d = dragUnits(rows('# A', 'x', '# B', 'y'), 2);
    expect([d.u, d.min]).toEqual([1, 0]);
  });

  it('moves a row down and up', () => {
    const d = dragUnits(list, 2);
    expect(names(moveUnit(list, d.units, 2, 5))).toEqual(['salt', '# Dough', 'water', '# Filling', 'apples', 'flour', '# Glaze']);
    expect(names(moveUnit(list, d.units, 2, 0))).toEqual(['flour', 'salt', '# Dough', 'water', '# Filling', 'apples', '# Glaze']);
    expect(moveUnit(list, d.units, 2, 2)).toBe(list);
  });

  it('moves a whole section', () => {
    const d = dragUnits(list, 1);
    expect(names(moveUnit(list, d.units, d.u, 3))).toEqual(['salt', '# Filling', 'apples', '# Glaze', '# Dough', 'flour', 'water']);
    const e = dragUnits(list, 6);
    expect(names(moveUnit(list, e.units, e.u, 1))).toEqual(['salt', '# Glaze', '# Dough', 'flour', 'water', '# Filling', 'apples']);
  });

  it('nudges one place and stops at the ends', () => {
    expect(names(nudge(list, 5, -1))).toEqual(['salt', '# Dough', 'flour', 'water', 'apples', '# Filling', '# Glaze']);
    expect(names(nudge(list, 4, 1))).toEqual(['salt', '# Dough', 'flour', 'water', '# Glaze', '# Filling', 'apples']);
    expect(nudge(list, 0, -1)).toBe(list);
    expect(nudge(list, 1, -1)).toBe(list); // a section never goes above the rows that have none
    expect(nudge(list, 6, 1)).toBe(list);
  });
});

describe('dropping', () => {
  // Three rows 40 tall and a tall one, stacked.
  const boxes = [{ top: 0, height: 40 }, { top: 40, height: 40 }, { top: 80, height: 120 }, { top: 200, height: 40 }];

  it('stays put until it crosses the middle of its neighbour', () => {
    expect(dropTarget(boxes, 0, 0)).toBe(0);
    expect(dropTarget(boxes, 0, 19)).toBe(0);
    expect(dropTarget(boxes, 0, 21)).toBe(1);
  });

  it('passes several rows, and a tall one only past its middle', () => {
    expect(dropTarget(boxes, 0, 99)).toBe(1);
    expect(dropTarget(boxes, 0, 101)).toBe(2);
    expect(dropTarget(boxes, 0, 400)).toBe(3);
  });

  it('goes up the same way and respects the first place allowed', () => {
    expect(dropTarget(boxes, 3, -59)).toBe(3);
    expect(dropTarget(boxes, 3, -61)).toBe(2);
    expect(dropTarget(boxes, 3, -400)).toBe(0);
    expect(dropTarget(boxes, 3, -400, 1)).toBe(1);
  });

  it('settles exactly where the others made room', () => {
    expect(settleOffset(boxes, 0, 2)).toBe(160);
    expect(settleOffset(boxes, 3, 1)).toBe(-160);
    expect(settleOffset(boxes, 1, 1)).toBe(0);
  });
});
