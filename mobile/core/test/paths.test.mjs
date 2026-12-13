// The app jobs in docker.yml only run when the files they're built from change. This checks that every
// file the shared core is bundled from (dist/inputs.json, written by build.mjs) is in the workflow's
// "common" filter, so adding an import in web/src/lib can't silently stop the apps from being rebuilt.
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';

const root = new URL('../../../', import.meta.url);
const inputs = JSON.parse(readFileSync(new URL('mobile/core/dist/inputs.json', root), 'utf8'));

/** The patterns listed under "common:" in the workflow's paths filter. */
function common() {
  const lines = readFileSync(new URL('.github/workflows/docker.yml', root), 'utf8').split('\n');
  const start = lines.findIndex((l) => /^\s*common:\s*$/.test(l));
  assert.ok(start >= 0, 'docker.yml has no "common:" paths filter');
  const patterns = [];
  for (const line of lines.slice(start + 1)) {
    const m = line.match(/^\s*-\s*'([^']+)'\s*$/);
    if (!m) break;
    patterns.push(m[1]);
  }
  return patterns;
}

const covers = (pattern, file) => (pattern.endsWith('/**') ? file.startsWith(pattern.slice(0, -2)) : pattern === file);

test('docker.yml rebuilds the apps when any file the core is built from changes', () => {
  const list = common();
  assert.ok(list.length > 0, 'the "common" filter is empty');
  const missing = inputs.filter((f) => !list.some((p) => covers(p, f)));
  assert.deepEqual(missing, [], 'add these to the "common" filter in docker.yml');
});
