// Puts the website online: node site/deploy.mjs, after build.mjs. Needs CLOUDFLARE_API_TOKEN. Safe to run again.
// Makes the reviews' database the first time and never empties it.
import { execFileSync } from 'node:child_process';
import { readFileSync, rmSync, writeFileSync } from 'node:fs';

const here = (p) => new URL(p, import.meta.url).pathname;
const token = process.env.CLOUDFLARE_API_TOKEN?.trim();
const stop = (why) => { console.log(`::error title=The website was not changed::${why}`); process.exit(1); };
if (!token) stop('There is no CLOUDFLARE_API_TOKEN.');
const api = async (path, body) => {
  const r = await fetch(`https://api.cloudflare.com/client/v4${path}`, { method: body ? 'POST' : 'GET', headers: { authorization: `Bearer ${token}`, 'content-type': 'application/json' }, body: body && JSON.stringify(body) });
  const j = await r.json().catch(() => ({}));
  if (!r.ok || !j.success) stop(`Cloudflare said ${r.status} ${(j.errors ?? []).map((x) => x.message).join(', ')}`);
  return j.result;
};

let account = process.env.CLOUDFLARE_ACCOUNT_ID?.trim();
if (!account) {
  const all = await api('/accounts');
  // Never guess between accounts: the first could be somebody's other project.
  if (all.length !== 1) stop(`The token sees ${all.length} Cloudflare accounts, and should see one.`);
  account = all[0].id;
}
const name = 'kalakunj-reviews', dbs = `/accounts/${account}/d1/database`;
const db = (await api(`${dbs}?name=${name}`)).find((x) => x.name === name) ?? await api(dbs, { name, primary_location_hint: 'apac' });
await api(`${dbs}/${db.uuid}/query`, { sql: readFileSync(here('reviews.sql'), 'utf8') });

const config = here('wrangler.deploy.jsonc');
try {
  writeFileSync(config, readFileSync(here('wrangler.jsonc'), 'utf8').replace('set-by-deploy', db.uuid));
  const said = execFileSync(here('../server/node_modules/.bin/wrangler'), ['deploy', '--config', config], { stdio: ['ignore', 'pipe', 'inherit'], encoding: 'utf8', env: { ...process.env, CLOUDFLARE_ACCOUNT_ID: account, WRANGLER_SEND_METRICS: 'false', CI: 'true' } });
  console.log(said);
  if (process.env.GITHUB_ENV) writeFileSync(process.env.GITHUB_ENV, `SITE=${/https:\/\/[a-z0-9.-]+\.workers\.dev/.exec(said)?.[0] ?? ''}\n`, { flag: 'a' });
} finally { rmSync(config, { force: true }); }
