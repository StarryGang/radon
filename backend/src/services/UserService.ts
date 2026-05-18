import { randomUUID } from "node:crypto";
import { pool } from "../db/pool.js";
import type { AuthenticatedUserRecord, KeyType, Rank, SystemStats, UserData } from "../models/contracts.js";

interface CreateAssignedUserInput {
  discordId: string;
  discordTag: string;
  username: string;
  rank: Rank;
  keyType: KeyType;
  expiry: Date | null;
  licenseKeyHash: string | null;
}

interface ActivationInput {
  userId?: string;
  discordId?: string | null;
  username: string;
  rank: Rank;
  keyType: KeyType;
  expiry: Date | null;
  licenseKeyHash: string | null;
  hwidHash: string;
  hwidPrefix: string;
  ipHash: string;
  ipPrefixHash: string;
}

function featuresForRank(rank: Rank): string[] {
  switch (rank) {
    case "OWNER":
      return ["all-modules", "lifetime-badge", "staff-tools", "beta-ui"];
    case "ADMIN":
      return ["staff-tools", "beta-ui", "premium-modules"];
    case "PREMIUM":
      return ["premium-modules", "blue-themes", "beta-ui"];
    default:
      return ["core-modules"];
  }
}

function mapRecord(row: Record<string, unknown>): AuthenticatedUserRecord {
  return row as unknown as AuthenticatedUserRecord;
}

function toEpochMillis(value: Date | null): number | null {
  return value ? value.getTime() : null;
}

export class UserService {
  async getByDiscordId(discordId: string): Promise<AuthenticatedUserRecord | null> {
    const result = await pool.query("SELECT * FROM users WHERE discord_id = $1 LIMIT 1", [discordId]);
    return result.rowCount ? mapRecord(result.rows[0]) : null;
  }

  async getById(userId: string): Promise<AuthenticatedUserRecord | null> {
    const result = await pool.query("SELECT * FROM users WHERE id = $1 LIMIT 1", [userId]);
    return result.rowCount ? mapRecord(result.rows[0]) : null;
  }

  async getByLicenseKeyHash(licenseKeyHash: string): Promise<AuthenticatedUserRecord | null> {
    const result = await pool.query("SELECT * FROM users WHERE license_key = $1 LIMIT 1", [licenseKeyHash]);
    return result.rowCount ? mapRecord(result.rows[0]) : null;
  }

  async listByLicenseKeyHash(licenseKeyHash: string): Promise<AuthenticatedUserRecord[]> {
    const result = await pool.query(
      `SELECT *
       FROM users
       WHERE license_key = $1
       ORDER BY last_login DESC NULLS LAST, created_at DESC`,
      [licenseKeyHash]
    );
    return result.rows.map(mapRecord);
  }

  async getByHwidHash(hwidHash: string): Promise<AuthenticatedUserRecord | null> {
    const result = await pool.query("SELECT * FROM users WHERE hwid = $1 LIMIT 1", [hwidHash]);
    return result.rowCount ? mapRecord(result.rows[0]) : null;
  }

  async createAssignedUser(input: CreateAssignedUserInput): Promise<AuthenticatedUserRecord> {
    const existing = await this.getByDiscordId(input.discordId);
    if (existing) {
      const updated = await pool.query(
        `UPDATE users
         SET username = $2,
             discord_tag = $3,
             rank = $4,
             key_type = $5,
             expiry = $6,
             license_key = COALESCE($7, license_key),
             features = $8
         WHERE discord_id = $1
         RETURNING *`,
        [
          input.discordId,
          input.username,
          input.discordTag,
          input.rank,
          input.keyType,
          input.expiry,
          input.licenseKeyHash,
          featuresForRank(input.rank)
        ]
      );
      return mapRecord(updated.rows[0]);
    }

    const inserted = await pool.query(
      `INSERT INTO users (
        id, username, discord_id, discord_tag, license_key, rank, key_type, expiry, features, notes
      ) VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10)
      RETURNING *`,
      [
        randomUUID(),
        input.username,
        input.discordId,
        input.discordTag,
        input.licenseKeyHash,
        input.rank,
        input.keyType,
        input.expiry,
        featuresForRank(input.rank),
        []
      ]
    );

    return mapRecord(inserted.rows[0]);
  }

  async attachDiscordIdentity(input: {
    userId: string;
    discordId: string;
    discordTag: string;
    username: string;
    rank: Rank;
    keyType: KeyType;
    licenseKeyHash: string;
  }): Promise<AuthenticatedUserRecord> {
    const result = await pool.query(
      `UPDATE users
       SET discord_id = $2,
           discord_tag = $3,
           username = $4,
           rank = $5,
           key_type = $6,
           license_key = $7,
           features = $8
       WHERE id = $1
       RETURNING *`,
      [
        input.userId,
        input.discordId,
        input.discordTag,
        input.username,
        input.rank,
        input.keyType,
        input.licenseKeyHash,
        featuresForRank(input.rank)
      ]
    );
    return mapRecord(result.rows[0]);
  }

  async createOrActivateUser(input: ActivationInput): Promise<AuthenticatedUserRecord> {
    if (input.userId) {
      const updated = await pool.query(
        `UPDATE users
         SET username = $2,
             rank = $3,
             key_type = $4,
             expiry = $5,
             license_key = $6,
             hwid = $7,
             hwid_prefix = $8,
             hwid_bound_at = COALESCE(hwid_bound_at, NOW()),
             ip_last = $9,
             ip_last_prefix_hash = $10,
             last_login = NOW(),
             login_count = login_count + 1,
             features = $11
         WHERE id = $1
         RETURNING *`,
        [
          input.userId,
          input.username,
          input.rank,
          input.keyType,
          input.expiry,
          input.licenseKeyHash,
          input.hwidHash,
          input.hwidPrefix,
          input.ipHash,
          input.ipPrefixHash,
          featuresForRank(input.rank)
        ]
      );
      return mapRecord(updated.rows[0]);
    }

    const inserted = await pool.query(
      `INSERT INTO users (
        id, username, discord_id, license_key, hwid, hwid_prefix, rank, key_type, expiry,
        created_at, last_login, login_count, features, notes, ip_last, ip_last_prefix_hash, hwid_bound_at
      ) VALUES (
        $1, $2, $3, $4, $5, $6, $7, $8, $9, NOW(), NOW(), 1, $10, $11, $12, $13, NOW()
      )
      RETURNING *`,
      [
        randomUUID(),
        input.username,
        input.discordId ?? null,
        input.licenseKeyHash,
        input.hwidHash,
        input.hwidPrefix,
        input.rank,
        input.keyType,
        input.expiry,
        featuresForRank(input.rank),
        [],
        input.ipHash,
        input.ipPrefixHash
      ]
    );

    return mapRecord(inserted.rows[0]);
  }

  async updateLoginMetadata(userId: string, hwidHash: string, hwidPrefix: string, ipHash: string, ipPrefixHash: string): Promise<AuthenticatedUserRecord> {
    const result = await pool.query(
      `UPDATE users
       SET hwid = COALESCE(hwid, $2),
           hwid_prefix = COALESCE(hwid_prefix, $3),
           hwid_bound_at = COALESCE(hwid_bound_at, NOW()),
           ip_last = $4,
           ip_last_prefix_hash = $5,
           last_login = NOW(),
           login_count = login_count + 1
       WHERE id = $1
       RETURNING *`,
      [userId, hwidHash, hwidPrefix, ipHash, ipPrefixHash]
    );
    return mapRecord(result.rows[0]);
  }

  async rebindHardware(userId: string, hwidHash: string, hwidPrefix: string, ipHash: string, ipPrefixHash: string): Promise<AuthenticatedUserRecord> {
    const result = await pool.query(
      `UPDATE users
       SET hwid = $2,
           hwid_prefix = $3,
           hwid_bound_at = NOW(),
           ip_last = $4,
           ip_last_prefix_hash = $5,
           last_login = NOW(),
           login_count = login_count + 1
       WHERE id = $1
       RETURNING *`,
      [userId, hwidHash, hwidPrefix, ipHash, ipPrefixHash]
    );
    return mapRecord(result.rows[0]);
  }

  async hasKnownDevice(userId: string, deviceIdHash: string): Promise<boolean> {
    const result = await pool.query(
      `SELECT 1
       FROM sessions
       WHERE user_id = $1
         AND device_id_hash = $2
       ORDER BY last_seen DESC
       LIMIT 1`,
      [userId, deviceIdHash]
    );
    return Boolean(result.rowCount);
  }

  async getKnownDevicePublicKey(userId: string, deviceIdHash: string): Promise<string | null> {
    const result = await pool.query(
      `SELECT device_public_key
       FROM sessions
       WHERE user_id = $1
         AND device_id_hash = $2
         AND device_public_key IS NOT NULL
       ORDER BY last_seen DESC
       LIMIT 1`,
      [userId, deviceIdHash]
    );
    return result.rowCount ? (result.rows[0].device_public_key as string | null) : null;
  }

  async clearSessionFields(userId: string): Promise<{ cleared: boolean }> {
    await pool.query("UPDATE sessions SET is_active = FALSE WHERE user_id = $1", [userId]);
    return { cleared: true };
  }

  async setBanState(discordId: string, banned: boolean, reason: string | null, bannedBy: string | null): Promise<AuthenticatedUserRecord | null> {
    const result = await pool.query(
      `UPDATE users
       SET is_banned = $2,
           ban_reason = $3,
           banned_at = CASE WHEN $2 THEN NOW() ELSE NULL END,
           banned_by = CASE WHEN $2 THEN $4 ELSE NULL END
       WHERE discord_id = $1
       RETURNING *`,
      [discordId, banned, reason, bannedBy]
    );
    return result.rowCount ? mapRecord(result.rows[0]) : null;
  }

  async addNote(discordId: string, note: string): Promise<AuthenticatedUserRecord | null> {
    const result = await pool.query(
      `UPDATE users
       SET notes = array_append(notes, $2)
       WHERE discord_id = $1
       RETURNING *`,
      [discordId, note]
    );
    return result.rowCount ? mapRecord(result.rows[0]) : null;
  }

  async setRank(discordId: string, rank: Rank): Promise<AuthenticatedUserRecord | null> {
    const result = await pool.query(
      `UPDATE users
       SET rank = $2,
           features = $3
       WHERE discord_id = $1
       RETURNING *`,
      [discordId, rank, featuresForRank(rank)]
    );
    return result.rowCount ? mapRecord(result.rows[0]) : null;
  }

  async setExpiry(discordId: string, expiry: Date | null, keyType?: KeyType): Promise<AuthenticatedUserRecord | null> {
    const result = await pool.query(
      `UPDATE users
       SET expiry = $2,
           key_type = COALESCE($3, key_type)
       WHERE discord_id = $1
       RETURNING *`,
      [discordId, expiry, keyType ?? null]
    );
    return result.rowCount ? mapRecord(result.rows[0]) : null;
  }

  async addTime(discordId: string, days: number): Promise<AuthenticatedUserRecord | null> {
    const existing = await this.getByDiscordId(discordId);
    if (!existing) {
      return null;
    }
    const base = existing.expiry ? new Date(Math.max(existing.expiry.getTime(), Date.now())) : new Date();
    base.setUTCDate(base.getUTCDate() + days);
    return this.setExpiry(discordId, base, existing.key_type);
  }

  async removeTime(discordId: string, days: number): Promise<AuthenticatedUserRecord | null> {
    const existing = await this.getByDiscordId(discordId);
    if (!existing || !existing.expiry) {
      return existing;
    }
    const updated = new Date(existing.expiry);
    updated.setUTCDate(updated.getUTCDate() - days);
    return this.setExpiry(discordId, updated, existing.key_type);
  }

  async transferLicense(fromDiscordId: string, toDiscordId: string, toDiscordTag: string, toUsername: string): Promise<{ transferred: boolean }> {
    const fromUser = await this.getByDiscordId(fromDiscordId);
    if (!fromUser) {
      return { transferred: false };
    }

    await this.createAssignedUser({
      discordId: toDiscordId,
      discordTag: toDiscordTag,
      username: toUsername,
      rank: fromUser.rank,
      keyType: fromUser.key_type,
      expiry: fromUser.expiry,
      licenseKeyHash: fromUser.license_key
    });

    await pool.query("DELETE FROM users WHERE discord_id = $1", [fromDiscordId]);
    return { transferred: true };
  }

  async removeUser(discordId: string): Promise<{ removed: boolean; licenseKeyHash: string | null }> {
    const result = await pool.query("DELETE FROM users WHERE discord_id = $1 RETURNING license_key", [discordId]);
    return {
      removed: Boolean(result.rowCount),
      licenseKeyHash: result.rowCount ? (result.rows[0].license_key as string | null) : null
    };
  }

  async search(query: string): Promise<AuthenticatedUserRecord[]> {
    const normalized = `%${query.toLowerCase()}%`;
    const result = await pool.query(
      `SELECT * FROM users
       WHERE LOWER(COALESCE(username, '')) LIKE $1
          OR LOWER(COALESCE(discord_tag, '')) LIKE $1
          OR LOWER(COALESCE(discord_id, '')) LIKE $1
       ORDER BY created_at DESC
       LIMIT 25`,
      [normalized]
    );
    return result.rows.map(mapRecord);
  }

  async listUsers(filters: { rank?: Rank | null; activeOnly?: boolean; limit?: number }): Promise<AuthenticatedUserRecord[]> {
    const clauses: string[] = [];
    const values: unknown[] = [];

    if (filters.rank) {
      values.push(filters.rank);
      clauses.push(`rank = $${values.length}`);
    }

    if (filters.activeOnly) {
      clauses.push("is_banned = FALSE");
      clauses.push("((key_type = 'LIFETIME') OR (expiry IS NOT NULL AND expiry > NOW()))");
    }

    const limit = filters.limit ?? 250;
    values.push(limit);
    const whereSql = clauses.length ? `WHERE ${clauses.join(" AND ")}` : "";
    const result = await pool.query(
      `SELECT * FROM users
       ${whereSql}
       ORDER BY created_at DESC
       LIMIT $${values.length}`,
      values
    );
    return result.rows.map(mapRecord);
  }

  async lookupByHwidPrefix(prefix: string): Promise<AuthenticatedUserRecord[]> {
    const normalized = prefix.trim().toLowerCase();
    const result = await pool.query(
      "SELECT * FROM users WHERE LOWER(COALESCE(hwid_prefix, '')) LIKE $1 ORDER BY last_login DESC LIMIT 25",
      [`${normalized}%`]
    );
    return result.rows.map(mapRecord);
  }

  async lookupByIpPrefixHash(prefixHash: string): Promise<AuthenticatedUserRecord[]> {
    const result = await pool.query(
      "SELECT * FROM users WHERE ip_last_prefix_hash = $1 ORDER BY last_login DESC LIMIT 25",
      [prefixHash]
    );
    return result.rows.map(mapRecord);
  }

  async listMostActive(limit: number): Promise<AuthenticatedUserRecord[]> {
    const result = await pool.query("SELECT * FROM users ORDER BY login_count DESC LIMIT $1", [limit]);
    return result.rows.map(mapRecord);
  }

  async getStats(): Promise<SystemStats> {
    const [
      userStats,
      keyStats,
      sessionStats,
      loginStats
    ] = await Promise.all([
      pool.query(`
        SELECT
          COUNT(*)::int AS total_users,
          COUNT(*) FILTER (WHERE is_banned = FALSE AND ((key_type = 'LIFETIME') OR (expiry IS NOT NULL AND expiry > NOW())))::int AS active_users,
          COUNT(*) FILTER (WHERE is_banned = TRUE)::int AS banned_users,
          COUNT(*) FILTER (WHERE expiry IS NOT NULL AND expiry <= NOW())::int AS expired_users,
          COUNT(*) FILTER (WHERE key_type = 'MONTHLY')::int AS monthly_users,
          COUNT(*) FILTER (WHERE key_type = 'LIFETIME')::int AS lifetime_users
        FROM users
      `),
      pool.query(`
        SELECT
          COUNT(*)::int AS keys_generated,
          COUNT(*) FILTER (WHERE is_used = TRUE)::int AS keys_used,
          COUNT(*) FILTER (WHERE key_type = 'MONTHLY')::int AS monthly_keys,
          COUNT(*) FILTER (WHERE key_type = 'LIFETIME')::int AS lifetime_keys
        FROM license_keys
      `),
      pool.query("SELECT COUNT(*)::int AS active_session_count FROM sessions WHERE is_active = TRUE AND expires_at > NOW()"),
      pool.query("SELECT COUNT(*)::int AS logins_today FROM auth_logs WHERE action = 'LOGIN' AND timestamp >= date_trunc('day', NOW())")
    ]);

    return {
      totalUsers: userStats.rows[0].total_users,
      activeUsers: userStats.rows[0].active_users,
      bannedUsers: userStats.rows[0].banned_users,
      expiredUsers: userStats.rows[0].expired_users,
      monthlyUsers: userStats.rows[0].monthly_users,
      lifetimeUsers: userStats.rows[0].lifetime_users,
      keysGenerated: keyStats.rows[0].keys_generated,
      keysUsed: keyStats.rows[0].keys_used,
      monthlyKeys: keyStats.rows[0].monthly_keys,
      lifetimeKeys: keyStats.rows[0].lifetime_keys,
      activeSessionCount: sessionStats.rows[0].active_session_count,
      loginsToday: loginStats.rows[0].logins_today
    };
  }

  toUserData(record: AuthenticatedUserRecord): UserData {
    return {
      username: record.username,
      rank: record.rank,
      keyType: record.key_type,
      hwid: record.hwid_prefix ?? "",
      expiry: toEpochMillis(record.expiry),
      discordId: record.discord_id ?? "",
      loginCount: record.login_count,
      lastLogin: toEpochMillis(record.last_login),
      features: record.features ?? []
    };
  }
}
