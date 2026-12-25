// Tries the server that is really online, as a teacher and a family that don't exist, and takes them
// off again:  node test/live.js https://…
// The one thing it can't try is money, which needs somebody's Razorpay account.
import assert from 'node:assert/strict';
import { randomBytes } from 'node:crypto';
import { ask, keyOf, open, seal, tokenOf } from './phone.js';

const base = process.argv[2]?.trim().replace(/\/$/, '');
assert.match(base ?? '', /^https:\/\//, 'Which address?');
const t = randomBytes(32).toString('base64url'), a = { id: 'live-check', secret: randomBytes(16).toString('hex') };
const T = (path, body) => ask(base, `/v1/teacher/${path}`, t, body), S = (path, body) => ask(base, `/v1/student/${path}`, tokenOf(a), body);
const step = async (what, run) => { await run(); console.log('ok', what); };

try {
  await step('a class goes online', async () => {
    const r = await T('sync', { put: [{ id: a.id, key: keyOf(a), at: 1, loud: true, pass: seal(a, 'pass', '{"hello":"नमस्ते"}') }] });
    assert.equal(r.status, 200, JSON.stringify(r)); assert.equal(r.gateway, 'none');
  });
  await step('the family can open it', async () => { const r = await S('sync', { have: 0 }); assert.equal(r.status, 200); assert.equal(open(a, 'pass', r.pass), '{"hello":"नमस्ते"}'); });
  await step('the family says they paid, and the teacher hears it once', async () => {
    const claims = [{ id: 'live-claim', body: seal(a, 'claim', '{"amount":1500}') }];
    await S('sync', { claims }); await S('sync', { claims });
    const { events } = await T('sync', { since: 0 });
    assert.equal(events.length, 1); assert.equal(open(a, 'claim', events[0].body), '{"amount":1500}');
  });
  await step('nobody can pay online before Razorpay is connected', async () => assert.equal((await S('pay', { amount: 1500, about: 'Check', name: 'Check' })).error, 'gateway-none'));
  await step('Razorpay is reached, and turns down keys that are not real', async () => {
    const r = await T('gateway', { key: 'rzp_test_notarealkey1', secret: 'notarealsecret1' });
    assert.equal(r.status, 400, JSON.stringify(r)); assert.equal(r.error, 'gateway-keys', JSON.stringify(r));
  });
} finally {
  await step('the class is taken off, and nothing of it is left', async () => {
    assert.equal((await T('leave')).status, 200);
    assert.equal((await S('sync')).error, 'not-connected'); assert.equal((await T('leave')).status, 401);
  });
}
