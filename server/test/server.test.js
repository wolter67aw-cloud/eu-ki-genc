// Tests für den Plus-Server: ein nachgebautes „Mistral“ und nachgebaute Store-Prüfungen, kein echtes Netz.
import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { generateKeyPairSync, createVerify } from 'node:crypto';
import { loadConfig, configProblems } from '../src/config.js';
import { MemoryStore, monthKey } from '../src/store.js';
import { createApp } from '../src/app.js';
import { signSession, verifySession, entitlementId } from '../src/tokens.js';
import { costMicroUsd, extractUsage } from '../src/pricing.js';
import { interpretGoogle, GoogleVerifier } from '../src/google.js';
import { interpretApple, AppleVerifier } from '../src/apple.js';

const SECRET = 'x'.repeat(40);
let upstream, upstreamUrl, seen;

function listen(handler) {
  return new Promise((resolve) => {
    const s = createServer(handler);
    s.unref(); // ein fehlgeschlagener Test darf den Testlauf nicht offen halten
    s.listen(0, '127.0.0.1', () => resolve(s));
  });
}

before(async () => {
  seen = [];
  upstream = await listen(async (req, res) => {
    const chunks = [];
    for await (const c of req) chunks.push(c);
    const body = Buffer.concat(chunks).toString('utf8');
    seen.push({ method: req.method, url: req.url, auth: req.headers.authorization, body, type: req.headers['content-type'] });
    if (req.url === '/v1/models') {
      res.writeHead(200, { 'content-type': 'application/json' });
      return res.end(JSON.stringify({ data: [{ id: 'mistral-small-latest' }] }));
    }
    if (req.url === '/v1/chat/completions' && body.includes('"stream":true')) {
      res.writeHead(200, { 'content-type': 'text/event-stream' });
      res.write('data: {"choices":[{"delta":{"content":"Hal"}}]}\n\n');
      res.write('data: {"choices":[{"delta":{"content":"lo"}}],"usage":{"prompt_tokens":1000,"completion_tokens":500,"total_tokens":1500}}\n\n');
      return res.end('data: [DONE]\n\n');
    }
    if (req.url === '/v1/chat/completions' && body.includes('kaputt')) {
      res.writeHead(401, { 'content-type': 'application/json' });
      return res.end(JSON.stringify({ message: 'Unauthorized' }));
    }
    if (req.url === '/v1/chat/completions') {
      res.writeHead(200, { 'content-type': 'application/json' });
      return res.end(JSON.stringify({ choices: [{ message: { content: 'Hallo' } }], usage: { prompt_tokens: 2000000, completion_tokens: 0 } }));
    }
    if (req.url === '/v1/audio/transcriptions') {
      res.writeHead(200, { 'content-type': 'application/json' });
      return res.end(JSON.stringify({ text: 'hallo welt' }));
    }
    res.writeHead(404);
    res.end();
  });
  upstreamUrl = `http://127.0.0.1:${upstream.address().port}/v1`;
});

after(() => upstream.close());

async function startApp({ env = {}, google, apple, clock } = {}) {
  const config = loadConfig({
    MISTRAL_API_KEY: 'server-key', SESSION_SECRET: SECRET, MISTRAL_BASE: upstreamUrl,
    TESTER_CODES: 'KIG-AAAA-1111, kig-bbbb-2222', TESTER_EXPIRES: '2099-01-31', TESTER_BUDGET_USD: '1', PLUS_BUDGET_USD: '2.5', ...env,
  });
  const store = new MemoryStore();
  const now = clock ?? (() => Date.now());
  const fakeVerifier = { verify: async () => ({ entitled: false, expiresAt: 0, reason: 'none' }) };
  const app = createApp({ config, store, google: google ?? fakeVerifier, apple: apple ?? fakeVerifier, now });
  const server = await listen(app);
  const base = `http://127.0.0.1:${server.address().port}`;
  const session = async (platform, token) => {
    const r = await fetch(`${base}/v1/session`, { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ platform, token }) });
    return { status: r.status, body: await r.json() };
  };
  return { base, store, config, session, close: () => server.close() };
}

test('Konfiguration: fehlende Geheimnisse werden gemeldet', () => {
  assert.deepEqual(configProblems(loadConfig({})).length, 2);
  assert.equal(configProblems(loadConfig({ MISTRAL_API_KEY: 'k', SESSION_SECRET: SECRET })).length, 0);
  assert.equal(configProblems(loadConfig({ MISTRAL_API_KEY: 'k', SESSION_SECRET: SECRET, NODE_ENV: 'production' })).length, 1);
});

test('Sitzungs-Token: gültig, gefälscht, abgelaufen', () => {
  const exp = Math.floor(Date.now() / 1000) + 60;
  const t = signSession(SECRET, { sub: 't:abc', plan: 'tester', exp });
  assert.equal(verifySession(SECRET, t).sub, 't:abc');
  assert.equal(verifySession('y'.repeat(40), t), null);
  assert.equal(verifySession(SECRET, t.slice(0, -2) + 'AA'), null);
  assert.equal(verifySession(SECRET, t, (exp + 1) * 1000), null);
  assert.equal(verifySession(SECRET, 'unsinn'), null);
});

test('Kosten: Token-Preise, Schätzung und Pauschalen', () => {
  const prices = loadConfig({}).prices;
  assert.deepEqual(extractUsage('…"usage":{"prompt_tokens":10,"completion_tokens":5}…"usage":{"prompt_tokens":1000,"completion_tokens":500}'), { input: 1000, output: 500 });
  assert.equal(extractUsage('nichts'), null);
  // Small: 1000 × 0,15 $ + 500 × 0,60 $ je Mio. = 450 µ$
  assert.equal(costMicroUsd(prices, 'chat', { model: 'mistral-small-latest', usage: { input: 1000, output: 500 }, requestBytes: 0, responseBytes: 0 }), 450);
  // Medium: 1000 × 1,5 + 500 × 7,5 = 5250 µ$
  assert.equal(costMicroUsd(prices, 'chat', { model: 'mistral-medium-latest', usage: { input: 1000, output: 500 }, requestBytes: 0, responseBytes: 0 }), 5250);
  // unbekanntes Modell → hoher Ersatzpreis
  assert.equal(costMicroUsd(prices, 'chat', { model: 'neu', usage: { input: 1000, output: 0 }, requestBytes: 0, responseBytes: 0 }), 2000);
  assert.equal(costMicroUsd(prices, 'models', {}), 0);
  assert.equal(costMicroUsd(prices, 'transcription', { requestBytes: 2 * 1024 * 1024, responseBytes: 10 }), 30000);
  assert.equal(costMicroUsd(prices, 'conversations', { model: 'mistral-small-latest', usage: null, requestBytes: 10, responseBytes: 10, imageGeneration: true }), 70000);
});

test('Tester-Code: gültig (auch klein geschrieben), ungültig, abgelaufen', async () => {
  const a = await startApp();
  const ok = await a.session('tester', 'kig-aaaa-1111');
  assert.equal(ok.status, 200);
  assert.equal(ok.body.plan, 'tester');
  assert.equal(ok.body.usage.usedPercent, 0);
  assert.ok(verifySession(SECRET, ok.body.session));
  assert.equal((await a.session('tester', 'KIG-ZZZZ-9999')).status, 403);
  assert.equal((await a.session('fax', 'x')).status, 400);
  a.close();
  const old = await startApp({ env: { TESTER_EXPIRES: '2020-01-01' } });
  assert.equal((await old.session('tester', 'KIG-AAAA-1111')).status, 403);
  old.close();
});

test('Weiterleitung: Server-Schlüssel statt Sitzung, Modell-Freigabe, Verbrauch wird gezählt', async () => {
  const a = await startApp();
  const { session } = (await a.session('tester', 'KIG-AAAA-1111')).body;
  seen.length = 0;
  const r = await fetch(`${a.base}/v1/mistral/chat/completions`, {
    method: 'POST', headers: { authorization: `Bearer ${session}`, 'content-type': 'application/json' },
    body: JSON.stringify({ model: 'teures-modell', stream: true, messages: [{ role: 'user', content: 'Hallo' }] }),
  });
  assert.equal(r.status, 200);
  assert.equal(r.headers.get('x-kigenc-model'), 'mistral-small-latest');
  const text = await r.text();
  assert.ok(text.includes('"content":"Hal"') && text.includes('[DONE]'));
  assert.equal(seen[0].auth, 'Bearer server-key');
  assert.ok(seen[0].body.includes('"model":"mistral-small-latest"'));
  await new Promise((r) => setTimeout(r, 30));
  const id = entitlementId('t', 'KIG-AAAA-1111');
  assert.deepEqual(await a.store.getUsage(id, monthKey()), { microUsd: 450, requests: 1 });
  const usage = await (await fetch(`${a.base}/v1/usage`, { headers: { authorization: `Bearer ${session}` } })).json();
  assert.equal(usage.usage.requests, 1);
  a.close();
});

test('Schutz: ohne Sitzung 401, fremde Pfade 404, Fehler von Mistral kosten nichts', async () => {
  const a = await startApp();
  const { session } = (await a.session('tester', 'KIG-BBBB-2222')).body;
  const auth = { authorization: `Bearer ${session}`, 'content-type': 'application/json' };
  assert.equal((await fetch(`${a.base}/v1/mistral/models`)).status, 401);
  assert.equal((await fetch(`${a.base}/v1/mistral/models`, { headers: { authorization: 'Bearer gefälscht.xx' } })).status, 401);
  assert.equal((await fetch(`${a.base}/v1/mistral/models`, { headers: auth })).status, 200);
  assert.equal((await fetch(`${a.base}/v1/mistral/fine_tuning/jobs`, { method: 'POST', headers: auth, body: '{}' })).status, 404);
  assert.equal((await fetch(`${a.base}/v1/mistral/files/abc/content/../../x`, { headers: auth })).status, 404);
  assert.equal((await fetch(`${a.base}/irgendwas`)).status, 404);
  assert.equal((await fetch(`${a.base}/healthz`)).status, 200);
  const failed = await fetch(`${a.base}/v1/mistral/chat/completions`, { method: 'POST', headers: auth, body: JSON.stringify({ model: 'mistral-small-latest', messages: [{ role: 'user', content: 'kaputt' }] }) });
  assert.equal(failed.status, 401);
  await new Promise((r) => setTimeout(r, 30));
  assert.equal((await a.store.getUsage(entitlementId('t', 'KIG-BBBB-2222'), monthKey())).microUsd, 0);
  a.close();
});

test('Monatsgrenze: nach Verbrauch des Kontingents kommt 402, im neuen Monat geht es wieder', async () => {
  let t = Date.parse('2027-01-15T10:00:00Z');
  const a = await startApp({ clock: () => t });
  const { session } = (await a.session('tester', 'KIG-AAAA-1111')).body;
  const call = () => fetch(`${a.base}/v1/mistral/chat/completions`, {
    method: 'POST', headers: { authorization: `Bearer ${session}`, 'content-type': 'application/json' },
    body: JSON.stringify({ model: 'mistral-small-latest', messages: [{ role: 'user', content: 'viel' }] }),
  });
  // Antwort meldet 2 Mio. Eingabe-Tokens → 0,30 $; Tester-Grenze 1 $ → 4 Anfragen gehen, die 5. nicht mehr
  for (let i = 0; i < 4; i++) { assert.equal((await call()).status, 200); await new Promise((r) => setTimeout(r, 20)); }
  const blocked = await call();
  assert.equal(blocked.status, 402);
  assert.equal((await blocked.json()).code, 'budget');
  t = Date.parse('2027-02-01T00:05:00Z');
  const again = (await a.session('tester', 'KIG-AAAA-1111')).body;
  const r = await fetch(`${a.base}/v1/mistral/chat/completions`, {
    method: 'POST', headers: { authorization: `Bearer ${again.session}`, 'content-type': 'application/json' },
    body: JSON.stringify({ model: 'mistral-small-latest', messages: [] }),
  });
  assert.equal(r.status, 200);
  a.close();
});

test('Bremse: mehr Anfragen pro Minute als erlaubt → 429; zu große Anfrage → 413', async () => {
  const a = await startApp({ env: { REQUESTS_PER_MINUTE: '3', MAX_BODY_MB: '1' } });
  const { session } = (await a.session('tester', 'KIG-AAAA-1111')).body;
  const auth = { authorization: `Bearer ${session}`, 'content-type': 'application/json' };
  const big = await fetch(`${a.base}/v1/mistral/chat/completions`, { method: 'POST', headers: auth, body: JSON.stringify({ model: 'mistral-small-latest', x: 'a'.repeat(1100 * 1024) }) });
  assert.equal(big.status, 413);
  const codes = [];
  for (let i = 0; i < 4; i++) codes.push((await fetch(`${a.base}/v1/mistral/models`, { headers: auth })).status);
  assert.deepEqual(codes, [200, 200, 429, 429]);
  a.close();
});

test('Transkription: Datei wird unverändert weitergereicht und pauschal berechnet', async () => {
  const a = await startApp();
  const { session } = (await a.session('tester', 'KIG-AAAA-1111')).body;
  const form = new FormData();
  form.append('model', 'voxtral-mini-latest');
  form.append('file', new Blob([Buffer.alloc(1024 * 1024, 1)]), 'a.m4a');
  seen.length = 0;
  const r = await fetch(`${a.base}/v1/mistral/audio/transcriptions`, { method: 'POST', headers: { authorization: `Bearer ${session}` }, body: form });
  assert.equal(r.status, 200);
  assert.equal((await r.json()).text, 'hallo welt');
  assert.ok(seen[0].type.startsWith('multipart/form-data; boundary='));
  assert.ok(seen[0].body.includes('voxtral-mini-latest'));
  await new Promise((r) => setTimeout(r, 30));
  const used = (await a.store.getUsage(entitlementId('t', 'KIG-AAAA-1111'), monthKey())).microUsd;
  assert.ok(used >= 25000 && used <= 26000, String(used));
  a.close();
});

test('Abo (Android/iOS): gültig → Plus-Sitzung mit Ablauf; ungültig → 403; Store-Ausfall → 503; Zwischenspeicher', async () => {
  const t0 = Date.parse('2027-01-15T10:00:00Z');
  let calls = 0;
  let mode = 'ok';
  const google = { verify: async () => { calls++; if (mode === 'down') throw new Error('timeout'); return mode === 'ok' ? { entitled: true, expiresAt: t0 + 3600_000 } : { entitled: false, expiresAt: 0, reason: 'expired' }; } };
  const apple = { verify: async (id) => ({ entitled: true, expiresAt: t0 + 30 * 86400_000, originalTransactionId: '1000' + (id.length > 0 ? '' : '') }) };
  const a = await startApp({ google, apple, clock: () => t0 });
  const ok = await a.session('android', 'kauf-token-1');
  assert.equal(ok.status, 200);
  assert.equal(ok.body.plan, 'plus');
  // Sitzung endet spätestens mit dem Abo (hier in 1 Stunde, nicht erst nach 12)
  assert.equal(ok.body.sessionExpiresAt, t0 + 3600_000);
  await a.session('android', 'kauf-token-1');
  assert.equal(calls, 1, 'zweite Anmeldung nutzt die gespeicherte Prüfung');
  mode = 'down';
  assert.equal((await a.session('android', 'kauf-token-1')).status, 200);
  assert.equal((await a.session('android', 'anderer-token')).status, 503);
  mode = 'no';
  assert.equal((await a.session('android', 'dritter-token')).status, 403);
  // iOS: zwei Transaktionen desselben Abos → dieselbe Kennung (ein Kontingent)
  const i1 = await a.session('ios', '2000000111');
  const i2 = await a.session('ios', '2000000222');
  assert.equal(verifySession(SECRET, i1.body.session, t0).sub, verifySession(SECRET, i2.body.session, t0).sub);
  a.close();
});

test('Google: Auswertung der Abo-Zustände', () => {
  const now = Date.parse('2027-01-15T00:00:00Z');
  const ids = new Set(['kigenc_plus_monthly']);
  const item = (expiryTime, productId = 'kigenc_plus_monthly') => ({ lineItems: [{ productId, expiryTime }] });
  assert.equal(interpretGoogle({ subscriptionState: 'SUBSCRIPTION_STATE_ACTIVE', ...item('2027-02-01T00:00:00Z') }, ids, now).entitled, true);
  assert.equal(interpretGoogle({ subscriptionState: 'SUBSCRIPTION_STATE_CANCELED', ...item('2027-02-01T00:00:00Z') }, ids, now).entitled, true);
  assert.equal(interpretGoogle({ subscriptionState: 'SUBSCRIPTION_STATE_IN_GRACE_PERIOD', ...item('2027-01-20T00:00:00Z') }, ids, now).entitled, true);
  assert.equal(interpretGoogle({ subscriptionState: 'SUBSCRIPTION_STATE_EXPIRED', ...item('2027-01-01T00:00:00Z') }, ids, now).entitled, false);
  assert.equal(interpretGoogle({ subscriptionState: 'SUBSCRIPTION_STATE_ON_HOLD', ...item('2027-02-01T00:00:00Z') }, ids, now).entitled, false);
  assert.equal(interpretGoogle({ subscriptionState: 'SUBSCRIPTION_STATE_PENDING', ...item('2027-02-01T00:00:00Z') }, ids, now).entitled, false);
  assert.equal(interpretGoogle({ subscriptionState: 'SUBSCRIPTION_STATE_ACTIVE', ...item('2027-02-01T00:00:00Z', 'anderes') }, ids, now).entitled, false);
  assert.equal(interpretGoogle({ subscriptionState: 'SUBSCRIPTION_STATE_ACTIVE', ...item('2027-01-01T00:00:00Z') }, ids, now).entitled, false);
});

test('Google: Anmeldung mit Dienstkonto und Abruf', async () => {
  const { privateKey, publicKey } = generateKeyPairSync('rsa', { modulusLength: 2048 });
  const requests = [];
  const fetchImpl = async (url, init = {}) => {
    requests.push({ url: String(url), init });
    if (String(url).includes('oauth2')) {
      const assertion = init.body.get('assertion');
      const [h, p, sig] = assertion.split('.');
      assert.ok(createVerify('RSA-SHA256').update(`${h}.${p}`).verify(publicKey, Buffer.from(sig, 'base64url')));
      assert.equal(JSON.parse(Buffer.from(p, 'base64url')).scope, 'https://www.googleapis.com/auth/androidpublisher');
      return new Response(JSON.stringify({ access_token: 'tok', expires_in: 3600 }), { status: 200 });
    }
    if (String(url).includes('unbekannt')) return new Response('{}', { status: 404 });
    return new Response(JSON.stringify({ subscriptionState: 'SUBSCRIPTION_STATE_ACTIVE', lineItems: [{ productId: 'kigenc_plus_monthly', expiryTime: '2099-01-01T00:00:00Z' }] }), { status: 200 });
  };
  const g = new GoogleVerifier({
    serviceAccountJson: JSON.stringify({ client_email: 'a@b.iam.gserviceaccount.com', private_key: privateKey.export({ type: 'pkcs8', format: 'pem' }) }),
    packageName: 'eu.kigenc.app', productIds: ['kigenc_plus_monthly'], fetchImpl,
  });
  assert.equal((await g.verify('abc')).entitled, true);
  assert.equal((await g.verify('unbekannt')).entitled, false);
  assert.equal(requests.filter((r) => r.url.includes('oauth2')).length, 1, 'Zugangstoken wird wiederverwendet');
  assert.ok(requests[1].url.endsWith('/applications/eu.kigenc.app/purchases/subscriptionsv2/tokens/abc'));
  assert.equal(requests[1].init.headers.authorization, 'Bearer tok');
  assert.equal(new GoogleVerifier({ serviceAccountJson: '', packageName: 'x', productIds: [] }).configured, false);
});

test('Apple: signierte Anmeldung, Auswertung, Testumgebung als Ausweichweg', async () => {
  const { privateKey, publicKey } = generateKeyPairSync('ec', { namedCurve: 'P-256' });
  const now = Date.parse('2027-01-15T00:00:00Z');
  const jws = (payload) => `x.${Buffer.from(JSON.stringify(payload)).toString('base64url')}.y`;
  const status = (state, expiresDate, productId = 'kigenc_plus_monthly') => ({
    bundleId: 'eu.kigenc.app',
    data: [{ lastTransactions: [{ status: state, originalTransactionId: '1000', signedTransactionInfo: jws({ productId, expiresDate }) }] }],
  });
  const ids = new Set(['kigenc_plus_monthly']);
  assert.deepEqual(interpretApple(status(1, now + 1000), ids, 'eu.kigenc.app', now), { entitled: true, expiresAt: now + 1000, originalTransactionId: '1000' });
  assert.equal(interpretApple(status(4, now + 1000), ids, 'eu.kigenc.app', now).entitled, true);
  assert.equal(interpretApple(status(2, now - 1000), ids, 'eu.kigenc.app', now).entitled, false);
  assert.equal(interpretApple(status(5, now + 1000), ids, 'eu.kigenc.app', now).entitled, false);
  assert.equal(interpretApple(status(1, now + 1000, 'anderes'), ids, 'eu.kigenc.app', now).entitled, false);
  assert.equal(interpretApple({ ...status(1, now + 1000), bundleId: 'fremd' }, ids, 'eu.kigenc.app', now).entitled, false);

  const urls = [];
  const fetchImpl = async (url, init) => {
    urls.push(String(url));
    const [h, p, sig] = init.headers.authorization.slice(7).split('.');
    assert.ok(createVerify('SHA256').update(`${h}.${p}`).verify({ key: publicKey, dsaEncoding: 'ieee-p1363' }, Buffer.from(sig, 'base64url')));
    const claims = JSON.parse(Buffer.from(p, 'base64url'));
    assert.equal(claims.aud, 'appstoreconnect-v1');
    assert.equal(claims.bid, 'eu.kigenc.app');
    assert.ok(claims.exp - claims.iat <= 3600);
    assert.equal(JSON.parse(Buffer.from(h, 'base64url')).kid, 'KEY123');
    if (String(url).includes('storekit.apple.com')) return new Response(JSON.stringify({ errorCode: 4040010 }), { status: 404 });
    return new Response(JSON.stringify(status(1, now + 5000)), { status: 200 });
  };
  const a = new AppleVerifier({
    issuerId: 'iss', keyId: 'KEY123', privateKey: privateKey.export({ type: 'pkcs8', format: 'pem' }),
    bundleId: 'eu.kigenc.app', productIds: ['kigenc_plus_monthly'], fetchImpl, now: () => now,
  });
  const r = await a.verify('2000000123');
  assert.equal(r.entitled, true);
  assert.deepEqual(urls, ['https://api.storekit.apple.com/inApps/v1/subscriptions/2000000123', 'https://api.storekit-sandbox.apple.com/inApps/v1/subscriptions/2000000123']);
  assert.equal((await a.verify('nicht-numerisch')).entitled, false);
});

test('Modell-Freigabe: alle Modellfamilien der App, fremde Namen nicht', async () => {
  const { modelAllowed, DEFAULT_ALLOWED_MODELS, loadConfig } = await import('../src/config.js');
  for (const m of ['mistral-small-latest', 'mistral-medium-latest', 'mistral-large-latest', 'codestral-latest',
    'devstral-small-latest', 'devstral-medium-latest', 'magistral-medium-latest', 'voxtral-mini-latest']) {
    assert.ok(modelAllowed(DEFAULT_ALLOWED_MODELS, m), m);
  }
  assert.equal(modelAllowed(DEFAULT_ALLOWED_MODELS, 'teures-modell'), false);
  assert.equal(modelAllowed(DEFAULT_ALLOWED_MODELS, ''), false);
  const strict = loadConfig({ ALLOWED_MODELS: 'mistral-small-latest' }).allowedModels;
  assert.ok(modelAllowed(strict, 'mistral-small-latest'));
  assert.equal(modelAllowed(strict, 'mistral-small-2506'), false);
});

// ---------- Gratis-Stufe ----------

const FREE_ID = '0123456789abcdef0123456789abcdef';
const IN_FEBRUARY = Date.parse('2027-02-10T12:00:00Z');

async function freeApp({ env, at = IN_FEBRUARY } = {}) {
  const clock = { t: at };
  const app = await startApp({ env, clock: () => clock.t });
  const login = async (id = FREE_ID) => (await app.session('free', id)).body.session;
  const chat = (session, body = { model: 'mistral-medium-latest', stream: true, messages: [] }, path = '/chat/completions') =>
    fetch(`${app.base}/v1/mistral${path}`, { method: 'POST', headers: { authorization: `Bearer ${session}`, 'content-type': 'application/json' }, body: JSON.stringify(body) });
  return { ...app, clock, login, chat };
}

test('Gratis: vor dem Starttag und bei 0 Anfragen geschlossen, falsche Kennung abgelehnt', async () => {
  const early = await freeApp({ at: Date.parse('2027-01-31T22:59:00Z') });
  assert.equal((await early.session('free', FREE_ID)).body.code, 'free_closed');
  early.clock.t = Date.parse('2027-01-31T23:00:00Z'); // Mitternacht in Deutschland
  assert.equal((await early.session('free', FREE_ID)).status, 200);
  assert.equal((await early.session('free', 'kurz')).status, 400);
  early.close();
  const off = await freeApp({ env: { FREE_DAILY_REQUESTS: '0' } });
  assert.equal((await off.session('free', FREE_ID)).body.code, 'free_closed');
  off.close();
});

test('Gratis: 10 Anfragen am Tag, immer Mistral Small mit begrenzter Länge, am nächsten Tag wieder frei', async () => {
  const app = await freeApp();
  let s = await app.login();
  for (let i = 0; i < 10; i++) {
    const r = await app.chat(s, { model: 'mistral-large-latest', stream: true, max_tokens: 50000, n: 5, messages: [] });
    assert.equal(r.status, 200);
    await r.text();
  }
  const sent = JSON.parse(seen.at(-1).body);
  assert.equal(sent.model, 'mistral-small-latest');
  assert.equal(sent.max_tokens, 2000);
  assert.equal(sent.n, 1);
  const eleventh = await app.chat(s);
  assert.equal(eleventh.status, 402);
  assert.equal((await eleventh.json()).code, 'free_limit');
  const usage = await (await fetch(`${app.base}/v1/usage`, { headers: { authorization: `Bearer ${s}` } })).json();
  assert.equal(usage.plan, 'free');
  assert.equal(usage.usage.remaining, 0);
  // Ein anderes Gerät ist nicht betroffen
  assert.equal((await app.chat(await app.login('f'.repeat(32)))).status, 200);
  app.clock.t += 24 * 3600_000;
  s = await app.login();
  assert.equal((await app.chat(s)).status, 200);
  app.close();
});

test('Gratis: gleichzeitige Anfragen überschreiten das Limit nicht', async () => {
  const app = await freeApp({ env: { FREE_DAILY_REQUESTS: '3' } });
  const s = await app.login();
  const codes = (await Promise.all(Array.from({ length: 8 }, () => app.chat(s)))).map((r) => r.status);
  assert.equal(codes.filter((c) => c === 200).length, 3);
  app.close();
});

test('Gratis: Fehler bei Mistral zählen nicht, teure Funktionen sind gesperrt', async () => {
  const app = await freeApp({ env: { FREE_DAILY_REQUESTS: '1' } });
  const s = await app.login();
  assert.equal((await app.chat(s, { model: 'x', messages: ['kaputt'] })).status, 401);
  const search = await app.chat(s, { model: 'x' }, '/conversations');
  assert.equal(search.status, 403);
  assert.equal((await search.json()).code, 'plus_only');
  const audio = await fetch(`${app.base}/v1/mistral/audio/transcriptions`, { method: 'POST', headers: { authorization: `Bearer ${s}` }, body: 'x' });
  assert.equal(audio.status, 403);
  const text = await fetch(`${app.base}/v1/mistral/chat/completions`, { method: 'POST', headers: { authorization: `Bearer ${s}`, 'content-type': 'text/plain' }, body: '{"model":"mistral-large-latest"}' });
  assert.equal(text.status, 400);
  assert.equal((await app.chat(s)).status, 200);
  app.close();
});

test('Gratis: Gesamtgrenze stoppt alle Gratis-Nutzer, aber nicht die Abos', async () => {
  const app = await freeApp({ env: { FREE_TOTAL_USD: '0.2' } });
  const s = await app.login();
  await (await app.chat(s, { model: 'x', messages: [] })).text(); // kostet laut Nachbau 0,30 $
  await new Promise((r) => setTimeout(r, 50));
  const r = await app.chat(await app.login('e'.repeat(32)));
  assert.equal(r.status, 402);
  assert.equal((await r.json()).code, 'free_pool');
  const tester = (await app.session('tester', 'KIG-AAAA-1111')).body.session;
  assert.equal((await app.chat(tester)).status, 200);
  app.close();
});
