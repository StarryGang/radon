import { randomUUID } from "node:crypto";
import { pool } from "../db/pool.js";

export class LogService {
  async write(
    userId: string | null,
    hwidHash: string,
    ipHash: string,
    action: "LOGIN" | "FAIL" | "ALERT" | "HWID_RESET",
    result: string,
    reason: string,
    ipPrefixHash?: string | null
  ): Promise<{ logged: boolean }> {
    await pool.query(
      `INSERT INTO auth_logs (
        id, user_id, hwid_hash, ip_hash, ip_prefix_hash, action, result, reason, timestamp
      ) VALUES ($1, $2, $3, $4, $5, $6, $7, $8, NOW())`,
      [randomUUID(), userId, hwidHash, ipHash, ipPrefixHash ?? null, action, result, reason]
    );
    return { logged: true };
  }

  async getLogsForDiscordId(discordId: string, page = 1, pageSize = 25): Promise<{ rows: Record<string, unknown>[]; total: number }> {
    const offset = (page - 1) * pageSize;
    const rows = await pool.query(
      `SELECT al.*
       FROM auth_logs al
       JOIN users u ON u.id = al.user_id
       WHERE u.discord_id = $1
       ORDER BY al.timestamp DESC
       LIMIT $2 OFFSET $3`,
      [discordId, pageSize, offset]
    );
    const total = await pool.query(
      `SELECT COUNT(*)::int AS total
       FROM auth_logs al
       JOIN users u ON u.id = al.user_id
       WHERE u.discord_id = $1`,
      [discordId]
    );
    return { rows: rows.rows, total: total.rows[0].total as number };
  }

  async recentAlerts(limit: number): Promise<Record<string, unknown>[]> {
    const result = await pool.query(
      `SELECT * FROM auth_logs
       WHERE action = 'ALERT' OR result IN ('INVALID_KEY', 'ALREADY_REDEEMED', 'BANNED')
       ORDER BY timestamp DESC
       LIMIT $1`,
      [limit]
    );
    return result.rows;
  }

  async countRecentFailuresByHwid(hwidHash: string, minutes = 10): Promise<number> {
    const result = await pool.query(
      `SELECT COUNT(*)::int AS total
       FROM auth_logs
       WHERE hwid_hash = $1
         AND action = 'FAIL'
         AND timestamp >= NOW() - ($2::text || ' minutes')::interval`,
      [hwidHash, minutes]
    );
    return result.rows[0].total as number;
  }
}
