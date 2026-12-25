import { createHash } from 'node:crypto';
import { readdirSync, readFileSync } from 'node:fs';
import { join } from 'node:path';

export type Row = Record<string, any>;
export type Query = <T extends Row = Row>(sql: string, values?: unknown[]) => Promise<T[]>;

export interface Db {
  /** One transaction. With an account, only what belongs to it can be seen or written. */
  run<T>(account: string | null, work: (query: Query) => Promise<T>): Promise<T>;
  close(): Promise<void>;
}

interface Connection {
  transaction<T>(work: (query: Query) => Promise<T>): Promise<T>;
  script(sql: string): Promise<void>;
  close(): Promise<void>;
}

/** A real Postgres by its address, or "memory" for a base that lives as long as the program. */
export async function open(url: string): Promise<Db> {
  const connection = url === 'memory' ? await memory() : await postgres(url);
  await migrate(connection);
  return {
    run: (account, work) =>
      connection.transaction(async (query) => {
        if (account) {
          await query(`select set_config('cadro.account', $1, true)`, [account]);
          await query('set local role cadro_person');
        }
        return work(query);
      }),
    close: () => connection.close(),
  };
}

async function postgres(url: string): Promise<Connection> {
  const { default: pg } = await import('pg');
  // The base falls asleep: connections do not hold it awake.
  const pool = new pg.Pool({ connectionString: url, max: 5, idleTimeoutMillis: 10_000, connectionTimeoutMillis: 15_000 });
  pool.on('error', (error) => console.error('database connection lost', error.message));
  return {
    async transaction(work) {
      const client = await pool.connect();
      try {
        await client.query('begin');
        const done = await work(async (sql, values) => (await client.query(sql, values)).rows);
        await client.query('commit');
        return done;
      } catch (error) {
        await client.query('rollback').catch(() => {});
        throw error;
      } finally {
        client.release();
      }
    },
    async script(sql) {
      await pool.query(sql);
    },
    close: () => pool.end(),
  };
}

async function memory(): Promise<Connection> {
  const { PGlite } = await import('@electric-sql/pglite');
  const base = await PGlite.create();
  return {
    transaction: (work) => base.transaction((tx) => work(async (sql, values) => (await tx.query(sql, values)).rows as any)),
    async script(sql) {
      await base.exec(sql);
    },
    close: () => base.close(),
  };
}

/** Each file once, in order. A file changed after it was applied stops the program. */
async function migrate(connection: Connection) {
  const folder = join(import.meta.dirname, '../migrations');
  await connection.script('create table if not exists migrations (name text primary key, checksum text not null, at timestamptz not null default now())');
  for (const name of readdirSync(folder).sort()) {
    const sql = readFileSync(join(folder, name), 'utf8').replace(/\r\n/g, '\n');
    const checksum = createHash('sha256').update(sql).digest('hex');
    const known = await connection.transaction((query) => query('select checksum from migrations where name = $1', [name]));
    if (known[0] && known[0].checksum !== checksum) throw new Error(`migration ${name} was changed after it was applied`);
    if (!known[0]) await connection.script(`begin; ${sql}; insert into migrations (name, checksum) values ('${name}', '${checksum}'); commit;`);
  }
}
