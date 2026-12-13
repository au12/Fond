// Builds the shared core into one script and copies it into both apps:
//   apple/Resources/core.js and android/app/src/main/assets/core.js (neither kept in git).
// Run from anywhere: `npm ci && npm run build` in mobile/core.
import { build } from 'esbuild';
import { copyFileSync, mkdirSync, statSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const out = resolve(here, 'dist/core.js');
await build({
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
});
for (const dest of ['../../apple/Resources/core.js', '../../android/app/src/main/assets/core.js']) {
  const to = resolve(here, dest);
  mkdirSync(dirname(to), { recursive: true });
  copyFileSync(out, to);
}
console.log(`core.js ${(statSync(out).size / 1024).toFixed(0)} KB`);
