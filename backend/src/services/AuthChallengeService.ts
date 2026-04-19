import { randomBytes, randomUUID } from "node:crypto";
import { env } from "../config/env.js";
import { pool } from "../db/pool.js";
import type { AuthChallengeData } from "../models/contracts.js";
import { hashChallengeToken, hashDeviceId, hashIpPrefix } from "../utils/crypto.js";

export type AuthChallengeAction = "ACTIVATE" | "VALIDATE";

export class AuthChallengeService {
  async issue(action: AuthChallengeAction, deviceId: string, ip: string): Promise<AuthChallengeData> {
    await this.pruneExpired();

    const challengeId = randomUUID();
    const challenge = randomBytes(32).toString("base64url");
    const expiresAt = new Date(Date.now() + env.AUTH_CHALLENGE_TTL_MS);

    await pool.query(
      `INSERT INTO auth_challenges (
        id, action, device_id_hash, challenge_hash, ip_prefix_hash, expires_at
      ) VALUES ($1, $2, $3, $4, $5, $6)`,
      [
        challengeId,
        action,
        hashDeviceId(deviceId),
        hashChallengeToken(challenge),
        hashIpPrefix(ip),
        expiresAt
      ]
    );

    return {
      challengeId,
      challenge,
      expiresAt: expiresAt.getTime()
    };
  }

  async consume(action: AuthChallengeAction, deviceId: string, challengeId: string, challenge: string, ip: string): Promise<{ valid: boolean; reason: string }> {
    const client = await pool.connect();
    try {
      await client.query("BEGIN");
      const result = await client.query(
        `SELECT challenge_hash, ip_prefix_hash
         FROM auth_challenges
         WHERE id = $1
           AND action = $2
           AND device_id_hash = $3
           AND consumed_at IS NULL
           AND expires_at > NOW()
         FOR UPDATE`,
        [challengeId, action, hashDeviceId(deviceId)]
      );

      if (!result.rowCount) {
        await client.query("ROLLBACK");
        return { valid: false, reason: "CHALLENGE_INVALID" };
      }

      const row = result.rows[0] as { challenge_hash: string; ip_prefix_hash: string | null };
      if (row.ip_prefix_hash && row.ip_prefix_hash !== hashIpPrefix(ip)) {
        await client.query("ROLLBACK");
        return { valid: false, reason: "CHALLENGE_IP_MISMATCH" };
      }

      if (row.challenge_hash !== hashChallengeToken(challenge)) {
        await client.query("ROLLBACK");
        return { valid: false, reason: "CHALLENGE_INVALID" };
      }

      await client.query("UPDATE auth_challenges SET consumed_at = NOW() WHERE id = $1", [challengeId]);
      await client.query("COMMIT");
      return { valid: true, reason: "CHALLENGE_OK" };
    } catch (error) {
      await client.query("ROLLBACK");
      throw error;
    } finally {
      client.release();
    }
  }

  private async pruneExpired(): Promise<void> {
    await pool.query(
      `DELETE FROM auth_challenges
       WHERE expires_at < NOW()
          OR consumed_at IS NOT NULL`
    );
  }
}
