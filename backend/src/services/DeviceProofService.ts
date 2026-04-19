import { createPublicKey, verify } from "node:crypto";
import { env } from "../config/env.js";

export class DeviceProofService {
  isFresh(timestamp: number): boolean {
    return Math.abs(Date.now() - timestamp) <= env.REQUEST_MAX_SKEW_MS;
  }

  verifyActivationProof(
    licenseKey: string,
    hwid: string,
    deviceId: string,
    timestamp: number,
    challengeId: string,
    challenge: string,
    proof: string,
    devicePublicKey: string
  ): boolean {
    return this.verifyProof(
      this.buildPayload("ACTIVATE", licenseKey, hwid, deviceId, timestamp, challengeId, challenge),
      proof,
      devicePublicKey
    );
  }

  verifyValidationProof(
    token: string,
    hwid: string,
    deviceId: string,
    timestamp: number,
    challengeId: string,
    challenge: string,
    proof: string,
    devicePublicKey: string
  ): boolean {
    return this.verifyProof(
      this.buildPayload("VALIDATE", token, hwid, deviceId, timestamp, challengeId, challenge),
      proof,
      devicePublicKey
    );
  }

  private buildPayload(
    action: "ACTIVATE" | "VALIDATE",
    bindingValue: string,
    hwid: string,
    deviceId: string,
    timestamp: number,
    challengeId: string,
    challenge: string
  ): Buffer {
    return Buffer.from(
      `radon-auth|${action}|${deviceId.trim()}|${hwid.trim().toLowerCase()}|${timestamp}|${bindingValue.trim()}|${challengeId.trim()}|${challenge.trim()}`,
      "utf8"
    );
  }

  private verifyProof(payload: Buffer, signature: string, publicKeyBase64: string): boolean {
    try {
      const publicKey = createPublicKey({
        key: Buffer.from(publicKeyBase64, "base64"),
        format: "der",
        type: "spki"
      });
      return verify(null, payload, publicKey, Buffer.from(signature, "base64"));
    } catch {
      return false;
    }
  }
}
