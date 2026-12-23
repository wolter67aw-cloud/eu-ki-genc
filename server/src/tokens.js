// Sitzungs-Token: kurzlebiger Ausweis, den die App nach der Abo-Prüfung bekommt und bei jeder KI-Anfrage mitschickt.
// Aufbau: base64url(JSON) + "." + HMAC-SHA256 – ohne Datenbankzugriff prüfbar, nicht fälschbar ohne SESSION_SECRET.
import { createHmac, createHash, timingSafeEqual } from 'node:crypto';

const b64 = (buf) => Buffer.from(buf).toString('base64url');

function mac(secret, payload) {
  return createHmac('sha256', secret).update(payload).digest('base64url');
}

export function signSession(secret, claims) {
  const payload = b64(JSON.stringify(claims));
  return `${payload}.${mac(secret, payload)}`;
}

/** Liefert die Angaben aus dem Token oder null (gefälscht, beschädigt oder abgelaufen). */
export function verifySession(secret, token, now = Date.now()) {
  if (typeof token !== 'string') return null;
  const dot = token.indexOf('.');
  if (dot <= 0) return null;
  const payload = token.slice(0, dot);
  const given = Buffer.from(token.slice(dot + 1));
  const expected = Buffer.from(mac(secret, payload));
  if (given.length !== expected.length || !timingSafeEqual(given, expected)) return null;
  try {
    const claims = JSON.parse(Buffer.from(payload, 'base64url').toString('utf8'));
    if (typeof claims.exp !== 'number' || claims.exp * 1000 <= now) return null;
    if (typeof claims.sub !== 'string' || !claims.sub) return null;
    return claims;
  } catch {
    return null;
  }
}

/** Kennung eines Abos/Testers für die Datenbank – der Kauf-Token selbst wird nicht gespeichert. */
export function entitlementId(prefix, value) {
  return `${prefix}:${createHash('sha256').update(value).digest('hex').slice(0, 40)}`;
}

/** Vergleich ohne Zeitunterschiede (gegen Ausprobieren von Tester-Codes). */
export function safeEqual(a, b) {
  const x = createHash('sha256').update(String(a)).digest();
  const y = createHash('sha256').update(String(b)).digest();
  return timingSafeEqual(x, y);
}
