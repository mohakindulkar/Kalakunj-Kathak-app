// Runs the built website on this computer and tries the reviews the way people would, and the way people shouldn't:
//   node site/build.mjs && node --test site/test.mjs
import assert from 'node:assert/strict';
import { execFileSync, spawn } from 'node:child_process';
import { createHash } from 'node:crypto';
import { mkdtempSync, readFileSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { after, before, test } from 'node:test';

const here = (p) => new URL(p, import.meta.url).pathname;
const wrangler = here('../server/node_modules/.bin/wrangler'), config = here('wrangler.jsonc');
const port = Number(process.env.PORT ?? 8791), at = `http://127.0.0.1:${port}`, code = 'only for this test'.replaceAll(' ', '');
const dir = mkdtempSync(join(tmpdir(), 'site-'));
let dev;
before(async () => {
  execFileSync(wrangler, ['d1', 'execute', 'kalakunj-reviews', '--local', '--persist-to', dir, '--file', here('reviews.sql'), '--config', config], { stdio: 'ignore' });
  dev = spawn(wrangler, ['dev', '--config', config, '--port', String(port), '--ip', '127.0.0.1', '--persist-to', dir, '--var', `CODE:${createHash('sha256').update(code).digest('hex')}`], { stdio: 'ignore', detached: true, env: { ...process.env, CI: 'true' } });
  for (let i = 0; i < 120; i++) { if (await fetch(`${at}/reviews`).then((r) => r.ok, () => false)) return; await new Promise((r) => setTimeout(r, 250)); }
  throw new Error('The website did not start');
});
after(() => { try { process.kill(-dev.pid); } catch {} rmSync(dir, { recursive: true, force: true }); });

let who = 0;
const send = (path, body, headers = {}) => fetch(at + path, { method: 'POST', redirect: 'manual', headers: { 'cf-connecting-ip': `10.0.0.${++who}`, ...headers }, body: new URLSearchParams(body) });
const read = async (path, headers) => { const r = await fetch(at + path, { redirect: 'manual', headers }); return { status: r.status, html: await r.text(), r }; };
const good = { name: 'Asha', who: 'Parent', text: 'My daughter waits all week for this class.', agree: 'yes' };
let her;

test('a review waits for the teacher, then shows, then can be taken off and deleted', async () => {
  const sent = await send('/reviews', { ...good, text: 'पहिला अभिप्राय\n\n<script>alert(1)</script> & "more"' });
  assert.equal(sent.status, 303); assert.equal(sent.headers.get('location'), '/reviews/thanks');
  assert.ok(!(await read('/reviews')).html.includes('अभिप्राय'), 'nobody sees it before she has read it');

  const link = await read(`/reviews/manage?code=${code}`);
  assert.equal(link.status, 303); const cookie = link.r.headers.get('set-cookie');
  assert.match(cookie, /HttpOnly; Secure; SameSite=Lax/); assert.ok(!link.r.headers.get('location').includes(code));
  her = { cookie: cookie.split(';')[0] };
  const page = (await read('/reviews/manage', her)).html;
  assert.ok(page.includes('पहिला अभिप्राय') && page.includes('&lt;script&gt;') && !page.includes('<script>'), 'shown as words, never as code');
  assert.ok(!page.includes('id="enter"'));
  const id = /name="id" value="([^"]+)"/.exec(page)[1];

  await send('/reviews/manage', { id, to: 'shown' }, her);
  const shown = (await read('/reviews')).html;
  assert.ok(shown.includes('पहिला अभिप्राय') && shown.includes('<b>Asha</b>, parent') && !shown.includes('no reviews here yet') && !shown.includes('<script>'));
  await send('/reviews/manage', { id, to: 'deleted' }, her);
  assert.ok((await read('/reviews')).html.includes('पहिला'), 'one that is showing has to be taken off first');
  await send('/reviews/manage', { id, to: 'hidden' }, her);
  assert.ok(!(await read('/reviews')).html.includes('पहिला'));
  await send('/reviews/manage', { id, to: 'deleted' }, her);
  assert.ok(!(await read('/reviews/manage', her)).html.includes('पहिला'));
});

test('nobody else can open her page or decide for her', async () => {
  await send('/reviews', { ...good, text: 'Waiting for someone to try this.' });
  for (const h of [{}, { cookie: 'her=wrong' }]) { const r = await read('/reviews/manage', h); assert.equal(r.status, 401); assert.ok(!r.html.includes('Waiting for') && !r.html.includes('id="sorting"')); }
  assert.equal((await read('/reviews/manage?code=guess')).status, 403);
  assert.equal((await send('/reviews/manage/enter', { code: 'guess' })).status, 403);
  assert.equal((await send('/reviews/manage/enter', { code })).status, 303);
  const id = /name="id" value="([^"]+)"/.exec((await read('/reviews/manage', her)).html)[1];
  assert.equal((await send('/reviews/manage', { id, to: 'shown' })).status, 401);
  assert.equal((await send('/reviews/manage', { id, to: 'shown' }, { ...her, 'sec-fetch-site': 'cross-site' })).status, 403);
  assert.ok(!(await read('/reviews')).html.includes('Waiting for'));
});

test('a form that is not right comes back with the words still in it', async () => {
  for (const [bad, why] of [[{ name: 'A' }, 'Write your name'], [{ who: 'Owner' }, 'Choose whether'], [{ text: 'Nice' }, 'a little more'], [{ text: 'x'.repeat(1001) }, 'too long'], [{ text: 'Look at https://example.com now' }, 'Leave out links'], [{ agree: '' }, 'Tick the box']]) {
    const r = await send('/reviews', { ...good, ...bad }), html = await r.text();
    assert.equal(r.status, 400, why); assert.ok(html.includes(why), why);
  }
  const html = await (await send('/reviews', { ...good, name: 'A "b" <i>', text: '</textarea><script>x</script>', agree: '' })).text();
  assert.ok(html.includes('&lt;/textarea&gt;') && !html.includes('<script>') && html.includes('value="A &quot;b&quot; <i>"'));
  assert.match(html, /value="Parent"[^>]*checked/);
});

test('machines and floods do not get through', async () => {
  assert.equal((await send('/reviews', { ...good, text: 'I filled in the hidden box.', website: 'spam' })).status, 303);
  assert.ok(!(await read('/reviews/manage', her)).html.includes('hidden box'));
  const many = []; for (let i = 0; i < 6; i++) many.push((await send('/reviews', { ...good, text: `Flood number ${i}` }, { 'cf-connecting-ip': '10.9.9.9' })).status);
  assert.ok(many.includes(429), many.join());
});

test('every other page is still the file that was built, and no fee is on any of them', async () => {
  for (const p of ['index', 'app', 'about', 'fees', 'contact', 'terms', 'privacy', 'refunds', 'delivery']) {
    const html = readFileSync(here(`out/${p}.html`), 'utf8');
    assert.ok(!html.includes('₹'), p);
    assert.equal((await read(p === 'index' ? '/' : `/${p}`)).html, html);
  }
  assert.equal((await read('/reviews/nothing')).status, 404);
  const csp = (await read('/reviews')).r.headers.get('content-security-policy');
  assert.match(csp, /form-action 'self'/); assert.ok(!csp.includes('script'));
});
