import { Router } from "express";
import { z } from "zod";
import { env } from "../config/env.js";
import { pool } from "../db/pool.js";
import { authActivateRateLimiter, authChallengeRateLimiter, authSignalRateLimiter, authValidateRateLimiter } from "../middleware/rateLimit.js";
import { sessionAuth } from "../middleware/sessionAuth.js";
import { AuthChallengeService } from "../services/AuthChallengeService.js";
import { AuthService } from "../services/AuthService.js";
import { UserService } from "../services/UserService.js";
import { respondError, respondOk } from "../utils/api.js";

const router = Router();
const authService = new AuthService();
const authChallengeService = new AuthChallengeService();
const userService = new UserService();

const challengeSchema = z.object({
  action: z.enum(["ACTIVATE", "VALIDATE"]),
  deviceId: z.string().min(16)
});

const activateSchema = z.object({
  key: z.string().min(1),
  hwid: z.string().min(16),
  deviceId: z.string().min(16),
  devicePublicKey: z.string().min(32),
  challengeId: z.string().uuid(),
  challenge: z.string().min(16),
  proof: z.string().min(32),
  timestamp: z.coerce.number()
});

const validateSchema = z.object({
  token: z.string().min(1),
  hwid: z.string().min(16),
  deviceId: z.string().min(16),
  challengeId: z.string().uuid(),
  challenge: z.string().min(16),
  proof: z.string().min(32),
  timestamp: z.coerce.number()
});

const alertSchema = z.object({
  key_attempted: z.string().optional(),
  hwid: z.string().min(16),
  ip: z.string().optional().default(""),
  timestamp: z.coerce.number(),
  type: z.string().min(1),
  message: z.string().optional()
});

const resetSchema = z.object({
  discord_id: z.string().min(1),
  verification_code: z.string().optional()
});

function clientIp(input: string | undefined, requestIp: string | undefined): string {
  return input && input.trim().length > 0 ? input : requestIp ?? "0.0.0.0";
}

router.post("/challenge", authChallengeRateLimiter, async (request, response) => {
  const parsed = challengeSchema.safeParse(request.body);
  if (!parsed.success) {
    return respondError(response, "BAD_REQUEST", parsed.error.message, 400);
  }

  const challenge = await authChallengeService.issue(
    parsed.data.action,
    parsed.data.deviceId,
    request.ip ?? "0.0.0.0"
  );
  return respondOk(response, challenge, "CHALLENGE_OK");
});

router.post("/activate", authActivateRateLimiter, async (request, response) => {
  const parsed = activateSchema.safeParse(request.body);
  if (!parsed.success) {
    return respondError(response, "BAD_REQUEST", parsed.error.message, 400);
  }

  const result = await authService.activate(
    parsed.data.key,
    parsed.data.hwid,
    request.ip ?? "0.0.0.0",
    parsed.data.timestamp,
    parsed.data.deviceId,
    parsed.data.devicePublicKey,
    parsed.data.challengeId,
    parsed.data.challenge,
    parsed.data.proof
  );
  return response.status(result.state === "SUCCESS" ? 200 : 400).json({
    success: result.state === "SUCCESS",
    data: result,
    error: result.state === "SUCCESS" ? null : result.message,
    code: result.state,
    timestamp: Date.now()
  });
});

router.post("/validate", authValidateRateLimiter, async (request, response) => {
  const parsed = validateSchema.safeParse(request.body);
  if (!parsed.success) {
    return respondError(response, "BAD_REQUEST", parsed.error.message, 400);
  }

  const result = await authService.validate(
    parsed.data.token,
    parsed.data.hwid,
    request.ip ?? "0.0.0.0",
    parsed.data.timestamp,
    parsed.data.deviceId,
    parsed.data.challengeId,
    parsed.data.challenge,
    parsed.data.proof
  );
  return response.status(result.valid ? 200 : 401).json({
    success: result.valid,
    data: result,
    error: result.valid ? null : result.reason,
    code: result.valid ? "VALID" : result.reason,
    timestamp: Date.now()
  });
});

router.post("/alert", authSignalRateLimiter, async (request, response) => {
  const parsed = alertSchema.safeParse(request.body);
  if (!parsed.success) {
    return respondError(response, "BAD_REQUEST", parsed.error.message, 400);
  }

  const result = await authService.alert({
    keyAttempted: parsed.data.key_attempted,
    hwid: parsed.data.hwid,
    ip: clientIp(parsed.data.ip, request.ip),
    type: parsed.data.type,
    timestamp: parsed.data.timestamp,
    message: parsed.data.message
  });

  return respondOk(response, result, "ALERT_LOGGED");
});

router.post("/reset-hwid", authSignalRateLimiter, async (request, response) => {
  const parsed = resetSchema.safeParse(request.body);
  if (!parsed.success) {
    return respondError(response, "BAD_REQUEST", parsed.error.message, 400);
  }

  const result = await authService.resetHwid(parsed.data.discord_id, parsed.data.verification_code);
  return respondOk(response, result, result.success ? "RESET_OK" : "RESET_FAILED");
});

router.get("/user/:discordId", sessionAuth, async (request, response) => {
  const user = await userService.getByDiscordId(String(request.params.discordId));
  if (!user) {
    return respondError(response, "NOT_FOUND", "User not found", 404);
  }
  return respondOk(response, userService.toUserData(user));
});

router.get("/status", async (_request, response) => {
  const sessions = await pool.query("SELECT COUNT(*)::int AS total FROM sessions WHERE is_active = TRUE AND expires_at > NOW()");
  return respondOk(response, {
    salt: env.AUTH_HWID_SALT,
    environment: env.NODE_ENV,
    activeSessionCount: sessions.rows[0].total as number,
    protocolVersion: 2,
    challengeRequired: true
  });
});

export default router;
