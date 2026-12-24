// Avartan's server: a letterbox between a teacher's phone and the phones of the families.
//
// It holds each student's slice of the class, locked by the teacher's phone. It passes claims of
// payment the other way, locked by the family's phone. The one thing it does know is online
// payments, because it has to ask Razorpay whether they really happened.
import { lock, sha, topic } from './keys.js';
import { pushConfig, wake } from './push.js';
import { GatewayError, askLink, authOf, cancelLink, createLink, modeOf, tryKeys } from './razorpay.js';

const MIN = 60_000, DAY = 86_400_000;
const LINK_LIFE = 45 * MIN;
const MAX = { body: 1_500_000, pass: 100_000, put: 40, students: 600, claims: 10, claim: 2_000, claimsADay: 20, ordersADay: 25, classesADay: 20 };

class Refusal extends Error { constructor(status, code, detail) { super(detail ?? code); this.status = status; this.code = code; } }
const need = (ok, code = 'bad-request', status = 400) => { if (!ok) throw new Refusal(status, code); };
const json = (o, status = 200) => new Response(JSON.stringify(o), { status, headers: { 'content-type': 'application/json', 'cache-control': 'no-store' } });
const isId = (s) => typeof s === 'string' && /^[A-Za-z0-9_-]{1,40}$/.test(s);
const isKey = (s) => typeof s === 'string' && /^[0-9a-f]{64}$/.test(s);

async function read(req) {
  const text = await req.text();
  need(text.length <= MAX.body, 'too-big', 413);
  try { const j = JSON.parse(text || '{}'); need(j && typeof j === 'object' && !Array.isArray(j)); return j; } catch (e) { if (e instanceof Refusal) throw e; throw new Refusal(400, 'bad-request'); }
}

function bearer(req) {
  const t = /^Bearer ([A-Za-z0-9_-]{40,100})$/.exec(req.headers.get('authorization') ?? '')?.[1];
  need(t, 'who', 401);
  return sha(t);
}

/** Counts one more [what] today and says no past [most]. */
async function ration(env, what, most, now) {
  const r = await env.DB.prepare('INSERT INTO limits (what, day, n) VALUES (?1, ?2, 1) ON CONFLICT DO UPDATE SET n = n + 1 RETURNING n').bind(what, Math.floor(now / DAY)).first();
  need(r.n <= most, 'slow-down', 429);
}

// ---- Teacher

async function classOf(env, req, now, make = false) {
  const id = await bearer(req);
  const c = await env.DB.prepare('SELECT * FROM classes WHERE id = ?1').bind(id).first();
  if (c) return c;
  need(make, 'who', 401);
  await ration(env, `class:${await sha(req.headers.get('cf-connecting-ip') ?? '')}`, MAX.classesADay, now);
  await env.DB.prepare('INSERT OR IGNORE INTO classes (id, created, seen) VALUES (?1, ?2, ?2)').bind(id, now).run();
  return { id, created: now, seen: now, rzp_key: null, rzp_secret: null };
}

/** Takes what changed on the teacher's phone and gives back what families did since [since]. */
async function teacherSync(env, req, ctx, now) {
  const b = await read(req);
  const put = b.put ?? [], drop = b.drop ?? [], since = b.since ?? 0;
  need(Array.isArray(put) && put.length <= MAX.put && Array.isArray(drop) && drop.length <= MAX.students && Number.isSafeInteger(since));
  need(put.every((p) => isId(p?.id) && isKey(p.key) && Number.isSafeInteger(p.at) && typeof p.pass === 'string' && p.pass.length <= MAX.pass) && drop.every(isId));
  const c = await classOf(env, req, now, true);

  if (put.length) {
    const { n } = await env.DB.prepare('SELECT count(*) AS n FROM students WHERE class = ?1').bind(c.id).first();
    need(n + put.length <= MAX.students + MAX.put, 'too-big', 413);
    // A teacher on a new phone may bring a new token. Knowing a student's key is proof enough: only
    // the teacher and that student could have worked it out.
    await env.DB.prepare(`INSERT INTO students (key, class, id, pass, at)
      SELECT json_extract(value, '$.key'), ?1, json_extract(value, '$.id'), json_extract(value, '$.pass'), json_extract(value, '$.at') FROM json_each(?2) WHERE true
      ON CONFLICT (key) DO UPDATE SET class = excluded.class, id = excluded.id, pass = excluded.pass, at = excluded.at`)
      .bind(c.id, JSON.stringify(put)).run();
    const loud = put.filter((p) => p.loud), soft = put.filter((p) => !p.loud);
    const to = async (list) => (list.length > 8 ? [await topic('c', c.id)] : Promise.all(list.map((p) => topic('s', p.key))));
    ctx.waitUntil(Promise.all([wake(env, await to(loud), true), wake(env, await to(soft), false)]));
  }
  if (drop.length) await env.DB.prepare('DELETE FROM students WHERE class = ?1 AND id IN (SELECT value FROM json_each(?2))').bind(c.id, JSON.stringify(drop)).run();
  if (now - c.seen > DAY / 2) await env.DB.prepare('UPDATE classes SET seen = ?2 WHERE id = ?1').bind(c.id, now).run();

  const { results } = await env.DB.prepare('SELECT seq, student, id, kind, body, at FROM events WHERE class = ?1 AND seq > ?2 ORDER BY seq LIMIT 101').bind(c.id, since).all();
  return json({ now, events: results.slice(0, 100), more: results.length > 100, gateway: modeOf(c.rzp_key), topics: [await topic('t', c.id)], push: pushConfig(env) });
}

/** Connects or forgets the class's own Razorpay account. */
async function teacherGateway(env, req, now) {
  const { key, secret } = await read(req);
  const c = await classOf(env, req, now, true);
  if (!key) {
    await env.DB.prepare('UPDATE classes SET rzp_key = NULL, rzp_secret = NULL WHERE id = ?1').bind(c.id).run();
    return json({ gateway: 'none' });
  }
  need(/^rzp_(test|live)_[A-Za-z0-9]{8,40}$/.test(key) && /^[A-Za-z0-9]{8,80}$/.test(secret ?? ''), 'gateway-keys');
  await ration(env, `keys:${c.id}`, 30, now);
  await tryKeys(env, { key, secret });
  await env.DB.prepare('UPDATE classes SET rzp_key = ?2, rzp_secret = ?3 WHERE id = ?1').bind(c.id, key, await lock(env.VAULT, c.id, secret)).run();
  return json({ gateway: modeOf(key) });
}

/** Turning it off takes everything of theirs with it. */
async function teacherLeave(env, req, now) {
  const c = await classOf(env, req, now);
  await env.DB.batch(['students', 'events', 'orders'].map((t) => env.DB.prepare(`DELETE FROM ${t} WHERE class = ?1`).bind(c.id)).concat(env.DB.prepare('DELETE FROM classes WHERE id = ?1').bind(c.id)));
  return json({ ok: true });
}

// ---- Student

async function studentOf(env, req, withPass = false) {
  const key = await bearer(req);
  const s = await env.DB.prepare(`SELECT s.key, s.class, s.id, s.at${withPass ? ', s.pass' : ''}, c.rzp_key, c.rzp_secret FROM students s JOIN classes c ON c.id = s.class WHERE s.key = ?1`).bind(key).first();
  need(s, 'not-connected', 404);
  return s;
}

async function studentSync(env, req, ctx, now) {
  const b = await read(req);
  const claims = b.claims ?? [];
  need(Array.isArray(claims) && claims.length <= MAX.claims && claims.every((x) => isId(x?.id) && typeof x.body === 'string' && x.body.length <= MAX.claim));
  const s = await studentOf(env, req, true);
  if (claims.length) {
    const known = await env.DB.prepare('SELECT id FROM events WHERE class = ?1 AND id IN (SELECT value FROM json_each(?2))').bind(s.class, JSON.stringify(claims.map((x) => x.id))).all();
    const fresh = claims.filter((x) => !known.results.some((k) => k.id === x.id));
    if (fresh.length) {
      for (const _ of fresh) await ration(env, `claim:${s.key}`, MAX.claimsADay, now);
      await env.DB.batch(fresh.map((x) => env.DB.prepare("INSERT OR IGNORE INTO events (class, student, id, kind, body, at) VALUES (?1, ?2, ?3, 'claim', ?4, ?5)").bind(s.class, s.id, x.id, x.body, now)));
      ctx.waitUntil(topic('t', s.class).then((t) => wake(env, [t], true)));
    }
  }
  const paid = await env.DB.prepare("SELECT id, amount, test, payment, paid_at AS at FROM orders WHERE key = ?1 AND status = 'paid' AND paid_at > ?2 ORDER BY paid_at").bind(s.key, now - 90 * DAY).all();
  return json({
    now, at: s.at, pass: s.at > (b.have ?? 0) ? s.pass : null, paid: paid.results, gateway: modeOf(s.rzp_key),
    topics: [await topic('s', s.key), await topic('c', s.class)], push: pushConfig(env),
  });
}

/** Opens a payment page at Razorpay for one amount. */
async function studentPay(env, req, ctx, now) {
  const b = await read(req);
  need(Number.isSafeInteger(b.amount) && b.amount >= 1 && b.amount <= 500_000, 'amount');
  const s = await studentOf(env, req);
  need(s.rzp_key, 'gateway-none', 409);
  const auth = await authOf(env, { id: s.class, rzp_key: s.rzp_key, rzp_secret: s.rzp_secret });

  // Nobody should be able to pay twice because they went back and tapped again.
  const { results } = await env.DB.prepare("SELECT * FROM orders WHERE key = ?1 AND status = 'open' ORDER BY created DESC").bind(s.key).all();
  const close = (o) => env.DB.prepare("UPDATE orders SET status = 'closed' WHERE id = ?1 AND status = 'open'").bind(o.id).run();
  for (const o of results) {
    let said;
    // An order from before the teacher changed accounts can't be asked about any more.
    try { said = await settle(env, ctx, auth, o, now); } catch (e) { if (e.kind !== 'gateway-refused') throw e; await close(o); continue; }
    if (said === 'paid') return json({ order: o.id, status: 'paid' });
    if (said !== 'open') continue;
    if (o.amount === b.amount && now - o.created < LINK_LIFE - 10 * MIN) return json({ order: o.id, url: o.url, status: 'open' });
    try { await cancelLink(env, auth, o.link); } catch (e) {
      if (e.kind !== 'gateway-refused') throw e;
      if (await settle(env, ctx, auth, o, now) === 'paid') return json({ order: o.id, status: 'paid' }); // Paid in this very moment.
    }
    await close(o);
  }

  await ration(env, `order:${s.key}`, MAX.ordersADay, now);
  const id = `o${[...crypto.getRandomValues(new Uint8Array(12))].map((x) => x.toString(16).padStart(2, '0')).join('')}`;
  const customer = {};
  if (typeof b.name === 'string' && b.name.trim()) customer.name = b.name.trim().slice(0, 50);
  if (typeof b.phone === 'string' && /^\+?[0-9]{10,13}$/.test(b.phone)) customer.contact = b.phone;
  const link = await createLink(env, auth, {
    id, amount: b.amount, about: String(b.about ?? 'Class fees').slice(0, 200), customer, expires: now + LINK_LIFE, back: `${new URL(req.url).origin}/paid/${id}`,
  });
  await env.DB.prepare('INSERT INTO orders (id, class, student, key, amount, test, link, url, created, next) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10)')
    .bind(id, s.class, s.id, s.key, b.amount, modeOf(s.rzp_key) === 'test' ? 1 : 0, link.id, link.short_url, now, now + 3 * MIN).run();
  return json({ order: id, url: link.short_url, status: 'open' });
}

async function studentCheck(env, req, ctx, now) {
  const { order } = await read(req);
  const s = await studentOf(env, req);
  const o = await env.DB.prepare('SELECT * FROM orders WHERE id = ?1 AND key = ?2').bind(order ?? '', s.key).first();
  need(o, 'no-order', 404);
  return json({ order: o.id, status: o.status === 'open' && s.rzp_key ? await settle(env, ctx, await authOf(env, { id: s.class, rzp_key: s.rzp_key, rzp_secret: s.rzp_secret }), o, now) : o.status });
}

// ---- Payments that happened

/** Asks Razorpay about an open order and, the first time it turns out paid, tells both phones. */
async function settle(env, ctx, auth, o, now) {
  const said = await askLink(env, auth, o);
  if (said.status === 'open') return 'open';
  if (said.status === 'closed') {
    await env.DB.prepare("UPDATE orders SET status = 'closed' WHERE id = ?1 AND status = 'open'").bind(o.id).run();
    return 'closed';
  }
  // Both or neither, and only once, however many of the page, the phone and the timer ask together.
  const [mark] = await env.DB.batch([
    env.DB.prepare("UPDATE orders SET status = 'paid', payment = ?2, paid_at = ?3 WHERE id = ?1 AND status != 'paid'").bind(o.id, said.payment, now),
    env.DB.prepare("INSERT OR IGNORE INTO events (class, student, id, kind, body, at) VALUES (?1, ?2, ?3, 'paid', ?4, ?5)")
      .bind(o.class, o.student, o.id, JSON.stringify({ amount: o.amount, reference: said.payment, test: !!o.test }), now),
  ]);
  if (mark.meta.changes) ctx.waitUntil(Promise.all([topic('t', o.class), topic('s', o.key)]).then((t) => wake(env, t, true)));
  return 'paid';
}

async function openOrder(env, id) {
  return env.DB.prepare('SELECT o.*, c.rzp_key, c.rzp_secret FROM orders o JOIN classes c ON c.id = o.class WHERE o.id = ?1').bind(id).first();
}

/** Where Razorpay sends the browser afterwards. */
async function paidPage(env, ctx, id, now) {
  const o = isId(id) ? await openOrder(env, id) : null;
  if (!o) return page('This page has expired', 'Open Avartan to see your fees.', 404);
  let status = o.status;
  if (status === 'open' && o.rzp_key) {
    try { status = await settle(env, ctx, await authOf(env, { id: o.class, rzp_key: o.rzp_key, rzp_secret: o.rzp_secret }), o, now); } catch (e) { if (!(e instanceof GatewayError)) throw e; }
  }
  const amount = `₹${o.amount.toLocaleString('en-IN')}`;
  if (status === 'paid') return page(`${amount} paid`, 'Your teacher has been told. Your receipt will be in the app.', 200, 'फी मिळाली. शिक्षकांना कळवलं आहे.');
  return page('Checking your payment', 'If money has left your account, Avartan will show it within a few minutes.', 200, 'पैसे गेले असतील तर काही मिनिटांत ॲपमध्ये दिसतील.');
}

const page = (title, body, status = 200, mr = '') => new Response(`<!doctype html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="robots" content="noindex"><title>${title}</title>
<style>:root{color-scheme:light dark}body{margin:0;min-height:100vh;display:grid;place-items:center;font:18px/1.5 system-ui,sans-serif;background:#fff8f8;color:#22191c}main{max-width:22rem;padding:2rem;text-align:center}h1{font-size:2rem;line-height:1.2;margin:0 0 .75rem}p{margin:.25rem 0}a{display:inline-block;margin-top:2rem;padding:1rem 2rem;border-radius:2rem;background:#a60061;color:#fff;text-decoration:none;font-weight:600}@media(prefers-color-scheme:dark){body{background:#191113;color:#efdfe2}a{background:#ffb0cf;color:#5f0036}}</style>
<main><h1>${title}</h1><p>${body}</p>${mr && `<p lang="mr">${mr}</p>`}<a href="intent://paid#Intent;scheme=avartan;package=app.avartan;end">Back to Avartan</a></main></html>`,
{ status, headers: { 'content-type': 'text/html; charset=utf-8', 'cache-control': 'no-store', 'content-security-policy': "default-src 'none'; style-src 'unsafe-inline'", 'referrer-policy': 'no-referrer' } });

/** Every few minutes: payments nobody came back to report, and yesterday's leftovers. */
async function tidy(env, ctx, now) {
  const { results } = await env.DB.prepare("SELECT o.*, c.rzp_key, c.rzp_secret FROM orders o JOIN classes c ON c.id = o.class WHERE o.status = 'open' AND o.next <= ?1 AND c.rzp_key IS NOT NULL ORDER BY o.next LIMIT 10").bind(now).all();
  await Promise.all(results.map(async (o) => {
    try { await settle(env, ctx, await authOf(env, { id: o.class, rzp_key: o.rzp_key, rzp_secret: o.rzp_secret }), o, now); } catch (e) { console.error('order', o.id, String(e)); }
  }));
  // Ask less and less often, and stop after two days.
  if (results.length) await env.DB.prepare("UPDATE orders SET next = ?1 + max(?2, (?1 - created) / 2) WHERE status = 'open' AND id IN (SELECT value FROM json_each(?3))").bind(now, 3 * MIN, JSON.stringify(results.map((o) => o.id))).run();
  await env.DB.batch([
    env.DB.prepare("UPDATE orders SET status = 'closed' WHERE status = 'open' AND created < ?1").bind(now - 2 * DAY),
    env.DB.prepare('DELETE FROM limits WHERE day < ?1').bind(Math.floor(now / DAY) - 1),
    env.DB.prepare('DELETE FROM events WHERE at < ?1').bind(now - 180 * DAY),
  ]);
}

const routes = {
  'POST /v1/teacher/sync': teacherSync,
  'POST /v1/teacher/gateway': (env, req, ctx, now) => teacherGateway(env, req, now),
  'POST /v1/teacher/leave': (env, req, ctx, now) => teacherLeave(env, req, now),
  'POST /v1/student/sync': studentSync,
  'POST /v1/student/pay': studentPay,
  'POST /v1/student/check': studentCheck,
};

export default {
  async fetch(req, env, ctx) {
    const { pathname } = new URL(req.url);
    const now = Date.now();
    try {
      const run = routes[`${req.method} ${pathname}`];
      if (run) return await run(env, req, ctx, now);
      if (req.method === 'GET' && pathname.startsWith('/paid/')) return await paidPage(env, ctx, pathname.slice(6), now);
      if (req.method === 'GET' && pathname === '/') return new Response('Avartan server\n');
      return json({ error: 'nothing-here' }, 404);
    } catch (e) {
      if (e instanceof Refusal) return json({ error: e.code }, e.status);
      if (e instanceof GatewayError) return json({ error: e.kind, detail: e.message }, e.kind === 'gateway-away' ? 503 : 400);
      console.error(e?.stack ?? String(e));
      return json({ error: 'server' }, 500);
    }
  },
  async scheduled(event, env, ctx) { await tidy(env, ctx, event.scheduledTime); },
};
