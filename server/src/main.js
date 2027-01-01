// Start des Servers (Scaleway Serverless Container: lauscht auf $PORT).
import { createServer } from 'node:http';
import { loadConfig, configProblems } from './config.js';
import { MemoryStore, PgStore } from './store.js';
import { GoogleVerifier } from './google.js';
import { AppleVerifier } from './apple.js';
import { createApp } from './app.js';

const config = loadConfig();
const problems = configProblems(config);
if (problems.length) {
  console.error('Der Server kann nicht starten:\n- ' + problems.join('\n- '));
  process.exit(1);
}

let store;
if (config.databaseUrl) {
  const { default: pg } = await import('pg');
  store = new PgStore(new pg.Pool({ connectionString: config.databaseUrl, max: 5 }));
} else {
  console.warn('Hinweis: keine DATABASE_URL – Verbrauch wird nur im Arbeitsspeicher gezählt (nur zum Ausprobieren).');
  store = new MemoryStore();
}
await store.init();

const google = new GoogleVerifier({ serviceAccountJson: config.googleServiceAccount, packageName: config.androidPackage, productIds: config.productIds });
const apple = new AppleVerifier({
  issuerId: config.appleIssuerId, keyId: config.appleKeyId, privateKey: config.applePrivateKey,
  bundleId: config.appleBundleId, productIds: config.productIds,
});
// Protokoll ohne Inhalte: nur Art, gekürzte Kennung, Status und Kosten
const log = (event, data) => console.log(JSON.stringify({ t: new Date().toISOString(), event, ...data }));

const server = createServer(createApp({ config, store, google, apple, log }));
server.requestTimeout = 0; // lange, gestreamte Antworten zulassen
server.listen(config.port, () => {
  log('start', { port: config.port, google: google.configured, apple: apple.configured, testers: config.testerCodes.length, freeDaily: config.freeDailyRequests, freeFrom: config.freeFrom, database: Boolean(config.databaseUrl) });
});

for (const signal of ['SIGTERM', 'SIGINT']) {
  process.on(signal, () => server.close(() => store.close().finally(() => process.exit(0))));
}
