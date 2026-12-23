// Abo-Prüfung bei Google Play (Google Play Developer API, purchases.subscriptionsv2.get).
// Anmeldung mit dem Dienstkonto – dasselbe Konto wie für den automatischen Upload, zusätzlich mit dem Recht,
// Bestellungen und Abos einzusehen.
import { createSign } from 'node:crypto';

const SCOPE = 'https://www.googleapis.com/auth/androidpublisher';
const ENTITLED = new Set(['SUBSCRIPTION_STATE_ACTIVE', 'SUBSCRIPTION_STATE_IN_GRACE_PERIOD', 'SUBSCRIPTION_STATE_CANCELED']);

export class GoogleVerifier {
  constructor({ serviceAccountJson, packageName, productIds, fetchImpl = fetch, now = () => Date.now() }) {
    this.account = serviceAccountJson ? JSON.parse(serviceAccountJson) : null;
    this.packageName = packageName;
    this.productIds = new Set(productIds);
    this.fetch = fetchImpl;
    this.now = now;
    this.cached = null; // { token, exp }
  }

  get configured() {
    return Boolean(this.account?.client_email && this.account?.private_key);
  }

  async accessToken() {
    const nowSec = Math.floor(this.now() / 1000);
    if (this.cached && this.cached.exp - 60 > nowSec) return this.cached.token;
    const enc = (o) => Buffer.from(JSON.stringify(o)).toString('base64url');
    const unsigned = `${enc({ alg: 'RS256', typ: 'JWT' })}.${enc({
      iss: this.account.client_email, scope: SCOPE, aud: 'https://oauth2.googleapis.com/token', iat: nowSec, exp: nowSec + 3600,
    })}`;
    const signature = createSign('RSA-SHA256').update(unsigned).sign(this.account.private_key).toString('base64url');
    const r = await this.fetch('https://oauth2.googleapis.com/token', {
      method: 'POST',
      headers: { 'content-type': 'application/x-www-form-urlencoded' },
      body: new URLSearchParams({ grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer', assertion: `${unsigned}.${signature}` }),
    });
    if (!r.ok) throw new Error(`Google-Anmeldung fehlgeschlagen (${r.status})`);
    const j = await r.json();
    this.cached = { token: j.access_token, exp: nowSec + (j.expires_in ?? 3600) };
    return this.cached.token;
  }

  /** @returns {Promise<{entitled: boolean, expiresAt: number, reason?: string}>} */
  async verify(purchaseToken) {
    if (!this.configured) return { entitled: false, expiresAt: 0, reason: 'not_configured' };
    const url = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${encodeURIComponent(this.packageName)}` +
      `/purchases/subscriptionsv2/tokens/${encodeURIComponent(purchaseToken)}`;
    const r = await this.fetch(url, { headers: { authorization: `Bearer ${await this.accessToken()}` } });
    if (r.status === 400 || r.status === 404 || r.status === 410) return { entitled: false, expiresAt: 0, reason: 'unknown_token' };
    if (!r.ok) throw new Error(`Google Play antwortet mit ${r.status}`);
    return interpretGoogle(await r.json(), this.productIds, this.now());
  }
}

/** Wertet die Antwort von Google aus (eigene Funktion, damit sie ohne Netz testbar ist). */
export function interpretGoogle(purchase, productIds, now) {
  const items = (purchase.lineItems ?? []).filter((i) => productIds.size === 0 || productIds.has(i.productId));
  if (!items.length) return { entitled: false, expiresAt: 0, reason: 'other_product' };
  const expiresAt = Math.max(...items.map((i) => Date.parse(i.expiryTime ?? '') || 0));
  if (!ENTITLED.has(purchase.subscriptionState)) return { entitled: false, expiresAt, reason: purchase.subscriptionState ?? 'no_state' };
  if (expiresAt <= now) return { entitled: false, expiresAt, reason: 'expired' };
  return { entitled: true, expiresAt };
}
