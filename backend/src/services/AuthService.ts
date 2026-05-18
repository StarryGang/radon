import { randomUUID } from "node:crypto";
import { env } from "../config/env.js";
import { pool } from "../db/pool.js";
import { AuthState, type AuthResult, type AuthenticatedUserRecord, type KeyType, type ValidationResult } from "../models/contracts.js";
import { hashDeviceId, hashHwid, hashIp, hashIpPrefix, hashSessionToken, hwidPrefix, normalizeLicenseKey } from "../utils/crypto.js";
import { AuthChallengeService } from "./AuthChallengeService.js";
import { DeviceProofService } from "./DeviceProofService.js";
import { HWIDService } from "./HWIDService.js";
import { KeyService } from "./KeyService.js";
import { LogService } from "./LogService.js";
import { TokenService } from "./TokenService.js";
import { UserService } from "./UserService.js";
import { WebhookService } from "./WebhookService.js";

const SUCCESS = AuthState.SUCCESS;
const ALREADY_REDEEMED = AuthState.ALREADY_REDEEMED;
const INVALID_KEY = AuthState.INVALID_KEY;
const BANNED = AuthState.BANNED;
const EXPIRED = AuthState.EXPIRED;
const INVALID_HWID = AuthState.INVALID_HWID;
const HWID_MISMATCH = AuthState.HWID_MISMATCH;

export class AuthService {
  constructor(
    private readonly keyService = new KeyService(),
    private readonly userService = new UserService(),
    private readonly tokenService = new TokenService(),
    private readonly logService = new LogService(),
    private readonly webhookService = new WebhookService(),
    private readonly hwidService = new HWIDService(),
    private readonly deviceProofService = new DeviceProofService(),
    private readonly authChallengeService = new AuthChallengeService()
  ) {}

  private hiddenNetworkField(): { name: string; value: string; inline: boolean } {
    return {
      name: "IP",
      value: "Hidden in private auth logs",
      inline: true
    };
  }

  async activate(
    licenseKey: string,
    hwid: string,
    ip: string,
    timestamp: number,
    deviceId: string,
    devicePublicKey: string,
    challengeId: string,
    challenge: string,
    proof: string
  ): Promise<AuthResult> {
    const normalizedKey = normalizeLicenseKey(licenseKey);
    const hwidHash = hashHwid(hwid);
    const deviceIdHash = hashDeviceId(deviceId);
    const ipHash = hashIp(ip);
    const ipPrefixHash = hashIpPrefix(ip);

    const challengeResult = await this.authChallengeService.consume("ACTIVATE", deviceId, challengeId, challenge, ip);
    if (!challengeResult.valid) {
      await this.logService.write(null, hwidHash, ipHash, "FAIL", INVALID_HWID, "Activation challenge failed", ipPrefixHash);
      return this.failure(INVALID_HWID, "Secure challenge failed");
    }

    if (!this.deviceProofService.isFresh(timestamp)
      || !this.deviceProofService.verifyActivationProof(normalizedKey, hwid, deviceId, timestamp, challengeId, challenge, proof, devicePublicKey)) {
      await this.logService.write(null, hwidHash, ipHash, "FAIL", INVALID_HWID, "Activation device proof failed", ipPrefixHash);
      return this.failure(INVALID_HWID, "Device verification failed");
    }

    const keyRecord = await this.keyService.getByPlainKey(normalizedKey);
    if (!keyRecord || keyRecord.is_revoked) {
      await this.logService.write(null, hwidHash, ipHash, "FAIL", INVALID_KEY, "Invalid or revoked key", ipPrefixHash);
      return this.failure(INVALID_KEY, "License key is invalid");
    }

    const licenseUsers = await this.userService.listByLicenseKeyHash(keyRecord.key_hash);
    const boundUser = this.resolveLicenseUser(
      licenseUsers,
      hwidHash,
      keyRecord.assigned_discord_id,
      keyRecord.activated_by_user_id
    );
    if (boundUser?.is_banned) {
      await this.logService.write(boundUser.id, hwidHash, ipHash, "FAIL", BANNED, boundUser.ban_reason ?? "User is banned", ipPrefixHash);
      return this.failure(BANNED, boundUser.ban_reason ?? "Access blocked");
    }

    const knownDevicePublicKey = boundUser
      ? await this.userService.getKnownDevicePublicKey(boundUser.id, deviceIdHash)
      : null;

    if (knownDevicePublicKey && knownDevicePublicKey !== devicePublicKey) {
      await this.logService.write(boundUser!.id, hwidHash, ipHash, "FAIL", INVALID_HWID, "Device public key mismatch", ipPrefixHash);
      return this.failure(INVALID_HWID, "Secure device verification failed");
    }

    if (boundUser?.hwid && boundUser.hwid !== hwidHash && !(await this.userService.hasKnownDevice(boundUser.id, deviceIdHash))) {
      await this.logService.write(boundUser.id, hwidHash, ipHash, "FAIL", HWID_MISMATCH, "Activation HWID mismatch", ipPrefixHash);
      return this.failure(HWID_MISMATCH, "HWID mismatch - contact support");
    }

    if (keyRecord.is_used) {
      if (!boundUser) {
        await this.logService.write(keyRecord.activated_by_user_id, hwidHash, ipHash, "FAIL", ALREADY_REDEEMED, "Key already redeemed", ipPrefixHash);
        return this.failure(ALREADY_REDEEMED, "License key has already been redeemed");
      }

      if (boundUser.expiry && boundUser.expiry.getTime() <= Date.now()) {
        await this.invalidateSessions(boundUser.id);
        return this.failure(EXPIRED, "Subscription expired");
      }

      const resumedUser = boundUser.hwid && boundUser.hwid !== hwidHash
        ? await this.userService.rebindHardware(boundUser.id, hwidHash, hwidPrefix(hwidHash), ipHash, ipPrefixHash)
        : await this.userService.updateLoginMetadata(boundUser.id, hwidHash, hwidPrefix(hwidHash), ipHash, ipPrefixHash);
      const resumedSession = await this.createSession(
        resumedUser.id,
        resumedUser.discord_id,
        resumedUser.rank,
        ipHash,
        deviceId,
        devicePublicKey
      );
      if (boundUser.hwid && boundUser.hwid !== hwidHash) {
        await this.webhookService.sendAudit({
          title: "Known Device HWID Rebound",
          color: 0xFEE75C,
          fields: [
            { name: "User", value: resumedUser.username, inline: true },
            { name: "Previous HWID", value: hwidPrefix(boundUser.hwid), inline: true },
            { name: "New HWID", value: hwidPrefix(hwidHash), inline: true }
          ]
        }).catch(() => undefined);
      }
      await this.logService.write(resumedUser.id, hwidHash, ipHash, "LOGIN", SUCCESS, "Recovered activation session", ipPrefixHash);

      return {
        state: SUCCESS,
        user: this.userService.toUserData(resumedUser),
        token: resumedSession.token,
        message: resumedUser.key_type === "LIFETIME" ? "Activated successfully" : "Activation recovered",
        expiry: resumedUser.expiry ? resumedUser.expiry.getTime() : null,
        sessionId: resumedSession.sessionId
      };
    }

    const expiry = this.resolveExpiry(keyRecord.key_type, keyRecord.duration_days);
    const username = boundUser?.username
      ?? keyRecord.assigned_username
      ?? `license-${keyRecord.id.slice(0, 8)}`;

    const activatedUser = await this.userService.createOrActivateUser({
      userId: boundUser?.id,
      discordId: boundUser?.discord_id ?? keyRecord.assigned_discord_id,
      username,
      rank: keyRecord.rank,
      keyType: keyRecord.key_type,
      expiry,
      licenseKeyHash: keyRecord.key_hash,
      hwidHash,
      hwidPrefix: hwidPrefix(hwidHash),
      ipHash,
      ipPrefixHash
    });

    const session = await this.createSession(
      activatedUser.id,
      activatedUser.discord_id,
      activatedUser.rank,
      ipHash,
      deviceId,
      devicePublicKey
    );
    await this.keyService.markActivated(keyRecord.key_hash, activatedUser.id);
    await this.logService.write(activatedUser.id, hwidHash, ipHash, "LOGIN", SUCCESS, "Activation success", ipPrefixHash);

    await this.webhookService.sendAlert({
      title: "New Activation",
      color: 0x3BA55D,
      fields: [
        { name: "User", value: activatedUser.username, inline: true },
        { name: "Rank", value: activatedUser.rank, inline: true },
        { name: "Type", value: activatedUser.key_type, inline: true },
        { name: "HWID", value: hwidPrefix(hwidHash), inline: true },
        this.hiddenNetworkField()
      ]
    }).catch(() => undefined);

    return {
      state: SUCCESS,
      user: this.userService.toUserData(activatedUser),
      token: session.token,
      message: activatedUser.key_type === "LIFETIME" ? "Activated successfully" : "Activation successful",
      expiry: expiry ? expiry.getTime() : null,
      sessionId: session.sessionId
    };
  }

  async validate(
    token: string,
    hwid: string,
    ip: string,
    timestamp: number,
    deviceId: string,
    challengeId: string,
    challenge: string,
    proof: string
  ): Promise<ValidationResult> {
    const hwidHash = hashHwid(hwid);
    const ipHash = hashIp(ip);
    const ipPrefixHash = hashIpPrefix(ip);

    if (!this.deviceProofService.isFresh(timestamp)) {
      return { valid: false, userData: null, newToken: null, reason: "STALE_REQUEST" };
    }

    const challengeResult = await this.authChallengeService.consume("VALIDATE", deviceId, challengeId, challenge, ip);
    if (!challengeResult.valid) {
      return { valid: false, userData: null, newToken: null, reason: "CHALLENGE_INVALID" };
    }

    const verified = await this.tokenService.verifySessionToken(token);
    if (!verified.valid || !verified.claims) {
      return { valid: false, userData: null, newToken: null, reason: "TOKEN_INVALID" };
    }

    const currentTokenHash = hashSessionToken(token);
    const deviceIdHash = hashDeviceId(deviceId);
    const sessionResult = await pool.query(
      `SELECT *
       FROM sessions
       WHERE session_id = $1
         AND user_id = $2
         AND is_active = TRUE
         AND expires_at > NOW()
         AND (absolute_expires_at IS NULL OR absolute_expires_at > NOW())
       LIMIT 1`,
      [verified.claims.sessionId, verified.claims.userId]
    );
    if (!sessionResult.rowCount) {
      return { valid: false, userData: null, newToken: null, reason: "SESSION_EXPIRED" };
    }

    const session = sessionResult.rows[0] as {
      session_id: string;
      token_id: string;
      user_id: string;
      device_id_hash: string | null;
      device_public_key: string | null;
      absolute_expires_at: Date | null;
    };

    if (session.token_id !== currentTokenHash) {
      return { valid: false, userData: null, newToken: null, reason: "TOKEN_ROTATED" };
    }

    if (!session.device_id_hash || session.device_id_hash !== deviceIdHash) {
      await this.logService.write(verified.claims.userId, hwidHash, ipHash, "FAIL", INVALID_HWID, "Device id mismatch on validate", ipPrefixHash);
      return { valid: false, userData: null, newToken: null, reason: "DEVICE_MISMATCH" };
    }

    if (!session.device_public_key
      || !this.deviceProofService.verifyValidationProof(token, hwid, deviceId, timestamp, challengeId, challenge, proof, session.device_public_key)) {
      await this.logService.write(verified.claims.userId, hwidHash, ipHash, "FAIL", INVALID_HWID, "Device proof mismatch on validate", ipPrefixHash);
      return { valid: false, userData: null, newToken: null, reason: "DEVICE_PROOF_INVALID" };
    }

    const user = await this.userService.getById(verified.claims.userId);
    if (!user) {
      return { valid: false, userData: null, newToken: null, reason: "USER_NOT_FOUND" };
    }

    if (user.is_banned) {
      await this.invalidateSessions(user.id);
      return { valid: false, userData: null, newToken: null, reason: BANNED };
    }

    if (user.expiry && user.expiry.getTime() <= Date.now()) {
      await this.invalidateSessions(user.id);
      return { valid: false, userData: null, newToken: null, reason: EXPIRED };
    }

    const binding = await this.hwidService.validateBinding(user.id, hwidHash);
    let effectiveUser = user;
    if (!binding.valid && binding.mismatch) {
      const knownDevice = await this.userService.hasKnownDevice(user.id, deviceIdHash);
      if (!knownDevice) {
        await this.logService.write(user.id, hwidHash, ipHash, "FAIL", HWID_MISMATCH, "HWID mismatch on validate", ipPrefixHash);
        return { valid: false, userData: null, newToken: null, reason: HWID_MISMATCH };
      }

      effectiveUser = await this.userService.rebindHardware(user.id, hwidHash, hwidPrefix(hwidHash), ipHash, ipPrefixHash);
      await this.webhookService.sendAudit({
        title: "Session HWID Rebound",
        color: 0xFEE75C,
        fields: [
          { name: "User", value: effectiveUser.username, inline: true },
          { name: "Session", value: session.session_id, inline: true },
          { name: "New HWID", value: hwidPrefix(hwidHash), inline: true }
        ]
      }).catch(() => undefined);
    } else {
      effectiveUser = await this.userService.updateLoginMetadata(user.id, hwidHash, hwidPrefix(hwidHash), ipHash, ipPrefixHash);
    }

    const rotatedSession = await this.rotateSession(
      session.session_id,
      effectiveUser.id,
      effectiveUser.discord_id,
      effectiveUser.rank,
      ipHash,
      deviceId,
      session.device_public_key,
      session.absolute_expires_at
    );
    await this.logService.write(effectiveUser.id, hwidHash, ipHash, "LOGIN", SUCCESS, "Token validation success", ipPrefixHash);

    return {
      valid: true,
      userData: this.userService.toUserData(effectiveUser),
      newToken: rotatedSession.token,
      reason: "VALID"
    };
  }

  async alert(payload: {
    keyAttempted?: string;
    hwid: string;
    ip: string;
    type: string;
    timestamp: number;
    message?: string;
  }): Promise<{ alerted: boolean }> {
    const hwidHash = hashHwid(payload.hwid);
    const ipHash = hashIp(payload.ip);
    const ipPrefixHash = hashIpPrefix(payload.ip);
    await this.logService.write(null, hwidHash, ipHash, "ALERT", payload.type, payload.message ?? payload.type, ipPrefixHash);

    const failures = await this.logService.countRecentFailuresByHwid(hwidHash);
    await this.webhookService.sendAlert({
      title: "Invalid Redemption Attempt",
      color: 0xED4245,
      fields: [
        { name: "Key", value: payload.keyAttempted ?? "unknown", inline: false },
        { name: "HWID", value: hwidPrefix(hwidHash), inline: true },
        this.hiddenNetworkField(),
        { name: "Reason", value: payload.message ?? payload.type, inline: false }
      ]
    });

    if (failures >= 5) {
      await this.webhookService.sendAudit({
        title: "Suspicious Activity",
        color: 0xFEE75C,
        description: `Five or more failed attempts detected for HWID ${hwidPrefix(hwidHash)}.`
      });
    }

    return { alerted: true };
  }

  async resetHwid(discordId: string, verificationCode: string | undefined): Promise<{ success: boolean; message: string; resetCount: number; verificationCode: string | null }> {
    if (!verificationCode || verificationCode.trim().length === 0) {
      const code = randomUUID().slice(0, 6).toUpperCase();
      await this.hwidService.createResetRequest(discordId, code);
      return {
        success: true,
        message: "HWID reset request created",
        resetCount: 0,
        verificationCode: code
      };
    }

    const matches = await this.hwidService.hasMatchingPendingRequest(discordId, verificationCode.trim().toUpperCase());
    if (!matches) {
      return {
        success: false,
        message: "Invalid verification code",
        resetCount: 0,
        verificationCode: null
      };
    }

    const approved = await this.hwidService.approveReset(discordId, "self-service");
    if (!approved.approved) {
      return {
        success: false,
        message: "HWID reset limit reached",
        resetCount: 0,
        verificationCode: null
      };
    }
    return {
      success: true,
      message: "HWID reset approved",
      resetCount: 1,
      verificationCode: null
    };
  }

  private async createSession(
    userId: string,
    discordId: string | null,
    rank: string,
    ipHash: string,
    deviceId: string,
    devicePublicKey: string
  ): Promise<{ token: string; sessionId: string }> {
    await this.invalidateSessions(userId);

    const sessionId = randomUUID();
    const signed = await this.tokenService.issueSessionToken({
      sessionId,
      userId,
      discordId,
      rank
    });
    const absoluteExpiresAt = new Date(Date.now() + env.SESSION_ABSOLUTE_HOURS * 60 * 60 * 1000);

    await pool.query(
      `INSERT INTO sessions (
        session_id, user_id, token_id, created_at, expires_at, absolute_expires_at, last_seen, ip_hash, is_active, device_id_hash, device_public_key
      ) VALUES ($1, $2, $3, NOW(), $4, $5, NOW(), $6, TRUE, $7, $8)`,
      [
        sessionId,
        userId,
        hashSessionToken(signed.token),
        signed.expiresAt,
        absoluteExpiresAt,
        ipHash,
        hashDeviceId(deviceId),
        devicePublicKey
      ]
    );

    return { token: signed.token, sessionId };
  }

  private async rotateSession(
    sessionId: string,
    userId: string,
    discordId: string | null,
    rank: string,
    ipHash: string,
    deviceId: string,
    devicePublicKey: string,
    absoluteExpiresAt: Date | null
  ): Promise<{ token: string }> {
    const signed = await this.tokenService.issueSessionToken({
      sessionId,
      userId,
      discordId,
      rank
    });

    await pool.query(
      `UPDATE sessions
       SET token_id = $2,
           expires_at = $3,
           absolute_expires_at = COALESCE(absolute_expires_at, $4),
           last_seen = NOW(),
           ip_hash = $5,
           device_id_hash = $6,
           device_public_key = $7
       WHERE session_id = $1`,
      [
        sessionId,
        hashSessionToken(signed.token),
        signed.expiresAt,
        absoluteExpiresAt,
        ipHash,
        hashDeviceId(deviceId),
        devicePublicKey
      ]
    );

    return { token: signed.token };
  }

  private async invalidateSessions(userId: string): Promise<void> {
    await pool.query("UPDATE sessions SET is_active = FALSE WHERE user_id = $1", [userId]);
  }

  private resolveExpiry(keyType: KeyType, durationDays: number | null): Date | null {
    if (keyType === "LIFETIME") {
      return null;
    }

    const expiry = new Date();
    expiry.setUTCDate(expiry.getUTCDate() + (durationDays ?? 30));
    return expiry;
  }

  private failure(state: AuthState, message: string): AuthResult {
    return {
      state,
      user: null,
      token: null,
      message,
      expiry: null,
      sessionId: null
    };
  }

  private resolveLicenseUser(
    users: AuthenticatedUserRecord[],
    incomingHwidHash: string,
    assignedDiscordId: string | null,
    activatedUserId: string | null
  ): AuthenticatedUserRecord | null {
    if (!users.length) {
      return null;
    }

    return [...users].sort((left, right) => {
      const scoreDelta = this.scoreLicenseUser(right, incomingHwidHash, assignedDiscordId, activatedUserId)
        - this.scoreLicenseUser(left, incomingHwidHash, assignedDiscordId, activatedUserId);
      if (scoreDelta !== 0) {
        return scoreDelta;
      }

      const rightLastLogin = right.last_login?.getTime() ?? 0;
      const leftLastLogin = left.last_login?.getTime() ?? 0;
      if (rightLastLogin !== leftLastLogin) {
        return rightLastLogin - leftLastLogin;
      }

      return (right.created_at?.getTime() ?? 0) - (left.created_at?.getTime() ?? 0);
    })[0];
  }

  private scoreLicenseUser(
    user: AuthenticatedUserRecord,
    incomingHwidHash: string,
    assignedDiscordId: string | null,
    activatedUserId: string | null
  ): number {
    let score = 0;

    if (user.hwid === incomingHwidHash) {
      score += 1000;
    } else if (!user.hwid) {
      score += 800;
    }

    if (assignedDiscordId && user.discord_id === assignedDiscordId) {
      score += 200;
    }

    if (activatedUserId && user.id === activatedUserId) {
      score += 120;
    }

    if (user.discord_id) {
      score += 25;
    }

    if (!user.is_banned) {
      score += 50;
    } else {
      score -= 500;
    }

    if (!user.expiry || user.expiry.getTime() > Date.now()) {
      score += 25;
    } else {
      score -= 100;
    }

    score += Math.min(user.login_count, 20);
    if (user.last_login) {
      score += 10;
    }

    return score;
  }
}
