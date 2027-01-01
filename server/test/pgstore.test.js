// Prüft den PostgreSQL-Speicher. Läuft nur, wenn TEST_DATABASE_URL gesetzt ist (in GitHub Actions mit Test-Datenbank).
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { PgStore } from '../src/store.js';

test('PgStore: Abo-Status und Monatsverbrauch', { skip: !process.env.TEST_DATABASE_URL && 'TEST_DATABASE_URL nicht gesetzt' }, async () => {
  const { default: pg } = await import('pg');
  const store = new PgStore(new pg.Pool({ connectionString: process.env.TEST_DATABASE_URL }));
  await store.init();
  await store.init(); // zweimal: Tabellen anlegen darf nicht scheitern, wenn es sie schon gibt
  const id = `t:test-${Date.now()}`;
  assert.equal(await store.getEntitlement(id), null);
  await store.putEntitlement({ id, plan: 'plus', platform: 'android', expiresAt: 2_000_000_000_000, checkedAt: 1_900_000_000_000 });
  await store.putEntitlement({ id, plan: 'plus', platform: 'android', expiresAt: 2_100_000_000_000, checkedAt: 1_950_000_000_000 });
  assert.deepEqual(await store.getEntitlement(id), { id, plan: 'plus', platform: 'android', expiresAt: 2_100_000_000_000, checkedAt: 1_950_000_000_000 });
  assert.deepEqual(await store.getUsage(id, '2027-01'), { microUsd: 0, requests: 0 });
  await Promise.all([store.addUsage(id, '2027-01', 450), store.addUsage(id, '2027-01', 5250), store.addUsage(id, '2027-02', 10.6)]);
  assert.deepEqual(await store.getUsage(id, '2027-01'), { microUsd: 5700, requests: 2 });
  assert.deepEqual(await store.getUsage(id, '2027-02'), { microUsd: 11, requests: 1 });
  // Gratis-Stufe: auch gleichzeitig nie mehr als das Limit
  const taken = await Promise.all(Array.from({ length: 6 }, () => store.takeFree(id, '2027-02-10', 4)));
  assert.equal(taken.filter(Boolean).length, 4);
  await store.returnFree(id, '2027-02-10');
  assert.equal(await store.getFree(id, '2027-02-10'), 3);
  await store.purgeFree('2027-02-11');
  assert.equal(await store.getFree(id, '2027-02-10'), 0);
  await store.close();
});
