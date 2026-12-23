// Speicher für Abo-Status und Monatsverbrauch. Zwei Ausführungen mit gleicher Schnittstelle:
// MemoryStore (Tests, lokales Ausprobieren) und PgStore (PostgreSQL, z. B. Scaleway Serverless SQL Database).

export function monthKey(date = new Date()) {
  return date.toISOString().slice(0, 7); // z. B. 2027-01 (UTC)
}

export class MemoryStore {
  constructor() {
    this.entitlements = new Map();
    this.usage = new Map();
  }
  async init() {}
  async getEntitlement(id) {
    return this.entitlements.get(id) ?? null;
  }
  async putEntitlement(e) {
    this.entitlements.set(e.id, { ...e });
  }
  async getUsage(id, month) {
    return this.usage.get(`${id}|${month}`) ?? { microUsd: 0, requests: 0 };
  }
  async addUsage(id, month, microUsd) {
    const key = `${id}|${month}`;
    const u = this.usage.get(key) ?? { microUsd: 0, requests: 0 };
    this.usage.set(key, { microUsd: u.microUsd + Math.max(0, Math.round(microUsd)), requests: u.requests + 1 });
  }
  async close() {}
}

export class PgStore {
  /** @param pool ein pg.Pool (oder etwas mit gleicher query-Methode) */
  constructor(pool) {
    this.pool = pool;
  }
  async init() {
    await this.pool.query(`
      CREATE TABLE IF NOT EXISTS entitlements (
        id TEXT PRIMARY KEY,
        plan TEXT NOT NULL,
        platform TEXT NOT NULL,
        expires_at TIMESTAMPTZ NOT NULL,
        checked_at TIMESTAMPTZ NOT NULL
      )`);
    await this.pool.query(`
      CREATE TABLE IF NOT EXISTS usage (
        entitlement_id TEXT NOT NULL,
        month CHAR(7) NOT NULL,
        micro_usd BIGINT NOT NULL DEFAULT 0,
        requests INTEGER NOT NULL DEFAULT 0,
        PRIMARY KEY (entitlement_id, month)
      )`);
  }
  async getEntitlement(id) {
    const r = await this.pool.query('SELECT id, plan, platform, expires_at, checked_at FROM entitlements WHERE id = $1', [id]);
    if (!r.rows.length) return null;
    const row = r.rows[0];
    return { id: row.id, plan: row.plan, platform: row.platform, expiresAt: new Date(row.expires_at).getTime(), checkedAt: new Date(row.checked_at).getTime() };
  }
  async putEntitlement(e) {
    await this.pool.query(
      `INSERT INTO entitlements (id, plan, platform, expires_at, checked_at) VALUES ($1, $2, $3, $4, $5)
       ON CONFLICT (id) DO UPDATE SET plan = EXCLUDED.plan, platform = EXCLUDED.platform,
         expires_at = EXCLUDED.expires_at, checked_at = EXCLUDED.checked_at`,
      [e.id, e.plan, e.platform, new Date(e.expiresAt), new Date(e.checkedAt)],
    );
  }
  async getUsage(id, month) {
    const r = await this.pool.query('SELECT micro_usd, requests FROM usage WHERE entitlement_id = $1 AND month = $2', [id, month]);
    if (!r.rows.length) return { microUsd: 0, requests: 0 };
    return { microUsd: Number(r.rows[0].micro_usd), requests: Number(r.rows[0].requests) };
  }
  async addUsage(id, month, microUsd) {
    await this.pool.query(
      `INSERT INTO usage (entitlement_id, month, micro_usd, requests) VALUES ($1, $2, $3, 1)
       ON CONFLICT (entitlement_id, month) DO UPDATE SET micro_usd = usage.micro_usd + EXCLUDED.micro_usd, requests = usage.requests + 1`,
      [id, month, Math.max(0, Math.round(microUsd))],
    );
  }
  async close() {
    await this.pool.end();
  }
}
