// After the website is sent: is every file at its address exactly as built?  node site/check.mjs https://…
import { readdirSync, readFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const out = join(dirname(fileURLToPath(import.meta.url)), 'out');
const at = process.argv[2]?.replace(/\/$/, '');
if (!/^https?:\/\//.test(at ?? '')) { console.error('Which address?'); process.exit(1); }

const files = readdirSync(out, { recursive: true, withFileTypes: true }).filter((f) => f.isFile())
  .map((f) => join(f.parentPath, f.name).slice(out.length + 1).replaceAll('\\', '/'))
  .filter((f) => f !== 'preview.html' && f !== '404.html' && !f.startsWith('_') && f !== 'reviews.html');
const wanted = [
  ...files.map((f) => ({ path: '/' + f.replace(/(^index)?\.html$/, ''), file: f, status: 200 })),
  { path: '/not-a-page', file: '404.html', status: 404 },
  // These come out of the database, so they only have to answer and hold the right thing.
  { path: '/reviews', holds: 'Write a review', status: 200 },
  { path: '/reviews/thanks', holds: 'Your review has been sent', status: 200 },
  { path: '/reviews/manage', holds: 'Private code', status: 401 },
];

const wrong = async ({ path, file, holds, status }) => {
  try {
    const r = await fetch(at + path, { signal: AbortSignal.timeout(20000) });
    const got = Buffer.from(await r.arrayBuffer());
    if (r.status !== status) return `${path} answers ${r.status}`;
    if (holds) return !got.includes(holds) || !r.headers.get('content-security-policy') ? `${path} is not what was built` : null;
    if (!got.equals(readFileSync(join(out, file)))) return `${path} is not what was built`;
    if (file.endsWith('.html') && !r.headers.get('content-security-policy')) return `${path} has no security headers`;
  } catch (e) { return `${path} does not answer (${e.cause?.code ?? e.name})`; }
};

// A new address takes a few minutes to be known everywhere.
const tries = Number(process.env.TRIES ?? 40);
let bad = [];
for (let i = 0; i < tries; i++) {
  bad = (await Promise.all(wanted.map(wrong))).filter(Boolean);
  if (!bad.length) break;
  if (i < tries - 1) await new Promise((r) => setTimeout(r, 10000));
}
if (bad.length) { console.error(`${at}\n- ${bad.join('\n- ')}`); process.exit(1); }
console.log(`::notice title=The website is online::${at}, all ${wanted.length} files checked`);
