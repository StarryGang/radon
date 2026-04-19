import { env } from "../config/env.js";

interface ApiEnvelope<T> {
  success: boolean;
  data: T | null;
  error: string | null;
  code: string;
  timestamp: number;
}

const REQUEST_TIMEOUT_MS = 12_000;

export interface RadonUserData {
  username: string;
  rank: string;
  keyType: "MONTHLY" | "LIFETIME";
  hwid: string;
  expiry: number | null;
  discordId: string;
  loginCount: number;
  lastLogin: number | null;
  features: string[];
  plainKey?: string | null;
  keyStatus?: "USED" | "UNUSED" | "REVOKED" | "UNKNOWN";
}

export class RadonApiClient {
  constructor(
    private baseUrl = env.RADON_API_URL,
    private readonly adminSecret = env.RADON_ADMIN_SECRET
  ) {}

  setBaseUrl(nextBaseUrl: string): void {
    this.baseUrl = nextBaseUrl;
  }

  async adminGet<T>(path: string): Promise<ApiEnvelope<T>> {
    return this.request<T>("GET", `/admin${path}`);
  }

  async adminPost<T>(path: string, body: unknown): Promise<ApiEnvelope<T>> {
    return this.request<T>("POST", `/admin${path}`, body);
  }

  async authGet<T>(path: string, token?: string): Promise<ApiEnvelope<T>> {
    return this.request<T>("GET", `/auth${path}`, undefined, token);
  }

  async publicPost<T>(path: string, body: unknown): Promise<ApiEnvelope<T>> {
    return this.request<T>("POST", path, body);
  }

  async publicGet<T>(path: string): Promise<ApiEnvelope<T>> {
    return this.request<T>("GET", path);
  }

  private async request<T>(method: string, path: string, body?: unknown, token?: string): Promise<ApiEnvelope<T>> {
    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS);
    try {
      const response = await fetch(`${this.baseUrl}${path}`, {
        method,
        headers: {
          Accept: "application/json",
          "Content-Type": "application/json",
          ...(path.startsWith("/admin") ? { "X-Admin-Secret": this.adminSecret } : {}),
          ...(token ? { Authorization: `Bearer ${token}` } : {})
        },
        body: body === undefined ? undefined : JSON.stringify(body),
        signal: controller.signal
      });

      const raw = await response.text();
      try {
        const parsed = JSON.parse(raw) as ApiEnvelope<T>;
        return parsed;
      } catch {
        return {
          success: false,
          data: null,
          error: raw && raw.trim().length > 0 ? raw.trim() : `API returned HTTP ${response.status}`,
          code: "INVALID_RESPONSE",
          timestamp: Date.now()
        };
      }
    } catch (error) {
      return {
        success: false,
        data: null,
        error: error instanceof Error ? error.message : "Unable to reach Radon API",
        code: "NETWORK_ERROR",
        timestamp: Date.now()
      };
    } finally {
      clearTimeout(timeout);
    }
  }
}
