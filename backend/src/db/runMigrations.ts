import fs from "node:fs/promises";
import path from "node:path";
import { pool } from "./pool.js";
import { logger } from "../utils/logger.js";

async function run(): Promise<void> {
  const client = await pool.connect();
  try {
    const migrationsDir = path.resolve(process.cwd(), "migrations");
    const files = (await fs.readdir(migrationsDir))
      .filter((file) => file.endsWith(".sql"))
      .sort();

    await client.query(`
      CREATE TABLE IF NOT EXISTS schema_migrations (
        id TEXT PRIMARY KEY,
        applied_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
      )
    `);

    for (const file of files) {
      const alreadyApplied = await client.query("SELECT 1 FROM schema_migrations WHERE id = $1", [file]);
      if (alreadyApplied.rowCount) {
        continue;
      }

      const sql = await fs.readFile(path.join(migrationsDir, file), "utf8");
      await client.query("BEGIN");
      await client.query(sql);
      await client.query("INSERT INTO schema_migrations (id) VALUES ($1)", [file]);
      await client.query("COMMIT");
      logger.info(`Applied migration ${file}`);
    }
  } catch (error) {
    await client.query("ROLLBACK");
    throw error;
  } finally {
    client.release();
    await pool.end();
  }
}

run().catch((error) => {
  logger.error(`Migration failure: ${error instanceof Error ? error.stack ?? error.message : String(error)}`);
  process.exit(1);
});
