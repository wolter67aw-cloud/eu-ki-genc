// Einstellungen des Servers – alles kommt aus Umgebungsvariablen (bei Scaleway: „Secrets“ bzw. „Environment variables“).
// Geheimnisse stehen NIE im Repository.

/** Listenpreise in US-Dollar je 1 Mio. Tokens [Eingabe, Ausgabe] – Schlüssel = Anfang des Modellnamens.
 *  Stand 12/2026 (Small, Medium geprüft); vor dem Start in der Mistral-Konsole gegenprüfen.
 *  Überschreiben mit der Umgebungsvariablen PRICES_JSON (gleicher Aufbau). */
export const DEFAULT_PRICES = {
  models: {
    'mistral-small': [0.15, 0.6],
    'mistral-medium': [1.5, 7.5],
    // Aus Mistrals Preisliste vom 22.12.2026:
    'mistral-large': [0.7, 2.1],
    'magistral-medium': [2.0, 5.0],
    'magistral-small': [0.5, 1.5],
    // Codestral und Devstral stehen dort nicht – für sie gilt der (hoch angesetzte) Ersatzpreis unten.
  },
  /** Für Modelle ohne Eintrag – bewusst hoch angesetzt, damit nichts unterschätzt wird. */
  fallback: [2.0, 8.0],
  /** Pauschalen in US-Dollar, wenn die Antwort keine Token-Zahlen enthält. */
  flat: {
    transcriptionRequest: 0.02,
    transcriptionPerMb: 0.005,
    imageGeneration: 0.05,
    conversation: 0.02,
  },
};

export const DEFAULT_ALLOWED_MODELS = ['mistral-*', 'codestral-*', 'devstral-*', 'magistral-*', 'ministral-*', 'pixtral-*', 'voxtral-*'];

/** Prüft einen Modellnamen gegen die Freigabeliste (Einträge mit * am Ende sind Namensanfänge). */
export function modelAllowed(allowed, model) {
  const name = String(model ?? '');
  return allowed.some((a) => (a.endsWith('*') ? name.startsWith(a.slice(0, -1)) : a === name));
}

function list(value, fallback) {
  const items = (value ?? '').split(',').map((s) => s.trim()).filter(Boolean);
  return items.length ? items : fallback;
}

/** Wie number(), aber 0 ist erlaubt (= ausgeschaltet). */
function numberOrZero(value, fallback) {
  if (value === undefined || String(value).trim() === '') return fallback;
  const n = Number(value);
  return Number.isFinite(n) && n >= 0 ? n : fallback;
}

function number(value, fallback) {
  const n = Number(value);
  return Number.isFinite(n) && n > 0 ? n : fallback;
}

export function loadConfig(env = process.env) {
  let prices = DEFAULT_PRICES;
  if (env.PRICES_JSON) {
    const p = JSON.parse(env.PRICES_JSON);
    prices = {
      models: p.models ?? DEFAULT_PRICES.models,
      fallback: p.fallback ?? DEFAULT_PRICES.fallback,
      flat: { ...DEFAULT_PRICES.flat, ...(p.flat ?? {}) },
    };
  }
  return {
    port: number(env.PORT, 8080),
    production: env.NODE_ENV === 'production',
    mistralBase: (env.MISTRAL_BASE || 'https://api.mistral.ai/v1').replace(/\/+$/, ''),
    mistralKey: env.MISTRAL_API_KEY || '',
    sessionSecret: env.SESSION_SECRET || '',
    sessionHours: number(env.SESSION_HOURS, 12),
    databaseUrl: env.DATABASE_URL || '',
    // Abos
    androidPackage: env.ANDROID_PACKAGE || 'eu.kigenc.app',
    googleServiceAccount: env.GOOGLE_SERVICE_ACCOUNT_JSON || '',
    appleBundleId: env.APPLE_BUNDLE_ID || 'eu.kigenc.app',
    appleIssuerId: env.APPLE_ISSUER_ID || '',
    appleKeyId: env.APPLE_KEY_ID || '',
    applePrivateKey: (env.APPLE_PRIVATE_KEY || '').replace(/\\n/g, '\n'),
    productIds: list(env.PLUS_PRODUCT_IDS, ['kigenc_plus_monthly', 'kigenc_plus_yearly']),
    /** So lange gilt eine Abo-Prüfung, bevor der Store erneut gefragt wird. */
    recheckHours: number(env.RECHECK_HOURS, 6),
    // Tester
    testerCodes: list(env.TESTER_CODES, []).map((c) => c.toUpperCase()),
    testerExpires: env.TESTER_EXPIRES || '',
    // Grenzen
    plusBudgetUsd: number(env.PLUS_BUDGET_USD, 2.5),
    testerBudgetUsd: number(env.TESTER_BUDGET_USD, 1.0),
    // Gratis-Stufe (ohne Abo): Anfragen je Gerät und Tag; 0 schaltet sie aus
    freeDailyRequests: Math.floor(numberOrZero(env.FREE_DAILY_REQUESTS, 10)),
    /** Erster Tag der Gratis-Stufe (JJJJ-MM-TT, deutsche Zeit) – vorher gilt noch der Test-Schlüssel in der App. */
    freeFrom: env.FREE_FROM || '2027-02-01',
    /** Obergrenze für ALLE Gratis-Nutzer zusammen je Monat – schützt vor Missbrauch und hohen Kosten. */
    freeTotalUsd: numberOrZero(env.FREE_TOTAL_USD, 10),
    freeModel: env.FREE_MODEL || 'mistral-small-latest',
    freeMaxTokens: number(env.FREE_MAX_TOKENS, 2000),
    freeMaxBodyBytes: number(env.FREE_MAX_BODY_MB, 6) * 1024 * 1024,
    requestsPerMinute: number(env.REQUESTS_PER_MINUTE, 30),
    maxBodyBytes: number(env.MAX_BODY_MB, 20) * 1024 * 1024,
    // Freigegebene Modelle; ein Eintrag mit * am Ende gilt für alle Namen mit diesem Anfang.
    // Standard: alle Modellfamilien, die die App nutzt (Entscheidung des Betreibers, 23.12.2026) – die Kosten begrenzt die Monatsgrenze.
    allowedModels: list(env.ALLOWED_MODELS, DEFAULT_ALLOWED_MODELS),
    defaultModel: env.DEFAULT_MODEL || 'mistral-small-latest',
    prices,
  };
}

/** Prüft beim Start, ob alles Nötige gesetzt ist. Liefert eine Liste von Problemen (leer = in Ordnung). */
export function configProblems(c) {
  const problems = [];
  if (!c.mistralKey) problems.push('MISTRAL_API_KEY fehlt');
  if (c.sessionSecret.length < 32) problems.push('SESSION_SECRET fehlt oder ist kürzer als 32 Zeichen');
  if (c.production && !c.databaseUrl) problems.push('DATABASE_URL fehlt (ohne Datenbank gehen die Monatsgrenzen bei jedem Neustart verloren)');
  return problems;
}
