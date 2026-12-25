// Puts the server online, or brings it up to date. Run by .github/workflows/server.yml, and safe to run again.
//   CLOUDFLARE_API_TOKEN      the only thing that is needed
//   FIREBASE_SERVICE_ACCOUNT  \ the two files from a Firebase project, for notifications
//   GOOGLE_SERVICES           / that arrive at once (without them phones look every 15 minutes)
// Writes the address into server/address.txt, where the app's build picks it up.
import { randomBytes } from 'node:crypto';
import { execFileSync } from 'node:child_process';
import { mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

const API = process.env.CLOUDFLARE_API_BASE_URL ?? 'https://api.cloudflare.com/client/v4';
const token = process.env.CLOUDFLARE_API_TOKEN?.trim();
const here = new URL('.', import.meta.url).pathname;
const stop = (why) => { console.log(`::error title=The server is not online::${why}`); process.exit(1); };
if (!token) stop('There is no CLOUDFLARE_API_TOKEN in this repository’s secrets yet. See server/README.md.');

async function api(path, method = 'GET', body) {
  const r = await fetch(API + path, { method, headers: { authorization: `Bearer ${token}`, 'content-type': 'application/json' }, body: body && JSON.stringify(body) });
  const j = await r.json().catch(() => ({}));
  if (r.ok && j.success) return j.result;
  const e = new Error(`${method} ${path.replace(/[0-9a-f]{32}/, '…')}: ${r.status} ${(j.errors ?? []).map((x) => `${x.code} ${x.message}`).join(', ')}`);
  throw Object.assign(e, { status: r.status, codes: (j.errors ?? []).map((x) => x.code) });
}
const need = (what) => (e) => stop(`${what} (${e.message})`);

const accounts = await api('/accounts').catch(need('Cloudflare did not accept the token. Make a new one as server/README.md shows'));
const account = process.env.CLOUDFLARE_ACCOUNT_ID?.trim() || accounts[0]?.id;
// Never guess between accounts: the first could be somebody's other project.
if (!process.env.CLOUDFLARE_ACCOUNT_ID?.trim() && accounts.length > 1) stop('The token can see more than one Cloudflare account. Edit it so that Account Resources includes only the one for this app. Nothing was changed.');
if (!account) stop('The token cannot see any Cloudflare account. It needs “Account Settings: Read”.');

// The two Firebase files are easy to swap or to cut short when copying, so they are read before anything changes.
const secrets = {};
const { FIREBASE_SERVICE_ACCOUNT: service, GOOGLE_SERVICES: google } = process.env;
if (service?.trim() || google?.trim()) {
  const read = (name, text, ok) => { let j; try { j = JSON.parse(text); } catch { stop(`${name} is not the whole file. Copy all of it, from { to }.`); } if (!ok(j)) stop(`${name} holds a different file. See server/README.md for which is which.`); return j; };
  const a = read('FIREBASE_SERVICE_ACCOUNT', service, (j) => j.type === 'service_account' && j.private_key && j.client_email);
  const g = read('GOOGLE_SERVICES', google, (j) => j.project_info?.project_id && j.client?.length);
  if (!g.client.some((c) => c.client_info?.android_client_info?.package_name === 'app.avartan')) stop('The Android app in GOOGLE_SERVICES must be named app.avartan.');
  if (g.project_info.project_id !== a.project_id) stop('The two Firebase files are from different projects.');
  secrets.FIREBASE_SERVICE_ACCOUNT = service; secrets.GOOGLE_SERVICES = google;
}

const d1 = need('The token may not make a database. It needs “D1: Edit”');
let db = (await api(`/accounts/${account}/d1/database?name=avartan`).catch(d1)).find((x) => x.name === 'avartan');
if (!db) { db = await api(`/accounts/${account}/d1/database`, 'POST', { name: 'avartan', primary_location_hint: 'apac' }).catch(d1); console.log('Made the database.'); }

// A new account has no web address of its own until it chooses one.
const workers = need('The token may not run a server. It needs “Workers Scripts: Edit”');
let sub = (await api(`/accounts/${account}/workers/subdomain`).catch((e) => (e.status === 404 || e.codes.includes(10007) ? null : workers(e))))?.subdomain;
if (!sub) sub = (await api(`/accounts/${account}/workers/subdomain`, 'PUT', { subdomain: `avartan-${randomBytes(4).toString('hex')}` }).catch(workers)).subdomain;

// The key to the teachers' Razorpay secrets is made once and never leaves Cloudflare. A new one would lock them all out.
const kept = await api(`/accounts/${account}/workers/scripts/avartan/secrets`).catch((e) => (e.status === 404 ? [] : workers(e)));
if (!kept.some((s) => s.name === 'VAULT')) secrets.VAULT = randomBytes(32).toString('base64url');

const dir = mkdtempSync(join(tmpdir(), 'avartan-'));
const config = join(here, 'wrangler.deploy.jsonc');
try {
  writeFileSync(config, readFileSync(join(here, 'wrangler.jsonc'), 'utf8').replace('set-by-deploy', db.uuid));
  writeFileSync(join(dir, 'secrets.json'), JSON.stringify(secrets), { mode: 0o600 });
  const wrangler = (...a) => execFileSync(process.env.WRANGLER ?? join(here, 'node_modules/.bin/wrangler'), [...a, '--config', config], { cwd: here, stdio: 'inherit', env: { ...process.env, CLOUDFLARE_ACCOUNT_ID: account, WRANGLER_SEND_METRICS: 'false', CI: 'true' } });
  wrangler('d1', 'migrations', 'apply', 'avartan', '--remote');
  wrangler('deploy', ...(Object.keys(secrets).length ? ['--secrets-file', join(dir, 'secrets.json')] : []));
} finally {
  rmSync(dir, { recursive: true, force: true }); rmSync(config, { force: true });
}

const url = process.env.SERVER_URL ?? `https://avartan.${sub}.workers.dev`;
// A brand-new address takes a minute or so to be known everywhere.
let up = false;
for (let i = 0; i < 40 && !up; i++) { up = await fetch(url).then(async (r) => r.ok && (await r.text()).includes('Avartan'), () => false); if (!up) await new Promise((r) => setTimeout(r, Number(process.env.PAUSE ?? 5000))); }
if (!up) stop(`It was sent, but ${url} does not answer yet. Run this again in ten minutes.`);
writeFileSync(join(here, 'address.txt'), `${url}\n`);
const push = secrets.GOOGLE_SERVICES || kept.some((s) => s.name === 'GOOGLE_SERVICES');
console.log(`::notice title=The server is online::${url}. Notifications ${push ? 'arrive at once' : 'arrive within about 15 minutes, until the Firebase files are added'}.`);
