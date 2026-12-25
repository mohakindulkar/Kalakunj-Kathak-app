// The other phone, for ci/online.py: does one thing the way the app would and prints the answer.
//   partner.js look <student>              what the teacher's phone last sent this student, unlocked
//   partner.js claim <student> <amount> <reference>
//   partner.js pay <student> <amount>      opens a payment page, presses Pay, and is sent back
//   partner.js leave <room>             takes a class off the server
//   partner.js teach <room> <student> <class.json>   sends a student their class, with Razorpay connected
// <student> is id:secret, as in the invite.
import { randomBytes } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { ask, keyOf, open, seal, tokenOf } from './phone.js';

const base = process.env.AVARTAN_SERVER ?? 'http://127.0.0.1:8787';
const [what, ...a] = process.argv.slice(2);
const who = (x) => { const [id, secret] = x.split(':'); return { id, secret }; };
const good = (r) => { if (r.status >= 400) throw new Error(JSON.stringify(r)); return r; };
const today = () => new Date().toISOString().slice(0, 10);

if (what === 'look') {
  const s = who(a[0]), r = await ask(base, '/v1/student/sync', tokenOf(s), { have: 0 });
  console.log(r.pass ? open(s, 'pass', r.pass) : JSON.stringify({ none: r }));
} else if (what === 'claim') {
  const s = who(a[0]), id = randomBytes(6).toString('hex');
  good(await ask(base, '/v1/student/sync', tokenOf(s), { have: 0, claims: [{ id, body: seal(s, 'claim', JSON.stringify({ amount: Number(a[1]), date: today(), reference: a[2] ?? '' })) }] }));
  console.log(id);
} else if (what === 'pay') {
  const s = who(a[0]), p = good(await ask(base, '/v1/student/pay', tokenOf(s), { amount: Number(a[1]), about: 'Class fees', name: 'Test' }));
  const page = await fetch(`${p.url}?pay`);
  console.log(p.order, (await page.text()).match(/<h1>(.*?)<\/h1>/)?.[1]);
} else if (what === 'teach') {
  const s = who(a[1]), at = Date.now();
  good(await ask(base, '/v1/teacher/sync', a[0], { put: [{ id: s.id, key: keyOf(s), at, loud: true, pass: seal(s, 'pass', JSON.stringify({ v: 1, sentAt: at, data: JSON.parse(readFileSync(a[2], 'utf8')) })) }] }));
  console.log(good(await ask(base, '/v1/teacher/gateway', a[0], { key: 'rzp_live_goodkey123', secret: 'livesecret123' })).gateway);
} else if (what === 'events') {
  console.log(JSON.stringify(good(await ask(base, '/v1/teacher/sync', a[0], {})).events));
} else if (what === 'leave') {
  console.log((await ask(base, '/v1/teacher/leave', a[0])).status);
} else throw new Error(`what is "${what}"?`);
