import { randomUUID } from "node:crypto";
import { pool } from "../db/pool.js";

export class HWIDService {
  async validateBinding(userId: string, incomingHwidHash: string): Promise<{ valid: boolean; mismatch: boolean }> {
    const result = await pool.query("SELECT hwid FROM users WHERE id = $1 LIMIT 1", [userId]);
    if (!result.rowCount) {
      return { valid: false, mismatch: false };
    }

    const storedHwid = result.rows[0].hwid as string | null;
    if (!storedHwid) {
      return { valid: true, mismatch: false };
    }

    return {
      valid: storedHwid === incomingHwidHash,
      mismatch: storedHwid !== incomingHwidHash
    };
  }

  async createResetRequest(discordId: string, verificationCode: string): Promise<{ requestId: string }> {
    const userResult = await pool.query("SELECT id FROM users WHERE discord_id = $1 LIMIT 1", [discordId]);
    const requestId = randomUUID();
    await pool.query(
      `INSERT INTO hwid_reset_requests (
        id, user_id, discord_id, verification_code, status, created_at
      ) VALUES ($1, $2, $3, $4, 'PENDING', NOW())`,
      [requestId, userResult.rowCount ? userResult.rows[0].id : null, discordId, verificationCode]
    );
    return { requestId };
  }

  async hasMatchingPendingRequest(discordId: string, verificationCode: string): Promise<boolean> {
    const result = await pool.query(
      `SELECT 1
       FROM hwid_reset_requests
       WHERE discord_id = $1
         AND verification_code = $2
         AND status = 'PENDING'
       LIMIT 1`,
      [discordId, verificationCode]
    );
    return Boolean(result.rowCount);
  }

  async approveReset(discordId: string, reviewedBy: string): Promise<{ approved: boolean }> {
    const user = await pool.query("SELECT id, hwid_reset_count, max_hwid_resets FROM users WHERE discord_id = $1 LIMIT 1", [discordId]);
    if (!user.rowCount) {
      return { approved: false };
    }

    if ((user.rows[0].hwid_reset_count as number) >= (user.rows[0].max_hwid_resets as number)) {
      return { approved: false };
    }

    await pool.query(
      `UPDATE users
       SET hwid = NULL,
           hwid_prefix = NULL,
           hwid_bound_at = NULL,
           hwid_reset_count = hwid_reset_count + 1
       WHERE discord_id = $1`,
      [discordId]
    );
    await pool.query(
      `UPDATE hwid_reset_requests
       SET status = 'APPROVED',
           reviewed_at = NOW(),
           reviewed_by = $2
       WHERE discord_id = $1 AND status = 'PENDING'`,
      [discordId, reviewedBy]
    );
    return { approved: true };
  }

  async denyReset(discordId: string, reviewedBy: string, reason: string): Promise<{ denied: boolean }> {
    await pool.query(
      `UPDATE hwid_reset_requests
       SET status = 'DENIED',
           reviewed_at = NOW(),
           reviewed_by = $2,
           denial_reason = $3
       WHERE discord_id = $1 AND status = 'PENDING'`,
      [discordId, reviewedBy, reason]
    );
    return { denied: true };
  }
}
