import crypto from "node:crypto";
import { env } from "../config/env.js";

const ALGORITHM = "aes-256-gcm";
const IV_BYTES = 12;

function getSecretMaterial(): string {
  return env.KEY_ESCROW_SECRET ?? env.HASH_PEPPER;
}

function deriveKey(): Buffer {
  return crypto.createHash("sha256").update(`radon-key-escrow:${getSecretMaterial()}`, "utf8").digest();
}

export function encryptLicenseKey(plainKey: string): string {
  const iv = crypto.randomBytes(IV_BYTES);
  const cipher = crypto.createCipheriv(ALGORITHM, deriveKey(), iv);
  const ciphertext = Buffer.concat([cipher.update(plainKey, "utf8"), cipher.final()]);
  const tag = cipher.getAuthTag();
  return Buffer.concat([iv, tag, ciphertext]).toString("base64");
}

export function decryptLicenseKey(ciphertext: string | null | undefined): string | null {
  if (!ciphertext) {
    return null;
  }

  try {
    const payload = Buffer.from(ciphertext, "base64");
    if (payload.length <= IV_BYTES + 16) {
      return null;
    }

    const iv = payload.subarray(0, IV_BYTES);
    const tag = payload.subarray(IV_BYTES, IV_BYTES + 16);
    const data = payload.subarray(IV_BYTES + 16);
    const decipher = crypto.createDecipheriv(ALGORITHM, deriveKey(), iv);
    decipher.setAuthTag(tag);
    return Buffer.concat([decipher.update(data), decipher.final()]).toString("utf8");
  } catch {
    return null;
  }
}
