import { randomUUID } from "node:crypto";
import { pool } from "../db/pool.js";
import type { KeyResult, KeyType, Rank } from "../models/contracts.js";
import { generateLicenseKey, hashLicenseKey, normalizeLicenseKey } from "../utils/crypto.js";
import { decryptLicenseKey, encryptLicenseKey } from "../utils/keyVault.js";

export interface LicenseKeyRecord {
  id: string;
  key_hash: string;
  key_ciphertext: string | null;
  rank: Rank;
  key_type: KeyType;
  duration_days: number | null;
  created_by_discord_id: string;
  created_at: Date;
  activated_at: Date | null;
  activated_by_user_id: string | null;
  assigned_discord_id: string | null;
  assigned_username: string | null;
  is_used: boolean;
  is_revoked: boolean;
}

export interface LicenseKeyAdminView extends LicenseKeyRecord {
  plain_key: string | null;
}

export class KeyService {
  async generateKeys(
    rank: Rank,
    keyType: KeyType,
    durationDays: number | null,
    quantity: number,
    createdByDiscordId: string
  ): Promise<KeyResult> {
    const keys: string[] = [];
    const resolvedDurationDays = keyType === "LIFETIME" ? null : (durationDays ?? 30);

    for (let index = 0; index < quantity; index += 1) {
      const plainKey = generateLicenseKey();
      keys.push(plainKey);

      await pool.query(
        `INSERT INTO license_keys (
          id, key_hash, key_ciphertext, rank, key_type, duration_days, created_by_discord_id, created_at, is_used, is_revoked
        ) VALUES ($1, $2, $3, $4, $5, $6, $7, NOW(), FALSE, FALSE)`,
        [randomUUID(), hashLicenseKey(plainKey), encryptLicenseKey(plainKey), rank, keyType, resolvedDurationDays, createdByDiscordId]
      );
    }

    return {
      keys,
      rank,
      keyType,
      durationDays: resolvedDurationDays,
      generatedByDiscordId: createdByDiscordId
    };
  }

  async getByPlainKey(plainKey: string): Promise<LicenseKeyRecord | null> {
    const result = await pool.query("SELECT * FROM license_keys WHERE key_hash = $1 LIMIT 1", [hashLicenseKey(plainKey)]);
    return result.rowCount ? (result.rows[0] as LicenseKeyRecord) : null;
  }

  async getByHash(keyHash: string): Promise<LicenseKeyRecord | null> {
    const result = await pool.query("SELECT * FROM license_keys WHERE key_hash = $1 LIMIT 1", [keyHash]);
    return result.rowCount ? (result.rows[0] as LicenseKeyRecord) : null;
  }

  async assignKey(plainKey: string, discordId: string, username: string): Promise<LicenseKeyRecord | null> {
    const result = await pool.query(
      `UPDATE license_keys
       SET assigned_discord_id = $2,
           assigned_username = $3
       WHERE key_hash = $1
       RETURNING *`,
      [hashLicenseKey(plainKey), discordId, username]
    );
    return result.rowCount ? (result.rows[0] as LicenseKeyRecord) : null;
  }

  async markActivated(keyHash: string, userId: string): Promise<LicenseKeyRecord | null> {
    const result = await pool.query(
      `UPDATE license_keys
       SET is_used = TRUE,
           activated_at = NOW(),
           activated_by_user_id = $2
       WHERE key_hash = $1
       RETURNING *`,
      [keyHash, userId]
    );
    return result.rowCount ? (result.rows[0] as LicenseKeyRecord) : null;
  }

  async revokeKey(plainKey: string): Promise<LicenseKeyRecord | null> {
    const result = await pool.query(
      `UPDATE license_keys
       SET is_revoked = TRUE
       WHERE key_hash = $1
       RETURNING *`,
      [hashLicenseKey(plainKey)]
    );
    return result.rowCount ? (result.rows[0] as LicenseKeyRecord) : null;
  }

  async revokeByUser(discordId: string): Promise<{ revoked: number }> {
    const result = await pool.query(
      `UPDATE license_keys
       SET is_revoked = TRUE
       WHERE assigned_discord_id = $1 OR activated_by_user_id = (SELECT id FROM users WHERE discord_id = $1 LIMIT 1)`,
      [discordId]
    );
    return { revoked: result.rowCount ?? 0 };
  }

  async listKeys(filters: {
    rank?: Rank | null;
    status?: "unused" | "used" | "revoked" | null;
    keyType?: KeyType | null;
    limit?: number;
  }): Promise<LicenseKeyRecord[]> {
    const clauses: string[] = [];
    const values: unknown[] = [];

    if (filters.rank) {
      values.push(filters.rank);
      clauses.push(`rank = $${values.length}`);
    }

    if (filters.keyType) {
      values.push(filters.keyType);
      clauses.push(`key_type = $${values.length}`);
    }

    if (filters.status === "unused") {
      clauses.push("is_used = FALSE");
      clauses.push("is_revoked = FALSE");
    } else if (filters.status === "used") {
      clauses.push("is_used = TRUE");
    } else if (filters.status === "revoked") {
      clauses.push("is_revoked = TRUE");
    }

    const limit = filters.limit ?? 50;
    values.push(limit);

    const whereSql = clauses.length ? `WHERE ${clauses.join(" AND ")}` : "";
    const query = `
      SELECT * FROM license_keys
      ${whereSql}
      ORDER BY created_at DESC
      LIMIT $${values.length}
    `;

    const result = await pool.query(query, values);
    return result.rows as LicenseKeyRecord[];
  }

  async lookupKey(plainKey: string): Promise<LicenseKeyRecord | null> {
    return this.getByPlainKey(normalizeLicenseKey(plainKey));
  }

  toAdminView(record: LicenseKeyRecord): LicenseKeyAdminView {
    return {
      ...record,
      plain_key: decryptLicenseKey(record.key_ciphertext)
    };
  }
}
