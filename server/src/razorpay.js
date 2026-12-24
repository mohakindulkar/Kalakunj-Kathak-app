// The only file that knows Razorpay. Each class has its own account, so the money goes from
// Razorpay to that teacher's bank and never passes through whoever runs this server.
import { unlock } from './keys.js';

export class GatewayError extends Error { constructor(kind, detail) { super(detail); this.kind = kind; } }

async function call(env, auth, method, path, body) {
  let r;
  try {
    r = await fetch(`${env.RAZORPAY_URL ?? 'https://api.razorpay.com'}/v1${path}`, {
      method,
      headers: { authorization: `Basic ${btoa(`${auth.key}:${auth.secret}`)}`, ...(body && { 'content-type': 'application/json' }) },
      body: body && JSON.stringify(body),
      signal: AbortSignal.timeout(12_000),
    });
  } catch (e) {
    throw new GatewayError('gateway-away', String(e));
  }
  const j = await r.json().catch(() => ({}));
  if (r.status === 401) throw new GatewayError('gateway-keys', 'Razorpay did not accept these keys');
  if (!r.ok) throw new GatewayError(r.status >= 500 ? 'gateway-away' : 'gateway-refused', j?.error?.description ?? `Razorpay said ${r.status}`);
  return j;
}

export const authOf = async (env, c) => ({ key: c.rzp_key, secret: await unlock(env.VAULT, c.id, c.rzp_secret) });
export const modeOf = (key) => (!key ? 'none' : key.startsWith('rzp_live_') ? 'live' : 'test');

/** Asks for nothing in particular, only to learn whether the keys work. */
export const tryKeys = (env, auth) => call(env, auth, 'GET', '/payments?count=1');

export const createLink = (env, auth, o) => call(env, auth, 'POST', '/payment_links', {
  amount: o.amount * 100, currency: 'INR', accept_partial: false,
  reference_id: o.id, description: o.about, expire_by: Math.floor(o.expires / 1000),
  customer: o.customer, notify: { sms: false, email: false }, reminder_enable: false,
  notes: { order: o.id }, callback_url: o.back, callback_method: 'get',
});
export const cancelLink = (env, auth, link) => call(env, auth, 'POST', `/payment_links/${link}/cancel`);

/** What Razorpay itself says about an order. Nothing a browser or a phone claims is believed. */
export async function askLink(env, auth, order) {
  const l = await call(env, auth, 'GET', `/payment_links/${order.link}`);
  if (l.reference_id !== order.id) throw new GatewayError('gateway-refused', 'That link belongs to another order');
  if (l.status === 'paid' && Number(l.amount_paid) >= order.amount * 100) {
    const p = [l.payments ?? []].flat().find((x) => x.status === 'captured') ?? [l.payments ?? []].flat()[0];
    return { status: 'paid', payment: p?.payment_id ?? order.link };
  }
  return { status: l.status === 'expired' || l.status === 'cancelled' ? 'closed' : 'open' };
}
