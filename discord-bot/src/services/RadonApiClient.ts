import { env } from "../config/env.js";

interface ApiEnvelope<T> {
  success: boolean;
  data: T | null;
  error: string | null;
  code: string;
  timestamp: number;
}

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
    const response = await fetch(`${this.baseUrl}${path}`, {
      method,
      headers: {
        "Content-Type": "application/json",
        "X-Admin-Secret": path.startsWith("/admin") ? this.adminSecret : "",
        ...(token ? { Authorization: `Bearer ${token}` } : {})
      },
      body: body === undefined ? undefined : JSON.stringify(body)
    });

    return response.json() as Promise<ApiEnvelope<T>>;
  }
}
