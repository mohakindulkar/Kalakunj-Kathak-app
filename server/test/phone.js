// Plays a phone, using the same locks as app/src/main/java/app/avartan/net/Seal.kt.
import { createCipheriv, createDecipheriv, createHash, createHmac, randomBytes } from 'node:crypto';
import { deflateRawSync, inflateRawSync } from 'node:zlib';

const hmac = (secret, what) => createHmac('sha256', secret).update(what).digest();
export const sha = (s) => createHash('sha256').update(s).digest('hex');
export const tokenOf = (s) => hmac(s.secret, `avartan auth ${s.id}`).toString('base64url');
export const keyOf = (s) => sha(tokenOf(s));

export function seal(s, kind, plain, iv = randomBytes(12)) {
  const c = createCipheriv('aes-256-gcm', hmac(s.secret, `avartan seal ${s.id}`), iv).setAAD(Buffer.from(kind));
  return Buffer.concat([iv, c.update(deflateRawSync(Buffer.from(plain))), c.final(), c.getAuthTag()]).toString('base64url');
}
export function open(s, kind, sealed) {
  const b = Buffer.from(sealed, 'base64url');
  const d = createDecipheriv('aes-256-gcm', hmac(s.secret, `avartan seal ${s.id}`), b.subarray(0, 12)).setAAD(Buffer.from(kind)).setAuthTag(b.subarray(-16));
  return inflateRawSync(Buffer.concat([d.update(b.subarray(12, -16)), d.final()])).toString();
}

export async function ask(base, path, token, body = {}, headers = {}) {
  const r = await fetch(base + path, { method: 'POST', headers: { ...(token && { authorization: `Bearer ${token}` }), 'content-type': 'application/json', ...headers }, body: typeof body === 'string' ? body : JSON.stringify(body) });
  return { status: r.status, ...(await r.json()) };
}
