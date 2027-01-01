// KI-GenC Plus – der eigentliche Server.
//
// 1. POST /v1/session              App weist sich aus (Abo-Kauf bei Google/Apple, Tester-Code oder Gratis-Stufe) → bekommt Sitzungs-Token
// 2. …  /v1/mistral/<Pfad>         KI-Anfragen: Sitzung prüfen, Monatsgrenze prüfen, mit DEINEM Mistral-Schlüssel weiterleiten
// 3. GET  /v1/usage                Verbrauch des laufenden Monats (für die Anzeige in der App)
// 4. GET  /healthz                 Lebenszeichen
//
// Der Mistral-Schlüssel verlässt den Server nie. Inhalte der Anfragen werden weder gespeichert noch protokolliert.
import { signSession, verifySession, entitlementId, safeEqual } from './tokens.js';
import { monthKey, dayKey } from './store.js';
import { costMicroUsd, extractUsage } from './pricing.js';
import { modelAllowed } from './config.js';

/** Erlaubte Mistral-Aufrufe – alles andere wird abgelehnt. */
const ROUTES = [
  { id: 'chat', method: 'POST', re: /^\/chat\/completions$/ },
  { id: 'conversations', method: 'POST', re: /^\/conversations(\/[A-Za-z0-9_-]+)?$/ },
  { id: 'agents', method: 'POST', re: /^\/agents$/ },
  { id: 'models', method: 'GET', re: /^\/models$/ },
  { id: 'transcription', method: 'POST', re: /^\/audio\/transcriptions$/ },
  { id: 'file', method: 'GET', re: /^\/files\/[A-Za-z0-9_-]+\/content$/ },
];

/** Gemeinsamer Zähler aller Gratis-Nutzer (Kosten je Monat). */
const FREE_TOTAL_ID = 'free:total';

const MESSAGES = {
  no_session: 'Bitte KI-GenC Plus erneut bestätigen (Sitzung fehlt oder ist abgelaufen).',
  no_entitlement: 'Kein gültiges KI-GenC-Plus-Abo gefunden.',
  tester_invalid: 'Dieser Tester-Code ist nicht gültig oder abgelaufen.',
  budget: 'Dein KI-GenC-Plus-Kontingent für diesen Monat ist aufgebraucht. Am Monatsersten steht es wieder voll zur Verfügung.',
  free_closed: 'Die Gratis-Stufe ist gerade nicht verfügbar.',
  free_limit: 'Deine kostenlosen KI-Anfragen für heute sind aufgebraucht. Morgen geht es weiter – oder sofort mit KI-GenC Plus oder einem eigenen Mistral-Schlüssel.',
  free_pool: 'Das kostenlose Kontingent aller Nutzer ist für diesen Monat aufgebraucht. Mit KI-GenC Plus oder einem eigenen Mistral-Schlüssel geht es sofort weiter.',
  plus_only: 'Diese Funktion ist in der Gratis-Stufe nicht enthalten. Du kannst sie mit KI-GenC Plus oder einem eigenen Mistral-Schlüssel nutzen.',
  rate: 'Zu viele Anfragen in kurzer Zeit – bitte einen Moment warten.',
  too_large: 'Die Anfrage ist zu groß.',
  not_found: 'Diese Funktion gibt es auf dem Server nicht.',
  bad_request: 'Die Anfrage ist unvollständig.',
  upstream: 'Mistral ist gerade nicht erreichbar. Bitte später erneut versuchen.',
  store: 'Das Abo konnte gerade nicht geprüft werden. Bitte später erneut versuchen.',
};

function json(res, status, body, headers = {}) {
  const data = JSON.stringify(body);
  res.writeHead(status, { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store', ...headers });
  res.end(data);
}

function fail(res, status, code) {
  json(res, status, { message: MESSAGES[code] ?? code, code });
}

async function readBody(req, limit) {
  const chunks = [];
  let size = 0;
  let tooLarge = false;
  for await (const chunk of req) {
    size += chunk.length;
    if (size > limit) {
      // Nicht mitten im Hochladen abbrechen – sonst sieht die App nur einen Verbindungsfehler statt der Meldung.
      // Den Rest verwerfen (bis zu einer harten Obergrenze), danach sauber mit 413 antworten.
      tooLarge = true;
      chunks.length = 0;
      if (size > limit * 4 + 1024 * 1024) break;
      continue;
    }
    chunks.push(chunk);
  }
  if (tooLarge) {
    const e = new Error('too_large');
    e.code = 'too_large';
    throw e;
  }
  return Buffer.concat(chunks);
}

/** Einfache Bremse je Minute (pro Server-Instanz, im Arbeitsspeicher). */
class RateLimiter {
  constructor(perMinute, now) {
    this.perMinute = perMinute;
    this.now = now;
    this.hits = new Map();
  }
  allow(key) {
    const t = this.now();
    const minute = Math.floor(t / 60000);
    const entry = this.hits.get(key);
    if (!entry || entry.minute !== minute) {
      if (this.hits.size > 5000) this.hits.clear();
      this.hits.set(key, { minute, count: 1 });
      return true;
    }
    entry.count += 1;
    return entry.count <= this.perMinute;
  }
}

/**
 * @param deps { config, store, google, apple, fetchImpl?, now?, log? }
 * @returns (req, res) => Promise<void>  – für node:http
 */
export function createApp({ config, store, google, apple, fetchImpl = fetch, now = () => Date.now(), log = () => {} }) {
  const requestLimiter = new RateLimiter(config.requestsPerMinute, now);
  const sessionLimiter = new RateLimiter(10, now);
  const budgetMicro = (plan) => Math.round((plan === 'tester' ? config.testerBudgetUsd : config.plusBudgetUsd) * 1e6);

  const freeOpen = () => config.freeDailyRequests > 0 && dayKey(new Date(now())) >= config.freeFrom;
  const freePoolEmpty = async () =>
    (await store.getUsage(FREE_TOTAL_ID, monthKey(new Date(now())))).microUsd >= Math.round(config.freeTotalUsd * 1e6);
  let purgedDay = '';
  /** Löscht einmal am Tag die Zähler vergangener Tage. */
  async function purgeOldFree() {
    const today = dayKey(new Date(now()));
    if (purgedDay === today) return;
    purgedDay = today;
    try { await store.purgeFree(today); } catch (e) { log('purge_error', { error: String(e?.message ?? e) }); }
  }

  /** Prüft Abo oder Tester-Code und liefert { id, plan, platform, expiresAt } oder einen Fehlercode. */
  async function resolveEntitlement(platform, token) {
    const t = now();
    if (platform === 'tester') {
      const code = token.trim().toUpperCase();
      const known = config.testerCodes.some((c) => safeEqual(c, code));
      const until = config.testerExpires ? Date.parse(`${config.testerExpires}T23:59:59Z`) : 0;
      if (!known || !(until > t)) return { error: 'tester_invalid' };
      return { id: entitlementId('t', code), plan: 'tester', platform, expiresAt: until };
    }
    if (platform === 'free') {
      // Zufällige Kennung der App-Installation – kein Konto, keine Gerätenummer
      if (!/^[A-Za-z0-9-]{32,64}$/.test(token)) return { error: 'bad_request' };
      if (!freeOpen()) return { error: 'free_closed' };
      return { id: entitlementId('f', token), plan: 'free', platform, expiresAt: t + config.sessionHours * 3600_000 };
    }
    const verifier = platform === 'android' ? google : platform === 'ios' ? apple : null;
    if (!verifier) return { error: 'bad_request' };
    // Kennung: bei Android der Kauf-Token, bei iOS die Transaktionsnummer (nur als Prüfsumme gespeichert)
    let id = entitlementId(platform === 'android' ? 'a' : 'i', token);
    const cached = await store.getEntitlement(id);
    if (cached && cached.expiresAt > t && t - cached.checkedAt < config.recheckHours * 3600_000) {
      return { id, plan: cached.plan, platform, expiresAt: cached.expiresAt };
    }
    let result;
    try {
      result = await verifier.verify(token);
    } catch (e) {
      log('store_error', { platform, error: String(e?.message ?? e) });
      // Store nicht erreichbar: eine noch nicht abgelaufene frühere Prüfung gilt weiter
      if (cached && cached.expiresAt > t) return { id, plan: cached.plan, platform, expiresAt: cached.expiresAt };
      return { error: 'store' };
    }
    if (!result.entitled) return { error: 'no_entitlement', reason: result.reason };
    // iOS: Kennung ist immer die ERSTE Transaktion des Abos – so teilen sich alle Verlängerungen ein Kontingent,
    // egal welche Transaktionsnummer die App schickt (die App sollte gleich die erste schicken, dann greift der Zwischenspeicher).
    if (platform === 'ios' && result.originalTransactionId) id = entitlementId('i', result.originalTransactionId);
    const entitlement = { id, plan: 'plus', platform, expiresAt: result.expiresAt, checkedAt: t };
    await store.putEntitlement(entitlement);
    return entitlement;
  }

  async function usageInfo(id, plan) {
    if (plan === 'free') {
      const limit = config.freeDailyRequests;
      const day = dayKey(new Date(now()));
      const requests = await store.getFree(id, day);
      return { usedPercent: limit ? Math.min(100, Math.round((requests / limit) * 100)) : 100, requests, limit, remaining: Math.max(0, limit - requests), day };
    }
    const u = await store.getUsage(id, monthKey(new Date(now())));
    const budget = budgetMicro(plan);
    return { usedPercent: Math.min(100, Math.round((u.microUsd / budget) * 100)), requests: u.requests, month: monthKey(new Date(now())) };
  }

  async function handleSession(req, res) {
    const ip = String(req.headers['x-forwarded-for'] ?? req.socket?.remoteAddress ?? '').split(',')[0].trim();
    if (!sessionLimiter.allow(ip)) return fail(res, 429, 'rate');
    let body;
    try {
      body = JSON.parse((await readBody(req, 16 * 1024)).toString('utf8'));
    } catch {
      return fail(res, 400, 'bad_request');
    }
    const platform = String(body?.platform ?? '');
    const token = String(body?.token ?? '');
    if (!token || token.length > 4096) return fail(res, 400, 'bad_request');
    const e = await resolveEntitlement(platform, token);
    if (e.error) {
      log('session_denied', { platform, error: e.error, reason: e.reason });
      return fail(res, e.error === 'store' ? 503 : e.error === 'bad_request' ? 400 : 403, e.error);
    }
    const t = now();
    const exp = Math.floor(Math.min(e.expiresAt, t + config.sessionHours * 3600_000) / 1000);
    const session = signSession(config.sessionSecret, { sub: e.id, plan: e.plan, exp });
    log('session', { id: e.id.slice(0, 10), plan: e.plan });
    return json(res, 200, { session, plan: e.plan, sessionExpiresAt: exp * 1000, entitlementExpiresAt: e.expiresAt, usage: await usageInfo(e.id, e.plan) });
  }

  function sessionOf(req) {
    const header = String(req.headers.authorization ?? '');
    const token = header.startsWith('Bearer ') ? header.slice(7).trim() : '';
    return verifySession(config.sessionSecret, token, now());
  }

  async function handleProxy(req, res, path, search) {
    const claims = sessionOf(req);
    if (!claims) return fail(res, 401, 'no_session');
    const route = ROUTES.find((r) => r.method === req.method && r.re.test(path));
    if (!route) return fail(res, 404, 'not_found');
    if (!requestLimiter.allow(claims.sub)) return fail(res, 429, 'rate');
    const month = monthKey(new Date(now()));
    const free = claims.plan === 'free';
    const day = dayKey(new Date(now()));
    if (free) {
      if (!freeOpen()) return fail(res, 403, 'free_closed');
      if (route.id !== 'chat' && route.id !== 'models') return fail(res, 403, 'plus_only');
      if (route.id === 'chat' && (await freePoolEmpty())) return fail(res, 402, 'free_pool');
    } else {
      const used = await store.getUsage(claims.sub, month);
      if (used.microUsd >= budgetMicro(claims.plan)) return fail(res, 402, 'budget');
    }

    let body = null;
    if (req.method !== 'GET') {
      try {
        body = await readBody(req, free ? config.freeMaxBodyBytes : config.maxBodyBytes);
      } catch (e) {
        return fail(res, e.code === 'too_large' ? 413 : 400, e.code === 'too_large' ? 'too_large' : 'bad_request');
      }
    }
    const contentType = String(req.headers['content-type'] ?? '');
    let model = '';
    let imageGeneration = false;
    // Gratis-Stufe: nur JSON, sonst ließen sich Modell und Antwortlänge nicht festlegen
    if (free && body && !contentType.includes('application/json')) return fail(res, 400, 'bad_request');
    if (body && contentType.includes('application/json')) {
      try {
        const parsed = JSON.parse(body.toString('utf8'));
        if (typeof parsed.model === 'string') {
          // Nur freigegebene Modelle – alles andere läuft auf dem Standardmodell (Kostenkontrolle)
          if (!modelAllowed(config.allowedModels, parsed.model)) parsed.model = config.defaultModel;
          model = parsed.model;
        }
        if (free) {
          parsed.model = config.freeModel;
          model = parsed.model;
          parsed.max_tokens = Math.min(Number(parsed.max_tokens) > 0 ? Number(parsed.max_tokens) : config.freeMaxTokens, config.freeMaxTokens);
          parsed.n = 1;
        }
        imageGeneration = JSON.stringify(parsed.tools ?? '').includes('image_generation');
        body = Buffer.from(JSON.stringify(parsed));
      } catch {
        return fail(res, 400, 'bad_request');
      }
    }

    const counted = free && route.id === 'chat';
    if (counted) {
      await purgeOldFree();
      if (!(await store.takeFree(claims.sub, day, config.freeDailyRequests))) return fail(res, 402, 'free_limit');
    }
    /** Hat Mistral nicht geantwortet, zählt die Anfrage nicht. */
    const giveBack = async () => {
      if (!counted) return;
      try { await store.returnFree(claims.sub, day); } catch (e) { log('usage_error', { error: String(e?.message ?? e) }); }
    };

    const headers = { authorization: `Bearer ${config.mistralKey}`, 'user-agent': 'KI-GenC-Plus-Server' };
    if (contentType) headers['content-type'] = contentType;
    if (req.headers.accept) headers.accept = String(req.headers.accept);
    // Bricht die App ab (z. B. „Stoppen“), wird auch die Anfrage bei Mistral beendet
    const abort = new AbortController();
    res.on('close', () => { if (!res.writableEnded) abort.abort(); });
    let upstream;
    try {
      upstream = await fetchImpl(`${config.mistralBase}${path}${search}`, {
        method: req.method, headers, body: body ?? undefined, signal: AbortSignal.any([abort.signal, AbortSignal.timeout(10 * 60_000)]),
      });
    } catch (e) {
      await giveBack();
      log('upstream_error', { route: route.id, error: String(e?.message ?? e) });
      return fail(res, 502, 'upstream');
    }

    if (upstream.status >= 400) await giveBack();

    const outHeaders = { 'cache-control': 'no-store' };
    for (const name of ['content-type', 'content-disposition', 'retry-after']) {
      const v = upstream.headers.get(name);
      if (v) outHeaders[name] = v;
    }
    if (model) outHeaders['x-kigenc-model'] = model;
    res.writeHead(upstream.status, outHeaders);

    // Antwort durchreichen (auch gestreamt) und nebenbei die Token-Zahlen am Ende mitlesen
    let responseBytes = 0;
    let tail = '';
    const textual = /json|event-stream|text/.test(upstream.headers.get('content-type') ?? '');
    try {
      if (upstream.body) {
        for await (const chunk of upstream.body) {
          responseBytes += chunk.length;
          if (textual) tail = (tail + Buffer.from(chunk).toString('utf8')).slice(-16384);
          if (!res.write(chunk)) await new Promise((resolve) => res.once('drain', resolve));
        }
      }
    } catch (e) {
      log('stream_error', { route: route.id, error: String(e?.message ?? e) });
    }
    res.end();

    if (upstream.status < 400) {
      const cost = costMicroUsd(config.prices, route.id, {
        model, usage: extractUsage(tail), requestBytes: body?.length ?? 0, responseBytes, imageGeneration,
      });
      try {
        await store.addUsage(free ? FREE_TOTAL_ID : claims.sub, month, cost);
      } catch (e) {
        log('usage_error', { error: String(e?.message ?? e) });
      }
      log('request', { id: claims.sub.slice(0, 10), route: route.id, status: upstream.status, microUsd: cost });
    } else {
      log('request', { id: claims.sub.slice(0, 10), route: route.id, status: upstream.status, microUsd: 0 });
    }
  }

  return async function app(req, res) {
    try {
      const url = new URL(req.url ?? '/', 'http://localhost');
      const path = url.pathname;
      if (path === '/healthz') return json(res, 200, { ok: true });
      if (path === '/v1/session' && req.method === 'POST') return await handleSession(req, res);
      if (path === '/v1/usage' && req.method === 'GET') {
        const claims = sessionOf(req);
        if (!claims) return fail(res, 401, 'no_session');
        return json(res, 200, { plan: claims.plan, usage: await usageInfo(claims.sub, claims.plan) });
      }
      if (path.startsWith('/v1/mistral/')) return await handleProxy(req, res, path.slice('/v1/mistral'.length), url.search);
      return fail(res, 404, 'not_found');
    } catch (e) {
      log('error', { error: String(e?.message ?? e) });
      if (!res.headersSent) fail(res, 500, 'upstream');
      else res.end();
    }
  };
}
