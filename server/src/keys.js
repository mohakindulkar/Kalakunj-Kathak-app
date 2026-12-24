// Small wrappers over WebCrypto, shared by the server and by the tests that play a phone.
const text = new TextEncoder();

export const hex = (buf) => [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, '0')).join('');
export const b64 = (buf) => { let s = ''; for (const b of new Uint8Array(buf)) s += String.fromCharCode(b); return btoa(s).replaceAll('+', '-').replaceAll('/', '_').replace(/=+$/, ''); };
export const unb64 = (s) => Uint8Array.from(atob(s.replaceAll('-', '+').replaceAll('_', '/')), (c) => c.charCodeAt(0));
export const sha = async (s) => hex(await crypto.subtle.digest('SHA-256', text.encode(s)));

const vault = (secret) => crypto.subtle.importKey('raw', unb64(secret), 'AES-GCM', false, ['encrypt', 'decrypt']);

/** Locks [plain] so that it opens only with the same [secret] and for the same [owner]. */
export async function lock(secret, owner, plain) {
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const out = await crypto.subtle.encrypt({ name: 'AES-GCM', iv, additionalData: text.encode(owner) }, await vault(secret), text.encode(plain));
  return `${b64(iv)}.${b64(out)}`;
}
export async function unlock(secret, owner, locked) {
  const [iv, body] = locked.split('.').map(unb64);
  return new TextDecoder().decode(await crypto.subtle.decrypt({ name: 'AES-GCM', iv, additionalData: text.encode(owner) }, await vault(secret), body));
}

/** The push topic of a class or a student. Nobody can guess it, and it says nothing. */
export const topic = async (kind, id) => `${kind}_${(await sha(`push:${id}`)).slice(0, 40)}`;
