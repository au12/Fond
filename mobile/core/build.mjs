// Builds the shared core into one script and copies it into both apps:
//   apple/Resources/core.js and android/app/src/main/assets/core.js (neither kept in git).
// Run from anywhere: `npm ci && npm run build` in mobile/core.
import { build } from 'esbuild';
import { copyFileSync, mkdirSync, statSync, writeFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const out = resolve(here, 'dist/core.js');
const result = await build({
  entryPoints: [resolve(here, 'index.ts')],
  outfile: out,
  bundle: true,
  format: 'iife',
  globalName: 'FondCore',
  // JavaScriptCore on iOS 17 and QuickJS both run ES2020 without help.
  target: 'es2020',
  minify: true,
  legalComments: 'none',
  footer: { js: 'globalThis.FondCore=FondCore;' },
  metafile: true,
});
// The files the core is built from, relative to the repository, for the check that the apps'
// workflows rebuild when any of them changes (test/paths.test.mjs).
const inputs = Object.keys(result.metafile.inputs).map((f) => resolve(here, f).slice(resolve(here, '../..').length + 1)).sort();
writeFileSync(resolve(here, 'dist/inputs.json'), JSON.stringify(inputs, null, 2));
for (const dest of ['../../apple/Resources/core.js', '../../android/app/src/main/assets/core.js']) {
  const to = resolve(here, dest);
  mkdirSync(dirname(to), { recursive: true });
  copyFileSync(out, to);
}
console.log(`core.js ${(statSync(out).size / 1024).toFixed(0)} KB`);
