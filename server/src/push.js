// Wakes phones through Firebase Cloud Messaging. A push carries no news, only "look now": the news
// is locked, and a phone fetches it itself.
import { b64, unb64 } from './keys.js';

let token = null; // { value, until, for }

async function access(account) {
  if (token && token.for === account.client_email && token.until > Date.now()) return token.value;
  const now = Math.floor(Date.now() / 1000);
  const part = (o) => b64(new TextEncoder().encode(JSON.stringify(o)));
  const aud = account.token_uri ?? 'https://oauth2.googleapis.com/token';
  const body = `${part({ alg: 'RS256', typ: 'JWT' })}.${part({ iss: account.client_email, scope: 'https://www.googleapis.com/auth/firebase.messaging', aud, iat: now, exp: now + 3600 })}`;
  const der = unb64(account.private_key.replace(/-----[^-]+-----/g, '').replace(/\s/g, ''));
  const key = await crypto.subtle.importKey('pkcs8', der, { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' }, false, ['sign']);
  const sig = b64(await crypto.subtle.sign('RSASSA-PKCS1-v1_5', key, new TextEncoder().encode(body)));
  const r = await fetch(aud, { method: 'POST', body: new URLSearchParams({ grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer', assertion: `${body}.${sig}` }) });
  if (!r.ok) throw new Error(`push sign-in: ${r.status}`);
  const j = await r.json();
  token = { value: j.access_token, until: Date.now() + (j.expires_in - 120) * 1000, for: account.client_email };
  return token.value;
}

/** [loud] is for news somebody is waiting for, and may wake a sleeping phone. */
export async function wake(env, topics, loud) {
  if (!env.FIREBASE_SERVICE_ACCOUNT || !topics.length) return;
  try {
    const account = JSON.parse(env.FIREBASE_SERVICE_ACCOUNT);
    const bearer = await access(account);
    const to = `${env.FCM_URL ?? 'https://fcm.googleapis.com'}/v1/projects/${account.project_id}/messages:send`;
    const all = await Promise.all(topics.map((topic) => fetch(to, {
      method: 'POST',
      headers: { authorization: `Bearer ${bearer}`, 'content-type': 'application/json' },
      body: JSON.stringify({ message: { topic, data: { do: 'sync' }, android: { priority: loud ? 'HIGH' : 'NORMAL', collapse_key: 'sync', ttl: '86400s' } } }),
    })));
    for (const r of all) if (!r.ok) console.error('push', r.status, (await r.text()).slice(0, 300));
  } catch (e) {
    // Never let a push fail the thing it was about: phones also look on their own.
    console.error(String(e));
  }
}

/** The public half of the Firebase settings, straight from the google-services.json of the app. */
export function pushConfig(env) {
  if (!env.FIREBASE_SERVICE_ACCOUNT || !env.GOOGLE_SERVICES) return null;
  try {
    const g = JSON.parse(env.GOOGLE_SERVICES);
    const c = g.client.find((x) => x.client_info.android_client_info?.package_name === 'app.avartan') ?? g.client[0];
    return { project: g.project_info.project_id, sender: g.project_info.project_number, app: c.client_info.mobilesdk_app_id, key: c.api_key[0].current_key };
  } catch (e) {
    console.error('GOOGLE_SERVICES', String(e));
    return null;
  }
}
