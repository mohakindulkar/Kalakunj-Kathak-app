import assert from 'node:assert/strict';
import { randomBytes } from 'node:crypto';
import { after, before, beforeEach, test } from 'node:test';
import { ask, keyOf, open, seal, sha, tokenOf } from './phone.js';
import { firebase, razorpay, start } from './world.js';

let w, rzp, fcm;
before(async () => { rzp = await razorpay(); fcm = await firebase(); w = await start({ rzp, fcm }); });
after(async () => { await w.stop(); rzp.close(); fcm.close(); });
beforeEach(() => { fcm.sent.length = 0; rzp.away = false; });

const MIN = 60_000;
const teacher = () => randomBytes(32).toString('base64url');
const student = (id) => ({ id, secret: randomBytes(8).toString('hex') });
const row = (s, data, at = 1, loud = true) => ({ id: s.id, key: keyOf(s), at, loud, pass: seal(s, 'pass', JSON.stringify(data)) });
const T = (t, path, body) => ask(w.url, `/v1/teacher/${path}`, t, body);
const S = (s, path, body) => ask(w.url, `/v1/student/${path}`, tokenOf(s), body);
const topicOf = (kind, id) => `${kind}_${sha(`push:${id}`).slice(0, 40)}`;
const settled = async (n) => { for (let i = 0; i < 100 && fcm.sent.length < n; i++) await new Promise((r) => setTimeout(r, 20)); return fcm.sent.map((m) => m.topic); };
/** A class with two students and Razorpay connected. */
async function school(key = 'rzp_test_goodkey123', secret = 'goodsecret123') {
  const t = teacher(), a = student('a'), b = student('b');
  await T(t, 'sync', { put: [row(a, { name: 'Aarohi' }), row(b, { name: 'Bela' })] });
  assert.equal((await T(t, 'gateway', { key, secret })).status, 200);
  await settled(2); fcm.sent.length = 0;
  return { t, a, b };
}

test('a student gets their own slice, only when it is newer, and nobody else can open it', async () => {
  const t = teacher(), a = student('a'), b = student('b');
  const r = await T(t, 'sync', { put: [row(a, { name: 'Aarohi' }, 5), row(b, { name: 'Bela' }, 6)] });
  assert.equal(r.status, 200); assert.deepEqual(r.events, []); assert.equal(r.gateway, 'none');
  const got = await S(a, 'sync', { have: 0 });
  assert.equal(got.at, 5); assert.equal(open(a, 'pass', got.pass), '{"name":"Aarohi"}');
  assert.throws(() => open(b, 'pass', got.pass)); assert.throws(() => open(a, 'claim', got.pass));
  assert.equal((await S(a, 'sync', { have: 5 })).pass, null);
  const { results } = await w.db.prepare('SELECT * FROM students').all();
  assert.ok(!JSON.stringify(results).includes('Aarohi'), 'the server must not be able to read names');
});

test('strangers and nonsense are turned away', async () => {
  assert.equal((await ask(w.url, '/v1/teacher/sync', null)).status, 401);
  assert.equal((await S(student('z'), 'sync')).error, 'not-connected');
  assert.equal((await S(student('z'), 'pay', { amount: 5 })).status, 404);
  const t = teacher(), a = student('a');
  for (const bad of [{ put: 'x' }, { put: [{ ...row(a, {}), key: 'short' }] }, { put: [{ ...row(a, {}), id: "a'; DROP" }] }, { put: [{ ...row(a, {}), pass: 'x'.repeat(100_001) }] }, { since: 'all' }, { put: [null] }, { drop: [{}] }, '[]', 'not json'])
    assert.equal((await T(t, 'sync', bad)).status, 400, JSON.stringify(bad).slice(0, 60));
  assert.equal((await T(t, 'sync', 'x'.repeat(1_500_001))).status, 413);
  assert.equal((await fetch(`${w.url}/v1/teacher/sync`)).status, 404);
  assert.equal((await fetch(`${w.url}/paid/nope`)).status, 404);
});

test('a claim reaches the teacher once, and wakes their phone', async () => {
  const { t, a, b } = await school();
  const claim = { id: 'c1', body: seal(a, 'claim', '{"amount":1500}') };
  assert.equal((await S(a, 'sync', { claims: [claim] })).status, 200);
  assert.deepEqual(await settled(1), [topicOf('t', sha(t))]);
  assert.equal(fcm.sent[0].android.priority, 'HIGH'); assert.deepEqual(fcm.sent[0].data, { do: 'sync' });
  await S(a, 'sync', { claims: [claim] }); // The phone keeps saying it until the teacher answers.
  const r = await T(t, 'sync', { since: 0 });
  assert.equal(r.events.length, 1); assert.equal(r.events[0].student, 'a'); assert.equal(open(a, 'claim', r.events[0].body), '{"amount":1500}');
  assert.deepEqual((await T(t, 'sync', { since: r.events[0].seq })).events, []);
  assert.equal((await S(b, 'sync')).paid.length, 0);
  await new Promise((r) => setTimeout(r, 60)); assert.equal(fcm.sent.length, 1, 'said again is not news');
});

test('many claims in a day are refused', async () => {
  const { a } = await school();
  const lots = (from) => Array.from({ length: 10 }, (_, i) => ({ id: `x${from + i}`, body: 'x' }));
  assert.equal((await S(a, 'sync', { claims: lots(0) })).status, 200);
  assert.equal((await S(a, 'sync', { claims: lots(10) })).status, 200);
  assert.equal((await S(a, 'sync', { claims: lots(20) })).status, 429);
});

test('news for a few wakes each of them; news for everyone goes out once', async () => {
  const t = teacher(), some = [student('a'), student('b')], many = Array.from({ length: 30 }, (_, i) => student(`s${i}`));
  await T(t, 'sync', { put: [row(some[0], {}), row(some[1], {}, 1, false)] });
  await settled(2);
  assert.deepEqual(new Map(fcm.sent.map((m) => [m.topic, m.android.priority])), new Map([[topicOf('s', keyOf(some[0])), 'HIGH'], [topicOf('s', keyOf(some[1])), 'NORMAL']]));
  fcm.sent.length = 0;
  await T(t, 'sync', { put: many.map((s) => row(s, {})) });
  assert.deepEqual(await settled(1), [topicOf('c', sha(t))]);
  const s = await S(many[0], 'sync');
  assert.deepEqual(s.topics, [topicOf('s', keyOf(many[0])), topicOf('c', sha(t))]);
  assert.deepEqual(s.push, { project: 'demo', sender: '123', app: '1:123:android:abc', key: `AIza${'x'.repeat(35)}` });
});

test('an online payment marks itself paid on both phones, exactly once', async () => {
  const { t, a } = await school();
  const p = await S(a, 'pay', { amount: 1500, about: 'KKK-001, December 2026', name: 'Aarohi Kale', phone: '+919000090000' });
  assert.equal(p.status, 'open');
  const link = [...rzp.links.values()].at(-1);
  assert.equal(p.url, link.short_url); assert.equal(link.amount, 150000); assert.equal(link.currency, 'INR'); assert.equal(link.accept_partial, false);
  assert.deepEqual(link.customer, { name: 'Aarohi Kale', contact: '+919000090000' }); assert.deepEqual(link.notify, { sms: false, email: false });
  assert.equal((await S(a, 'check', { order: p.order })).status, 'open');
  // Someone opening the return page without paying gets nothing.
  assert.match(await (await fetch(`${w.url}/paid/${p.order}?razorpay_payment_link_status=paid`)).text(), /Checking your payment/);
  assert.equal((await T(t, 'sync')).events.length, 0);

  rzp.pay(link.id);
  const pages = await Promise.all([fetch(`${w.url}/paid/${p.order}`), fetch(`${w.url}/paid/${p.order}`), S(a, 'check', { order: p.order }), w.tick(Date.now() + 5 * MIN)]);
  assert.match(await pages[0].text(), /₹1,500 paid/); assert.equal(pages[2].status, 'paid');
  assert.deepEqual((await settled(2)).sort(), [topicOf('t', sha(t)), topicOf('s', keyOf(a))].sort());
  const { events } = await T(t, 'sync');
  assert.equal(events.length, 1); assert.equal(events[0].kind, 'paid'); assert.equal(events[0].student, 'a');
  assert.deepEqual(JSON.parse(events[0].body), { amount: 1500, reference: link.id.replace('plink_', 'pay_') + 'abc', test: true });
  const s = await S(a, 'sync');
  assert.equal(s.paid.length, 1); assert.equal(s.paid[0].amount, 1500); assert.equal(s.paid[0].id, p.order);
  await new Promise((r) => setTimeout(r, 60)); assert.equal(fcm.sent.length, 2);
});

test('the timer finds a payment when the browser was closed', async () => {
  const { t, a } = await school('rzp_live_goodkey123', 'livesecret123');
  await S(a, 'pay', { amount: 3000 });
  rzp.pay([...rzp.links.keys()].at(-1));
  await w.tick(Date.now() + MIN); assert.equal((await T(t, 'sync')).events.length, 0, 'not its turn yet');
  await w.tick(Date.now() + 4 * MIN);
  const [e] = (await T(t, 'sync')).events;
  assert.equal(JSON.parse(e.body).test, false);
});

test('going back and paying again never makes two open payments', async () => {
  const { a } = await school();
  const one = await S(a, 'pay', { amount: 1500 }), again = await S(a, 'pay', { amount: 1500 });
  assert.equal(one.url, again.url);
  const first = [...rzp.links.keys()].at(-1);
  const two = await S(a, 'pay', { amount: 3000 });
  assert.notEqual(two.url, one.url); assert.equal(rzp.links.get(first).status, 'cancelled');
  rzp.pay([...rzp.links.keys()].at(-1));
  assert.deepEqual(await S(a, 'pay', { amount: 3000 }), { status: 'paid', order: two.order }, 'it was already paid, so no new page');
});

test('a link that expired or was paid short does not count', async () => {
  const { t, a } = await school();
  const one = await S(a, 'pay', { amount: 1500 });
  rzp.pay([...rzp.links.keys()].at(-1), 100);
  assert.equal((await S(a, 'check', { order: one.order })).status, 'open');
  rzp.expire([...rzp.links.keys()].at(-1));
  assert.equal((await S(a, 'check', { order: one.order })).status, 'closed');
  assert.equal((await T(t, 'sync')).events.length, 0);
});

test('a new Razorpay account while a page is open means a new page, not a dead end', async () => {
  const { t, a } = await school();
  const old = await S(a, 'pay', { amount: 1500 });
  assert.equal((await T(t, 'gateway', { key: 'rzp_live_goodkey123', secret: 'livesecret123' })).gateway, 'live');
  const now = await S(a, 'pay', { amount: 1500 });
  assert.equal(now.status, 'open'); assert.notEqual(now.order, old.order);
  assert.equal(rzp.links.get([...rzp.links.keys()].at(-1)).owner, 'rzp_live_goodkey123');
  rzp.pay([...rzp.links.keys()].at(-1));
  assert.equal((await S(a, 'check', { order: now.order })).status, 'paid');
  assert.equal(JSON.parse((await T(t, 'sync')).events[0].body).test, false);
});

test('one family cannot ask about, or pay into, another', async () => {
  const { a, b } = await school();
  const p = await S(a, 'pay', { amount: 1500 });
  assert.equal((await S(b, 'check', { order: p.order })).status, 404);
  for (const amount of [0, -5, 1.5, 500_001, '1500', null]) assert.equal((await S(a, 'pay', { amount })).status, 400);
});

test('Razorpay keys are tried before they are kept, and kept locked', async () => {
  const t = teacher(), a = student('a');
  await T(t, 'sync', { put: [row(a, {})] });
  assert.equal((await S(a, 'pay', { amount: 5 })).error, 'gateway-none');
  assert.equal((await T(t, 'gateway', { key: 'rzp_test_goodkey123', secret: 'wrongsecret' })).error, 'gateway-keys');
  assert.equal((await T(t, 'gateway', { key: 'hello', secret: 'goodsecret123' })).error, 'gateway-keys');
  rzp.away = true;
  assert.equal((await T(t, 'gateway', { key: 'rzp_live_goodkey123', secret: 'livesecret123' })).error, 'gateway-away');
  rzp.away = false;
  assert.equal((await T(t, 'gateway', { key: 'rzp_live_goodkey123', secret: 'livesecret123' })).gateway, 'live');
  assert.equal((await S(a, 'sync')).gateway, 'live');
  assert.ok(!JSON.stringify((await w.db.prepare('SELECT * FROM classes').all()).results).includes('livesecret123'));
  rzp.away = true;
  assert.equal((await S(a, 'pay', { amount: 5 })).error, 'gateway-away');
  rzp.away = false;
  assert.equal((await T(t, 'gateway', { key: null })).gateway, 'none');
  assert.equal((await S(a, 'pay', { amount: 5 })).error, 'gateway-none');
});

test('a teacher on a new phone takes the class over, and leaving removes everything', async () => {
  const { t, a, b } = await school(), next = teacher();
  await T(next, 'sync', { put: [row(a, { name: 'new' }, 9)] });
  assert.equal(open(a, 'pass', (await S(a, 'sync')).pass), '{"name":"new"}');
  await S(a, 'sync', { claims: [{ id: 'c9', body: 'x' }] });
  assert.equal((await T(next, 'sync')).events.length, 1); assert.equal((await T(t, 'sync')).events.length, 0);
  await T(t, 'sync', { drop: ['b'] });
  assert.equal((await S(b, 'sync')).status, 404);
  assert.equal((await T(next, 'leave')).ok, true);
  assert.equal((await S(a, 'sync')).status, 404); assert.equal((await T(next, 'leave')).status, 401);
});

test('it still works with no Firebase', async () => {
  const bare = await start({ rzp });
  try {
    const t = teacher(), a = student('a');
    const r = await ask(bare.url, '/v1/teacher/sync', t, { put: [row(a, { ok: 1 })] });
    assert.equal(r.status, 200); assert.equal(r.push, null);
  } finally { await bare.stop(); }
});
