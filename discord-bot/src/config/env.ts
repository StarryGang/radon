import dotenv from "dotenv";
import { z } from "zod";

dotenv.config();

const envSchema = z.object({
  DISCORD_BOT_TOKEN: z.string().min(1),
  DISCORD_APPLICATION_ID: z.string().min(1),
  DISCORD_GUILD_ID: z.string().optional(),
  BOT_OWNER_ID: z.string().min(1),
  RADON_API_URL: z.string().url(),
  RADON_ADMIN_SECRET: z.string().min(24),
  ADMIN_ROLE_IDS: z.string().default(""),
  MOD_ROLE_IDS: z.string().default(""),
  USER_ROLE_IDS: z.string().default(""),
  ALERTS_CHANNEL_ID: z.string().optional(),
  LOGS_CHANNEL_ID: z.string().optional(),
  GENERAL_CHANNEL_ID: z.string().optional(),
  REDEEM_CHANNEL_ID: z.string().optional(),
  DOWNLOAD_CHANNEL_ID: z.string().optional(),
  JAR_DOWNLOAD_URL: z.string().url().optional(),
  LOG_LEVEL: z.string().default("info")
});

const parsed = envSchema.safeParse(process.env);
if (!parsed.success) {
  throw new Error(`Invalid Discord bot environment:\n${parsed.error.message}`);
}

export const env = parsed.data;

export function splitIds(value: string): string[] {
  return value.split(",").map((entry) => entry.trim()).filter(Boolean);
}
