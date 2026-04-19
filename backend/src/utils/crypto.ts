import crypto from "node:crypto";
import { env } from "../config/env.js";

export function sha256Hex(value: string): string {
  return crypto.createHash("sha256").update(`${env.HASH_PEPPER}:${value}`, "utf8").digest("hex");
}

export function hashLicenseKey(licenseKey: string): string {
  return sha256Hex(normalizeLicenseKey(licenseKey));
}

export function hashHwid(hwid: string): string {
  return sha256Hex(hwid.trim().toLowerCase());
}

export function hashDeviceId(deviceId: string): string {
  return sha256Hex(deviceId.trim().toLowerCase());
}

export function hashIp(ip: string): string {
  return sha256Hex(normalizeIp(ip));
}

export function hashIpPrefix(ip: string): string {
  return sha256Hex(getIpPrefix(ip));
}

export function hashSessionToken(token: string): string {
  return sha256Hex(token.trim());
}

export function hashChallengeToken(challenge: string): string {
  return sha256Hex(challenge.trim());
}

export function hwidPrefix(hwidHash: string): string {
  return hwidHash.slice(0, 12);
}

export function normalizeLicenseKey(value: string): string {
  return value.trim().toUpperCase();
}

export function generateLicenseKey(): string {
  const parts = Array.from({ length: 4 }, () => crypto.randomBytes(4).toString("hex").toUpperCase());
  return parts.join("-");
}

export function randomCode(length = 6): string {
  const alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
  let output = "";
  for (let index = 0; index < length; index += 1) {
    output += alphabet[crypto.randomInt(0, alphabet.length)];
  }
  return output;
}

export function normalizeIp(ip: string): string {
  const value = ip.replace("::ffff:", "").trim();
  return value || "0.0.0.0";
}

export function getIpPrefix(ip: string): string {
  const normalized = normalizeIp(ip);
  if (normalized.includes(".")) {
    const octets = normalized.split(".");
    return octets.slice(0, 3).join(".");
  }
  return normalized.slice(0, 10);
}
