// Abo-Prüfung beim App Store (App Store Server API, „Get All Subscription Statuses“).
// Anmeldung mit einem In-App-Kauf-Schlüssel aus App Store Connect (Schlüssel-ID, Aussteller-ID, .p8-Datei).
import { createSign } from 'node:crypto';

const PRODUCTION = 'https://api.storekit.apple.com';
const SANDBOX = 'https://api.storekit-sandbox.apple.com';
/** 1 = aktiv, 4 = Kulanzzeit bei Zahlungsproblem. (2 abgelaufen, 3 Zahlung wird wiederholt, 5 widerrufen) */
const ENTITLED = new Set([1, 4]);

export class AppleVerifier {
  constructor({ issuerId, keyId, privateKey, bundleId, productIds, fetchImpl = fetch, now = () => Date.now() }) {
    this.issuerId = issuerId;
    this.keyId = keyId;
    this.privateKey = privateKey;
    this.bundleId = bundleId;
    this.productIds = new Set(productIds);
    this.fetch = fetchImpl;
    this.now = now;
  }

  get configured() {
    return Boolean(this.issuerId && this.keyId && this.privateKey);
  }

  jwt() {
    const nowSec = Math.floor(this.now() / 1000);
    const enc = (o) => Buffer.from(JSON.stringify(o)).toString('base64url');
    const unsigned = `${enc({ alg: 'ES256', kid: this.keyId, typ: 'JWT' })}.${enc({
      iss: this.issuerId, iat: nowSec, exp: nowSec + 600, aud: 'appstoreconnect-v1', bid: this.bundleId,
    })}`;
    const signature = createSign('SHA256').update(unsigned).sign({ key: this.privateKey, dsaEncoding: 'ieee-p1363' }).toString('base64url');
    return `${unsigned}.${signature}`;
  }

  /** @returns {Promise<{entitled: boolean, expiresAt: number, originalTransactionId?: string, reason?: string}>} */
  async verify(transactionId) {
    if (!this.configured) return { entitled: false, expiresAt: 0, reason: 'not_configured' };
    if (!/^[0-9]{1,32}$/.test(transactionId)) return { entitled: false, expiresAt: 0, reason: 'unknown_token' };
    // Erst die echte Umgebung, bei „nicht gefunden“ die Testumgebung (so empfiehlt es Apple)
    for (const base of [PRODUCTION, SANDBOX]) {
      const r = await this.fetch(`${base}/inApps/v1/subscriptions/${transactionId}`, { headers: { authorization: `Bearer ${this.jwt()}` } });
      if (r.status === 404 || r.status === 400) continue;
      if (!r.ok) throw new Error(`App Store antwortet mit ${r.status}`);
      return interpretApple(await r.json(), this.productIds, this.bundleId, this.now());
    }
    return { entitled: false, expiresAt: 0, reason: 'unknown_token' };
  }
}

function decodePayload(jws) {
  try {
    return JSON.parse(Buffer.from(String(jws).split('.')[1], 'base64url').toString('utf8'));
  } catch {
    return null;
  }
}

/** Wertet die Antwort von Apple aus. Die Antwort kommt direkt von Apple (TLS), deshalb genügt das Auslesen der Nutzdaten. */
export function interpretApple(status, productIds, bundleId, now) {
  if (status.bundleId && status.bundleId !== bundleId) return { entitled: false, expiresAt: 0, reason: 'other_app' };
  let best = { entitled: false, expiresAt: 0, reason: 'no_subscription' };
  for (const group of status.data ?? []) {
    for (const t of group.lastTransactions ?? []) {
      const info = decodePayload(t.signedTransactionInfo);
      if (!info) continue;
      if (productIds.size && !productIds.has(info.productId)) continue;
      const expiresAt = Number(info.expiresDate) || 0;
      const entitled = ENTITLED.has(Number(t.status)) && expiresAt > now;
      if (entitled && expiresAt > best.expiresAt) best = { entitled: true, expiresAt, originalTransactionId: t.originalTransactionId };
      else if (!best.entitled) best = { entitled: false, expiresAt, reason: `status_${t.status}` };
    }
  }
  return best;
}
