export enum Rank {
  USER = "USER",
  PREMIUM = "PREMIUM",
  ADMIN = "ADMIN",
  OWNER = "OWNER"
}

export enum KeyType {
  MONTHLY = "MONTHLY",
  LIFETIME = "LIFETIME"
}

export enum AuthState {
  SUCCESS = "SUCCESS",
  ALREADY_REDEEMED = "ALREADY_REDEEMED",
  INVALID_KEY = "INVALID_KEY",
  BANNED = "BANNED",
  EXPIRED = "EXPIRED",
  INVALID_HWID = "INVALID_HWID",
  HWID_MISMATCH = "HWID_MISMATCH",
  RATE_LIMITED = "RATE_LIMITED",
  SERVER_ERROR = "SERVER_ERROR"
}

export interface UserData {
  username: string;
  rank: Rank;
  keyType: KeyType;
  hwid: string;
  expiry: number | null;
  discordId: string;
  loginCount: number;
  lastLogin: number | null;
  features: string[];
}

export interface AuthResult {
  state: AuthState;
  user: UserData | null;
  token: string | null;
  message: string;
  expiry: number | null;
  sessionId: string | null;
}

export interface ValidationResult {
  valid: boolean;
  userData: UserData | null;
  newToken: string | null;
  reason: string;
}

export interface AuthChallengeData {
  challengeId: string;
  challenge: string;
  expiresAt: number;
}

export interface ResetResult {
  success: boolean;
  message: string;
  resetCount: number;
  verificationCode: string | null;
}

export interface KeyResult {
  keys: string[];
  rank: Rank;
  keyType: KeyType;
  durationDays: number | null;
  generatedByDiscordId: string;
}

export interface BanResult {
  discordId: string;
  banned: boolean;
  reason: string;
}

export interface UnbanResult {
  discordId: string;
  unbanned: boolean;
}

export interface RevokeResult {
  revoked: boolean;
  target: string;
  type: "KEY" | "USER";
}

export interface SystemStats {
  totalUsers: number;
  activeUsers: number;
  bannedUsers: number;
  expiredUsers: number;
  monthlyUsers: number;
  lifetimeUsers: number;
  keysGenerated: number;
  keysUsed: number;
  monthlyKeys: number;
  lifetimeKeys: number;
  activeSessionCount: number;
  loginsToday: number;
}

export interface ApiEnvelope<T> {
  success: boolean;
  data: T | null;
  error: string | null;
  code: string;
  timestamp: number;
}

export interface AuthenticatedUserRecord {
  id: string;
  username: string;
  discord_id: string;
  discord_tag: string | null;
  license_key: string | null;
  hwid: string | null;
  hwid_prefix: string | null;
  rank: Rank;
  key_type: KeyType;
  expiry: Date | null;
  created_at: Date;
  last_login: Date | null;
  login_count: number;
  is_banned: boolean;
  ban_reason: string | null;
  banned_at: Date | null;
  banned_by: string | null;
  hwid_reset_count: number;
  max_hwid_resets: number;
  notes: string[];
  features: string[];
  ip_last: string | null;
  ip_last_prefix_hash: string | null;
  hwid_bound_at: Date | null;
}
