import rateLimit, { ipKeyGenerator } from "express-rate-limit";
import type { Request } from "express";

function getBodyValue(request: Request, key: string): string {
  if (!request.body || typeof request.body !== "object") {
    return "";
  }

  const value = (request.body as Record<string, unknown>)[key];
  return typeof value === "string" ? value.trim().slice(0, 160) : "";
}

function buildKey(request: Request, bodyKeys: string[]): string {
  const parts = [ipKeyGenerator(request.ip ?? "unknown-ip")];
  for (const key of bodyKeys) {
    const value = getBodyValue(request, key);
    if (value.length > 0) {
      parts.push(value);
    }
  }
  return parts.join("|");
}

function createAuthLimiter(limit: number, message: string, bodyKeys: string[], skipSuccessfulRequests = false) {
  return rateLimit({
    windowMs: 10 * 60 * 1000,
    limit,
    standardHeaders: true,
    legacyHeaders: false,
    skipSuccessfulRequests,
    keyGenerator: (request) => buildKey(request, bodyKeys),
    handler: (_request, response) => {
      response.status(429).json({
        success: false,
        data: null,
        error: message,
        code: "RATE_LIMITED",
        timestamp: Date.now()
      });
    }
  });
}

export const authActivateRateLimiter = createAuthLimiter(8, "Too many activation attempts", ["deviceId", "hwid"]);
export const authChallengeRateLimiter = createAuthLimiter(60, "Too many auth challenge requests", ["deviceId", "action"]);
export const authValidateRateLimiter = createAuthLimiter(40, "Too many failed validation attempts", ["deviceId", "hwid"], true);
export const authSignalRateLimiter = createAuthLimiter(8, "Too many auth requests", ["discord_id", "hwid", "deviceId"]);
