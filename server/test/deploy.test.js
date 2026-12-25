// The deploy script against a pretend Cloudflare: a brand-new account, a second run, and every way of giving it the wrong thing.
import { test, after, before } from 'node:test';
import assert from 'node:assert/strict';
import { execFile } from 'node:child_process';
import { chmodSync, cpSync, existsSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { createServer } from 'node:http';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

const ACCOUNT = 'a'.repeat(32), DB = '11111111-2222-3333-4444-555555555555';
let cloud, dir;
before(async () => {
  dir = mkdtempSync(join(tmpdir(), 'deploy-test-'));
  for (const f of ['deploy.js', 'wrangler.jsonc', 'package.json']) cpSync(new URL(`../${f}`, import.meta.url), join(dir, f));
  // In place of wrangler: keeps what it was given, the way Cloudflare would.
  writeFileSync(join(dir, 'wrangler.cjs'), `#!/usr/bin/env node
const fs = require('fs'), a = process.argv.slice(2);
const f = a.indexOf('--secrets-file');
fs.appendFileSync(process.env.LOG, JSON.stringify({ a: a.slice(0, 4).join(' '), db: /"database_id": "([^"]+)"/.exec(fs.readFileSync(a[a.indexOf('--config') + 1], 'utf8'))[1], account: process.env.CLOUDFLARE_ACCOUNT_ID, secrets: f < 0 ? {} : JSON.parse(fs.readFileSync(a[f + 1], 'utf8')) }) + '\\n');
`);
  chmodSync(join(dir, 'wrangler.cjs'), 0o755);
  cloud = createServer(async (req, res) => {
    let body = ''; for await (const c of req) body += c;
    const say = (result, status = 200, code) => res.writeHead(status).end(JSON.stringify({ success: status < 400, result, errors: code ? [{ code, message: 'no' }] : [] }));
    const path = `${req.method} ${req.url.replace(ACCOUNT, 'ID')}`, s = cloud.state;
    if (req.url === '/up') return res.end('Avartan server\n');
    if (req.headers.authorization !== 'Bearer right') return say(null, 403, 9109);
    if (path === 'GET /accounts') return say([...(s.other ? [{ id: 'b'.repeat(32) }] : []), { id: ACCOUNT }]);
    if (path === 'GET /accounts/ID/d1/database?name=avartan') return say(s.db ? [{ name: 'avartan', uuid: DB }] : []);
    if (path === 'POST /accounts/ID/d1/database') { s.db = true; return say({ name: 'avartan', uuid: DB }); }
    if (path === 'GET /accounts/ID/workers/subdomain') return s.sub ? say({ subdomain: s.sub }) : say(null, 404, 10007);
    if (path === 'PUT /accounts/ID/workers/subdomain') { s.sub = JSON.parse(body).subdomain; return say({ subdomain: s.sub }); }
    if (path === 'GET /accounts/ID/workers/scripts/avartan/secrets') return s.secrets ? say(s.secrets.map((name) => ({ name, type: 'secret_text' }))) : say(null, 404, 10007);
    say(null, 400, 1);
  });
  cloud.state = {};
  await new Promise((r) => cloud.listen(0, '127.0.0.1', r));
});
after(() => { cloud.close(); rmSync(dir, { recursive: true }); });

const run = (env) => new Promise((done) => {
  const url = `http://127.0.0.1:${cloud.address().port}`, LOG = join(dir, 'log');
  rmSync(LOG, { force: true }); rmSync(join(dir, 'address.txt'), { force: true });
  execFile('node', [join(dir, 'deploy.js')], { env: { PATH: process.env.PATH, CLOUDFLARE_API_BASE_URL: url, CLOUDFLARE_API_TOKEN: 'right', WRANGLER: join(dir, 'wrangler.cjs'), SERVER_URL: `${url}/up`, PAUSE: '1', LOG, ...env } }, (e, out, err) => {
    const did = existsSync(LOG) ? readFileSync(LOG, 'utf8').trim().split('\n').map((l) => JSON.parse(l)) : [];
    done({ ok: !e, out: out + err, did, address: existsSync(join(dir, 'address.txt')) && readFileSync(join(dir, 'address.txt'), 'utf8').trim() });
  });
});
const service = JSON.stringify({ type: 'service_account', project_id: 'demo', private_key: 'k', client_email: 'e' });
const google = JSON.stringify({ project_info: { project_id: 'demo' }, client: [{ client_info: { android_client_info: { package_name: 'app.avartan' } } }] });

test('a new account gets a database, an address and a vault key, and keeps them the next time', async () => {
  const one = await run({});
  assert.ok(one.ok, one.out);
  assert.match(cloud.state.sub, /^avartan-[0-9a-f]{8}$/);
  assert.equal(one.did[0].a, 'd1 migrations apply avartan'); assert.ok(one.did.every((d) => d.db === DB && d.account === ACCOUNT));
  assert.match(one.did[1].a, /^deploy --secrets-file /);
  assert.equal(Buffer.from(one.did[1].secrets.VAULT, 'base64url').length, 32);
  assert.ok(one.address.endsWith('/up')); assert.match(one.out, /15 minutes/);
  assert.ok(!one.out.includes(one.did[1].secrets.VAULT), 'the key is not printed');

  cloud.state.secrets = ['VAULT'];
  const sub = cloud.state.sub, two = await run({ FIREBASE_SERVICE_ACCOUNT: service, GOOGLE_SERVICES: google });
  assert.ok(two.ok, two.out);
  assert.deepEqual(Object.keys(two.did[1].secrets).sort(), ['FIREBASE_SERVICE_ACCOUNT', 'GOOGLE_SERVICES'], 'the vault key is never replaced');
  assert.equal(cloud.state.sub, sub); assert.match(two.out, /arrive at once/);
  assert.ok(!existsSync(join(dir, 'wrangler.deploy.jsonc')));
});

test('a wrong token or a swapped file is said plainly, before anything is changed', async () => {
  for (const [env, said] of [
    [{ CLOUDFLARE_API_TOKEN: '' }, /no CLOUDFLARE_API_TOKEN/],
    [{ CLOUDFLARE_API_TOKEN: 'wrong' }, /did not accept the token/],
    [{ FIREBASE_SERVICE_ACCOUNT: google, GOOGLE_SERVICES: service }, /FIREBASE_SERVICE_ACCOUNT holds a different file/],
    [{ FIREBASE_SERVICE_ACCOUNT: service }, /GOOGLE_SERVICES is not the whole file/],
    [{ FIREBASE_SERVICE_ACCOUNT: service, GOOGLE_SERVICES: google.replace('app.avartan', 'com.other') }, /must be named app\.avartan/],
    [{ FIREBASE_SERVICE_ACCOUNT: service, GOOGLE_SERVICES: google.replace('demo', 'else') }, /different projects/],
  ]) {
    const r = await run(env);
    assert.ok(!r.ok); assert.match(r.out, said); assert.deepEqual(r.did, []); assert.equal(r.address, false);
  }
});

test('a token that can see another account is refused, unless told which one to use', async () => {
  cloud.state = { other: true };
  const r = await run({});
  assert.ok(!r.ok); assert.match(r.out, /more than one Cloudflare account/); assert.deepEqual(r.did, []); assert.deepEqual(cloud.state, { other: true });
  const told = await run({ CLOUDFLARE_ACCOUNT_ID: ACCOUNT });
  assert.ok(told.ok, told.out); assert.ok(told.did.every((d) => d.account === ACCOUNT));
});
