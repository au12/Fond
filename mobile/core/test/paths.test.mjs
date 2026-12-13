// The apps' workflows only run when the files they're built from change. This checks that every file
// the shared core is bundled from (dist/inputs.json, written by build.mjs) is in both workflows' path
// filters, so adding an import in web/src/lib can't silently stop the apps from being rebuilt.
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';

const root = new URL('../../../', import.meta.url);
const inputs = JSON.parse(readFileSync(new URL('mobile/core/dist/inputs.json', root), 'utf8'));

/** Every `paths:` list in a workflow, as glob patterns. */
function filters(workflow) {
  const text = readFileSync(new URL(`.github/workflows/${workflow}`, root), 'utf8');
  return [...text.matchAll(/^\s*paths:\s*\[([^\]]*)\]/gm)].map((m) => [...m[1].matchAll(/'([^']+)'/g)].map((p) => p[1]));
}

const covers = (pattern, file) => (pattern.endsWith('/**') ? file.startsWith(pattern.slice(0, -2)) : pattern === file);

for (const workflow of ['android.yml', 'ios.yml']) {
  test(`${workflow} rebuilds when any file the core is built from changes`, () => {
    const lists = filters(workflow);
    assert.ok(lists.length >= 2, 'expected path filters for push and pull_request');
    for (const list of lists) {
      const missing = inputs.filter((f) => !list.some((p) => covers(p, f)));
      assert.deepEqual(missing, [], `add these to ${workflow}'s path filters`);
    }
  });
}
