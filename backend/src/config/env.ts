import dotenv from "dotenv";
import { z } from "zod";

dotenv.config();

const envSchema = z.object({
  NODE_ENV: z.enum(["development", "production", "test"]).default("development"),
  PORT: z.coerce.number().default(3000),
  DATABASE_URL: z.string().min(1),
  ADMIN_SECRET: z.string().min(24),
  AUTH_HWID_SALT: z.string().min(16),
  JWT_PRIVATE_KEY: z.string().min(32),
  JWT_PUBLIC_KEY: z.string().min(32),
  JWT_ISSUER: z.string().default("radon-auth"),
  JWT_AUDIENCE: z.string().default("radon-client"),
  JWT_EXPIRY_MINUTES: z.coerce.number().default(12),
  SESSION_ABSOLUTE_HOURS: z.coerce.number().default(168),
  REQUEST_MAX_SKEW_MS: z.coerce.number().default(120000),
  AUTH_CHALLENGE_TTL_MS: z.coerce.number().default(90000),
  DISCORD_ALERT_WEBHOOK_URL: z.string().url(),
  DISCORD_AUDIT_WEBHOOK_URL: z.string().url().optional(),
  ALLOWED_ORIGINS: z.string().default("*"),
  LOG_LEVEL: z.string().default("info"),
  HASH_PEPPER: z.string().min(16),
  KEY_ESCROW_SECRET: z.string().min(16).optional()
});

const parsed = envSchema.safeParse(process.env);
if (!parsed.success) {
  throw new Error(`Invalid backend environment:\n${parsed.error.message}`);
}

export const env = parsed.data;

export function parseOrigins(): string[] {
  return env.ALLOWED_ORIGINS === "*"
    ? ["*"]
    : env.ALLOWED_ORIGINS.split(",").map((value) => value.trim()).filter(Boolean);
}
