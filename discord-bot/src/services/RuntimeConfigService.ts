import fs from "node:fs/promises";
import path from "node:path";
import { env } from "../config/env.js";

export interface RuntimeConfig {
  alertsChannelId: string | null;
  logsChannelId: string | null;
  generalChannelId: string | null;
  redeemChannelId: string | null;
  downloadChannelId: string | null;
  jarDownloadUrl: string | null;
  apiUrl: string;
  adminRoleIds: string[];
  modRoleIds: string[];
}

const configPath = path.resolve(process.cwd(), "data", "runtime-config.json");

export class RuntimeConfigService {
  private cache: RuntimeConfig | null = null;

  async load(): Promise<RuntimeConfig> {
    if (this.cache) {
      return this.cache;
    }

    const base: RuntimeConfig = {
      alertsChannelId: env.ALERTS_CHANNEL_ID ?? null,
      logsChannelId: env.LOGS_CHANNEL_ID ?? null,
      generalChannelId: env.GENERAL_CHANNEL_ID ?? null,
      redeemChannelId: env.REDEEM_CHANNEL_ID ?? env.GENERAL_CHANNEL_ID ?? null,
      downloadChannelId: env.DOWNLOAD_CHANNEL_ID ?? null,
      jarDownloadUrl: env.JAR_DOWNLOAD_URL ?? null,
      apiUrl: env.RADON_API_URL,
      adminRoleIds: env.ADMIN_ROLE_IDS.split(",").map((value) => value.trim()).filter(Boolean),
      modRoleIds: env.MOD_ROLE_IDS.split(",").map((value) => value.trim()).filter(Boolean)
    };

    try {
      const raw = await fs.readFile(configPath, "utf8");
      this.cache = {
        ...base,
        ...(JSON.parse(raw) as Partial<RuntimeConfig>)
      };
    } catch {
      this.cache = base;
    }

    return this.cache;
  }

  async update(patch: Partial<RuntimeConfig>): Promise<RuntimeConfig> {
    const current = await this.load();
    const next = { ...current, ...patch };
    await fs.mkdir(path.dirname(configPath), { recursive: true });
    await fs.writeFile(configPath, JSON.stringify(next, null, 2), "utf8");
    this.cache = next;
    return next;
  }

  async reload(): Promise<RuntimeConfig> {
    this.cache = null;
    return this.load();
  }
}
