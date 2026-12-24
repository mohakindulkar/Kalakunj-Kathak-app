// The real server on this computer, with a pretend Razorpay and a pretend Firebase beside it.
import { createServer } from 'node:http';
import { generateKeyPairSync, randomBytes } from 'node:crypto';
import { readFileSync, readdirSync } from 'node:fs';
import { Miniflare, convertV4MiniflareOptions } from 'miniflare';

const here = (p) => new URL(`../${p}`, import.meta.url);

/** Behaves like the parts of Razorpay's API the server uses. `pay(id)` is the family finishing the payment. */
export async function razorpay() {
  const links = new Map(), calls = [];
  const good = { rzp_test_goodkey123: 'goodsecret123', rzp_live_goodkey123: 'livesecret123' };
  let away = false, n = 0;
  const server = createServer(async (req, res) => {
    let body = ''; for await (const c of req) body += c;
    const say = (status, o) => { res.writeHead(status, { 'content-type': 'application/json' }).end(JSON.stringify(o)); };
    const url = new URL(req.url, 'http://x');
    // The payment page itself, for a person or an emulator to press Pay on.
    if (url.pathname.startsWith('/i/')) {
      const l = links.get(url.pathname.slice(3));
      if (url.searchParams.has('pay')) { self.pay(l.id); res.writeHead(302, { location: `${l.callback_url}?razorpay_payment_link_id=${l.id}` }).end(); return; }
      res.writeHead(200, { 'content-type': 'text/html; charset=utf-8' }).end(`<meta name="viewport" content="width=device-width"><h1>Pretend payment page</h1><p>₹${l.amount / 100}</p><a href="?pay" style="font-size:2rem">Pay now</a>`); return;
    }
    calls.push(`${req.method} ${url.pathname}`);
    if (away) return say(502, {});
    const [key, secret] = Buffer.from((req.headers.authorization ?? '').replace('Basic ', ''), 'base64').toString().split(':');
    if (!good[key] || good[key] !== secret) return say(401, { error: { description: 'Authentication failed' } });
    if (url.pathname === '/v1/payments') return say(200, { items: [] });
    const [, id, cancel] = /^\/v1\/payment_links\/([^/]+)(\/cancel)?$/.exec(url.pathname) ?? [];
    if (req.method === 'POST' && url.pathname === '/v1/payment_links') {
      const b = JSON.parse(body);
      if (b.amount < 100 || b.expire_by < Date.now() / 1000 + 15 * 60) return say(400, { error: { description: 'expire_by should be at least 15 minutes after the current time' } });
      const l = { ...b, id: `plink_${++n}`, status: 'created', amount_paid: 0, payments: null, owner: key, short_url: `${self.url}/i/plink_${n}` };
      links.set(l.id, l); return say(200, l);
    }
    const l = links.get(id);
    if (!l || l.owner !== key) return say(400, { error: { description: 'The id provided does not exist' } });
    if (cancel) { if (l.status !== 'created') return say(400, { error: { description: 'Payment link cannot be cancelled' } }); l.status = 'cancelled'; }
    say(200, l);
  });
  await new Promise((r) => server.listen(Number(process.env.RAZORPAY_PORT ?? 0), '0.0.0.0', r));
  const self = {
    links, calls, url: process.env.RAZORPAY_SEEN_AS ?? `http://127.0.0.1:${server.address().port}`, local: `http://127.0.0.1:${server.address().port}`,
    pay(id, amount) { const l = links.get(id); l.status = 'paid'; l.amount_paid = amount ?? l.amount; l.payments = [{ payment_id: `pay_${id.slice(6)}abc`, status: 'captured', method: 'upi', amount: l.amount_paid }]; },
    expire(id) { links.get(id).status = 'expired'; },
    set away(v) { away = v; }, close: () => server.close(),
  };
  return self;
}

/** Firebase's sign-in and send, remembering what was sent. */
export async function firebase() {
  const sent = [];
  const server = createServer(async (req, res) => {
    let body = ''; for await (const c of req) body += c;
    if (req.url === '/token') return res.writeHead(200).end(JSON.stringify({ access_token: 'let-me-in', expires_in: 3600 }));
    if (req.headers.authorization !== 'Bearer let-me-in') return res.writeHead(401).end();
    sent.push(JSON.parse(body).message); res.writeHead(200).end('{}');
  });
  await new Promise((r) => server.listen(0, '127.0.0.1', r));
  const url = `http://127.0.0.1:${server.address().port}`;
  const { privateKey } = generateKeyPairSync('rsa', { modulusLength: 2048, privateKeyEncoding: { type: 'pkcs8', format: 'pem' }, publicKeyEncoding: { type: 'spki', format: 'pem' } });
  return {
    sent, url, close: () => server.close(),
    account: JSON.stringify({ project_id: 'demo', client_email: 'push@demo', private_key: privateKey, token_uri: `${url}/token` }),
    google: JSON.stringify({ project_info: { project_id: 'demo', project_number: '123' }, client: [{ client_info: { mobilesdk_app_id: '1:123:android:abc', android_client_info: { package_name: 'app.avartan' } }, api_key: [{ current_key: `AIza${'x'.repeat(35)}` }] }] }),
  };
}

export async function start({ rzp, fcm, port = 0 } = {}) {
  const mf = new Miniflare(convertV4MiniflareOptions({
    host: port ? '0.0.0.0' : '127.0.0.1', port, modulesRoot: here('src').pathname,
    modules: ['index', 'keys', 'push', 'razorpay'].map((n) => ({ type: 'ESModule', path: here(`src/${n}.js`).pathname })), compatibilityDate: '2026-12-01',
    d1Databases: ['DB'],
    bindings: { VAULT: randomBytes(32).toString('base64url'), ...(rzp && { RAZORPAY_URL: rzp.local }), ...(fcm && { FCM_URL: fcm.url, FIREBASE_SERVICE_ACCOUNT: fcm.account, GOOGLE_SERVICES: fcm.google }) },
  }));
  const db = await mf.getD1Database('DB');
  for (const f of readdirSync(here('migrations')).sort()) {
    const sql = readFileSync(new URL(`../migrations/${f}`, import.meta.url), 'utf8').replace(/--.*$/gm, '');
    for (const one of sql.split(';')) if (one.trim()) await db.prepare(one).run();
  }
  const url = (await mf.ready).origin;
  return { mf, db, url, tick: async (at = Date.now()) => (await mf.getWorker()).scheduled({ scheduledTime: new Date(at), cron: '*/5 * * * *' }), stop: () => mf.dispose() };
}
