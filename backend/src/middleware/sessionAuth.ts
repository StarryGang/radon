import type { NextFunction, Request, Response } from "express";
import { pool } from "../db/pool.js";
import { TokenService } from "../services/TokenService.js";
import { hashSessionToken } from "../utils/crypto.js";
import { respondError } from "../utils/api.js";

declare module "express-serve-static-core" {
  interface Request {
    auth?: {
      userId: string;
      discordId: string | null;
      rank: string;
      sessionId: string;
    };
  }
}

const tokenService = new TokenService();

export async function sessionAuth(request: Request, response: Response, next: NextFunction): Promise<void> {
  const header = request.header("Authorization");
  if (!header?.startsWith("Bearer ")) {
    respondError(response, "AUTH_REQUIRED", "Missing bearer token", 401);
    return;
  }

  const token = header.slice("Bearer ".length);
  const verified = await tokenService.verifySessionToken(token);
  if (!verified.valid || !verified.claims) {
    respondError(response, "AUTH_INVALID", verified.reason, 401);
    return;
  }

  const currentTokenHash = hashSessionToken(token);
  const session = await pool.query(
    `SELECT 1
     FROM sessions
     WHERE session_id = $1
       AND user_id = $2
       AND token_id = $3
       AND is_active = TRUE
       AND expires_at > NOW()
       AND (absolute_expires_at IS NULL OR absolute_expires_at > NOW())
     LIMIT 1`,
    [verified.claims.sessionId, verified.claims.userId, currentTokenHash]
  );
  if (!session.rowCount) {
    respondError(response, "AUTH_INVALID", "Session is no longer active", 401);
    return;
  }

  request.auth = verified.claims;
  next();
}
