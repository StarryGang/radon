import { Router } from "express";
import { z } from "zod";
import { adminAuth } from "../middleware/adminAuth.js";
import { AuthState, KeyType, Rank } from "../models/contracts.js";
import { HWIDService } from "../services/HWIDService.js";
import { KeyService } from "../services/KeyService.js";
import { LogService } from "../services/LogService.js";
import { UserService } from "../services/UserService.js";
import { WebhookService } from "../services/WebhookService.js";
import { respondError, respondOk } from "../utils/api.js";
import { hashIpPrefix, hashLicenseKey } from "../utils/crypto.js";

const router = Router();
const keyService = new KeyService();
const userService = new UserService();
const logService = new LogService();
const hwidService = new HWIDService();
const webhookService = new WebhookService();
const MONTHLY_DURATION_DAYS = 30;
const TRIAL_DURATION_DAYS = 3;

router.use(adminAuth);

const keyTypeSchema = z.nativeEnum(KeyType);
const rankSchema = z.nativeEnum(Rank);

const keyRequestSchema = z.object({
  rank: rankSchema.default(Rank.USER),
  type: keyTypeSchema,
  qty: z.coerce.number().int().min(1).max(50).default(1),
  createdByDiscordId: z.string().min(1)
});

const userLifecycleSchema = z.object({
  discordId: z.string().min(1),
  discordTag: z.string().min(1),
  username: z.string().min(1),
  rank: rankSchema.default(Rank.USER),
  type: keyTypeSchema,
  createdByDiscordId: z.string().min(1)
});

const trialRequestSchema = z.object({
  discordId: z.string().min(1),
  discordTag: z.string().min(1),
  username: z.string().min(1),
  createdByDiscordId: z.string().min(1),
  note: z.string().trim().min(1).max(200).optional()
});

const redeemSchema = z.object({
  key: z.string().min(1),
  discordId: z.string().min(1),
  discordTag: z.string().min(1),
  username: z.string().min(1)
});

async function buildUserAccessPayload(discordId: string) {
  const user = await userService.getByDiscordId(discordId);
  if (!user) {
    return null;
  }

  const keyRecord = user.license_key ? await keyService.getByHash(user.license_key) : null;
  return {
    ...userService.toUserData(user),
    plainKey: keyRecord ? keyService.toAdminView(keyRecord).plain_key : null,
    keyStatus: keyRecord ? (keyRecord.is_revoked ? "REVOKED" : keyRecord.is_used ? "USED" : "UNUSED") : "UNKNOWN"
  };
}

function resolveRedeemLicenseUser(input: {
  users: Awaited<ReturnType<UserService["listByLicenseKeyHash"]>>;
  discordId: string;
  activatedUserId: string | null;
}) {
  const { users, discordId, activatedUserId } = input;
  if (!users.length) {
    return null;
  }

  return [...users].sort((left, right) => {
    const score = (user: (typeof users)[number]) => {
      let value = 0;

      if (user.discord_id === discordId) {
        value += 1000;
      } else if (!user.discord_id) {
        value += 700;
      }

      if (activatedUserId && user.id === activatedUserId) {
        value += 120;
      }

      if (!user.is_banned) {
        value += 50;
      } else {
        value -= 500;
      }

      if (!user.expiry || user.expiry.getTime() > Date.now()) {
        value += 25;
      } else {
        value -= 100;
      }

      value += Math.min(user.login_count, 20);
      if (user.last_login) {
        value += 10;
      }

      return value;
    };

    const rightScore = score(right);
    const leftScore = score(left);
    if (rightScore !== leftScore) {
      return rightScore - leftScore;
    }

    const rightLastLogin = right.last_login?.getTime() ?? 0;
    const leftLastLogin = left.last_login?.getTime() ?? 0;
    if (rightLastLogin !== leftLastLogin) {
      return rightLastLogin - leftLastLogin;
    }

    return (right.created_at?.getTime() ?? 0) - (left.created_at?.getTime() ?? 0);
  })[0];
}

async function provisionAssignedLicense(input: {
  discordId: string;
  discordTag: string;
  username: string;
  rank: Rank;
  type: KeyType;
  durationDays: number | null;
  createdByDiscordId: string;
  note?: string;
}) {
  const existing = await userService.getByDiscordId(input.discordId);
  if (existing?.is_banned) {
    return { ok: false as const, code: "BANNED", message: existing.ban_reason ?? "This user is banned", status: 403 };
  }

  if (existing?.license_key) {
    return {
      ok: false as const,
      code: "ACCOUNT_ALREADY_LINKED",
      message: "This Discord account is already linked to a license",
      status: 409
    };
  }

  const generated = await keyService.generateKeys(
    input.rank,
    input.type,
    input.durationDays,
    1,
    input.createdByDiscordId
  );

  const plainKey = generated.keys[0];
  await keyService.assignKey(plainKey, input.discordId, input.username);

  let user = await userService.createAssignedUser({
    discordId: input.discordId,
    discordTag: input.discordTag,
    username: input.username,
    rank: input.rank,
    keyType: input.type,
    expiry: null,
    licenseKeyHash: hashLicenseKey(plainKey)
  });

  if (input.note) {
    user = await userService.addNote(input.discordId, input.note) ?? user;
  }

  return {
    ok: true as const,
    plainKey,
    durationDays: generated.durationDays,
    user
  };
}

router.post("/genkey", async (request, response) => {
  const parsed = keyRequestSchema.safeParse(request.body);
  if (!parsed.success) {
    return respondError(response, "BAD_REQUEST", parsed.error.message, 400);
  }

  const result = await keyService.generateKeys(
    parsed.data.rank,
    parsed.data.type,
    parsed.data.type === KeyType.LIFETIME ? null : MONTHLY_DURATION_DAYS,
    parsed.data.qty,
    parsed.data.createdByDiscordId
  );

  return respondOk(response, result, "KEYS_GENERATED");
});

router.post("/adduser", async (request, response) => {
  const parsed = userLifecycleSchema.safeParse(request.body);
  if (!parsed.success) {
    return respondError(response, "BAD_REQUEST", parsed.error.message, 400);
  }

  const provisioned = await provisionAssignedLicense({
    discordId: parsed.data.discordId,
    discordTag: parsed.data.discordTag,
    username: parsed.data.username,
    rank: parsed.data.rank,
    type: parsed.data.type,
    durationDays: parsed.data.type === KeyType.LIFETIME ? null : MONTHLY_DURATION_DAYS,
    createdByDiscordId: parsed.data.createdByDiscordId
  });

  if (!provisioned.ok) {
    return respondError(response, provisioned.code, provisioned.message, provisioned.status);
  }

  return respondOk(response, {
    key: provisioned.plainKey,
    user: userService.toUserData(provisioned.user)
  }, "USER_ADDED");
});

router.post("/trial", async (request, response) => {
  const parsed = trialRequestSchema.safeParse(request.body);
  if (!parsed.success) {
    return respondError(response, "BAD_REQUEST", parsed.error.message, 400);
  }

  const note = `[TRIAL] ${parsed.data.note?.trim() || `3-day media trial issued by ${parsed.data.createdByDiscordId}`}`;
  const provisioned = await provisionAssignedLicense({
    discordId: parsed.data.discordId,
    discordTag: parsed.data.discordTag,
    username: parsed.data.username,
    rank: Rank.USER,
    type: KeyType.MONTHLY,
    durationDays: TRIAL_DURATION_DAYS,
    createdByDiscordId: parsed.data.createdByDiscordId,
    note
  });

  if (!provisioned.ok) {
    return respondError(response, provisioned.code, provisioned.message, provisioned.status);
  }

  await webhookService.sendAudit({
    title: "Trial Issued",
    color: 0x57F287,
    fields: [
      { name: "User", value: `${parsed.data.username} (${parsed.data.discordId})`, inline: false },
      { name: "Duration", value: `${TRIAL_DURATION_DAYS} days`, inline: true },
      { name: "Granted By", value: parsed.data.createdByDiscordId, inline: true },
      { name: "Note", value: parsed.data.note?.trim() || "No staff note provided.", inline: false }
    ]
  }).catch(() => undefined);

  return respondOk(response, {
    key: provisioned.plainKey,
    trialDays: TRIAL_DURATION_DAYS,
    user: userService.toUserData(provisioned.user)
  }, "TRIAL_ISSUED");
});

router.post("/redeem", async (request, response) => {
  const parsed = redeemSchema.safeParse(request.body);
  if (!parsed.success) {
    return respondError(response, "BAD_REQUEST", parsed.error.message, 400);
  }

  const normalizedKey = parsed.data.key.trim();
  const key = await keyService.lookupKey(normalizedKey);
  if (!key) {
    return respondError(response, "INVALID_KEY", "License key not found", 404);
  }

  if (key.is_revoked) {
    return respondError(response, "KEY_REVOKED", "This license key has been revoked", 400);
  }

  if (key.assigned_discord_id && key.assigned_discord_id !== parsed.data.discordId) {
    return respondError(response, "KEY_ALREADY_CLAIMED", "This key is already linked to another Discord account", 409);
  }

  const existingByDiscord = await userService.getByDiscordId(parsed.data.discordId);
  if (existingByDiscord?.license_key && existingByDiscord.license_key !== key.key_hash) {
    return respondError(response, "ACCOUNT_ALREADY_LINKED", "Your Discord account is already linked to a different license", 409);
  }

  const existingByLicense = resolveRedeemLicenseUser({
    users: await userService.listByLicenseKeyHash(key.key_hash),
    discordId: parsed.data.discordId,
    activatedUserId: key.activated_by_user_id
  });
  if (existingByLicense?.discord_id && existingByLicense.discord_id !== parsed.data.discordId) {
    return respondError(response, "KEY_ALREADY_CLAIMED", "This key is already linked to another Discord account", 409);
  }

  if (existingByLicense?.is_banned) {
    return respondError(response, "BANNED", existingByLicense.ban_reason ?? "This license is banned", 403);
  }

  const user = existingByLicense
    ? await userService.attachDiscordIdentity({
        userId: existingByLicense.id,
        discordId: parsed.data.discordId,
        discordTag: parsed.data.discordTag,
        username: parsed.data.username,
        rank: key.rank,
        keyType: key.key_type,
        licenseKeyHash: key.key_hash
      })
    : await userService.createAssignedUser({
        discordId: parsed.data.discordId,
        discordTag: parsed.data.discordTag,
        username: parsed.data.username,
        rank: key.rank,
        keyType: key.key_type,
        expiry: null,
        licenseKeyHash: key.key_hash
      });

  await keyService.assignKey(normalizedKey, parsed.data.discordId, parsed.data.username);
  await webhookService.sendAudit({
    title: "Discord Key Redeemed",
    color: 0x5865F2,
    fields: [
      { name: "User", value: `${parsed.data.username} (${parsed.data.discordId})`, inline: false },
      { name: "Rank", value: key.rank, inline: true },
      { name: "Plan", value: key.key_type === KeyType.LIFETIME ? "♾️ Lifetime" : `Monthly (${key.duration_days ?? 30} days)`, inline: true },
      { name: "Activated", value: key.is_used ? "Yes" : "Not yet", inline: true }
    ]
  });

  return respondOk(response, {
    user: userService.toUserData(user),
    keyType: key.key_type,
    rank: key.rank,
    durationDays: key.duration_days,
    alreadyActivated: key.is_used
  }, "REDEEMED");
});

router.post("/ban", async (request, response) => {
  const schema = z.object({
    discord_id: z.string().min(1),
    reason: z.string().min(1),
    bannedBy: z.string().min(1).optional()
  });
  const parsed = schema.safeParse(request.body);
  if (!parsed.success) {
    return respondError(response, "BAD_REQUEST", parsed.error.message, 400);
  }

  const user = await userService.setBanState(parsed.data.discord_id, true, parsed.data.reason, parsed.data.bannedBy ?? "staff");
  if (!user) {
    return respondError(response, "NOT_FOUND", "User not found", 404);
  }
  await webhookService.sendAudit({
    title: "User Banned",
    color: 0xED4245,
    fields: [
      { name: "Discord ID", value: parsed.data.discord_id, inline: true },
      { name: "Reason", value: parsed.data.reason, inline: false }
    ]
  });
  return respondOk(response, { discordId: parsed.data.discord_id, banned: true, reason: parsed.data.reason }, "BANNED");
});

router.post("/unban", async (request, response) => {
  const schema = z.object({ discord_id: z.string().min(1) });
  const parsed = schema.safeParse(request.body);
  if (!parsed.success) {
    return respondError(response, "BAD_REQUEST", parsed.error.message, 400);
  }

  const user = await userService.setBanState(parsed.data.discord_id, false, null, null);
  if (!user) {
    return respondError(response, "NOT_FOUND", "User not found", 404);
  }
  await webhookService.sendAudit({
    title: "User Unbanned",
    color: 0x3BA55D,
    fields: [{ name: "Discord ID", value: parsed.data.discord_id }]
  });
  return respondOk(response, { discordId: parsed.data.discord_id, unbanned: true }, "UNBANNED");
});

router.post("/addtime", async (request, response) => {
  const schema = z.object({ discord_id: z.string().min(1), days: z.coerce.number().int().positive() });
  const parsed = schema.safeParse(request.body);
  if (!parsed.success) {
    return respondError(response, "BAD_REQUEST", parsed.error.message, 400);
  }
  const user = await userService.addTime(parsed.data.discord_id, parsed.data.days);
  if (!user) {
    return respondError(response, "NOT_FOUND", "User not found", 404);
  }
  return respondOk(response, userService.toUserData(user), "TIME_ADDED");
});

router.post("/removetime", async (request, response) => {
  const schema = z.object({ discord_id: z.string().min(1), days: z.coerce.number().int().positive() });
  const parsed = schema.safeParse(request.body);
  if (!parsed.success) {
    return respondError(response, "BAD_REQUEST", parsed.error.message, 400);
  }
  const user = await userService.removeTime(parsed.data.discord_id, parsed.data.days);
  if (!user) {
    return respondError(response, "NOT_FOUND", "User not found", 404);
  }
  return respondOk(response, userService.toUserData(user), "TIME_REMOVED");
});

router.post("/setrank", async (request, response) => {
  const schema = z.object({ discord_id: z.string().min(1), rank: rankSchema });
  const parsed = schema.safeParse(request.body);
  if (!parsed.success) {
    return respondError(response, "BAD_REQUEST", parsed.error.message, 400);
  }
  const user = await userService.setRank(parsed.data.discord_id, parsed.data.rank);
  if (!user) {
    return respondError(response, "NOT_FOUND", "User not found", 404);
  }
  return respondOk(response, userService.toUserData(user), "RANK_UPDATED");
});

router.post("/setexpiry", async (request, response) => {
  const schema = z.object({
    discord_id: z.string().min(1),
    type: keyTypeSchema.optional(),
    expiry: z.string().datetime().nullable().optional()
  });
  const parsed = schema.safeParse(request.body);
  if (!parsed.success) {
    return respondError(response, "BAD_REQUEST", parsed.error.message, 400);
  }
  if (parsed.data.type !== KeyType.LIFETIME && !parsed.data.expiry) {
    return respondError(response, "EXPIRY_REQUIRED", "expiry is required for monthly plans", 400);
  }
  const user = await userService.setExpiry(
    parsed.data.discord_id,
    parsed.data.type === KeyType.LIFETIME || !parsed.data.expiry ? null : new Date(parsed.data.expiry),
    parsed.data.type
  );
  if (!user) {
    return respondError(response, "NOT_FOUND", "User not found", 404);
  }
  return respondOk(response, userService.toUserData(user), "EXPIRY_UPDATED");
});

router.post("/revoke", async (request, response) => {
  const schema = z.object({ key: z.string().optional(), discord_id: z.string().optional() });
  const parsed = schema.safeParse(request.body);
  if (!parsed.success || (!parsed.data.key && !parsed.data.discord_id)) {
    return respondError(response, "BAD_REQUEST", "key or discord_id is required", 400);
  }

  if (parsed.data.key) {
    const revoked = await keyService.revokeKey(parsed.data.key);
    if (!revoked) {
      return respondError(response, "NOT_FOUND", "Key not found", 404);
    }
    return respondOk(response, { revoked: true, target: parsed.data.key, type: "KEY" }, "REVOKED");
  }

  await keyService.revokeByUser(parsed.data.discord_id as string);
  return respondOk(response, { revoked: true, target: parsed.data.discord_id, type: "USER" }, "REVOKED");
});

router.post("/removeuser", async (request, response) => {
  const schema = z.object({ discord_id: z.string().min(1) });
  const parsed = schema.safeParse(request.body);
  if (!parsed.success) {
    return respondError(response, "BAD_REQUEST", parsed.error.message, 400);
  }
  const removed = await userService.removeUser(parsed.data.discord_id);
  if (!removed.removed) {
    return respondError(response, "NOT_FOUND", "User not found", 404);
  }
  await keyService.revokeByUser(parsed.data.discord_id);
  return respondOk(response, { removed: true }, "USER_REMOVED");
});

router.post("/addnote", async (request, response) => {
  const schema = z.object({ discord_id: z.string().min(1), note: z.string().min(1) });
  const parsed = schema.safeParse(request.body);
  if (!parsed.success) {
    return respondError(response, "BAD_REQUEST", parsed.error.message, 400);
  }
  const user = await userService.addNote(parsed.data.discord_id, parsed.data.note);
  if (!user) {
    return respondError(response, "NOT_FOUND", "User not found", 404);
  }
  return respondOk(response, user.notes, "NOTE_ADDED");
});

router.post("/warn", async (request, response) => {
  const schema = z.object({ discord_id: z.string().min(1), reason: z.string().min(1) });
  const parsed = schema.safeParse(request.body);
  if (!parsed.success) {
    return respondError(response, "BAD_REQUEST", parsed.error.message, 400);
  }
  const user = await userService.addNote(parsed.data.discord_id, `[WARN] ${parsed.data.reason}`);
  if (!user) {
    return respondError(response, "NOT_FOUND", "User not found", 404);
  }
  return respondOk(response, user.notes, "WARN_ADDED");
});

router.post("/transfer", async (request, response) => {
  const schema = z.object({
    from_discord_id: z.string().min(1),
    to_discord_id: z.string().min(1),
    to_discord_tag: z.string().min(1),
    to_username: z.string().min(1)
  });
  const parsed = schema.safeParse(request.body);
  if (!parsed.success) {
    return respondError(response, "BAD_REQUEST", parsed.error.message, 400);
  }
  const result = await userService.transferLicense(
    parsed.data.from_discord_id,
    parsed.data.to_discord_id,
    parsed.data.to_discord_tag,
    parsed.data.to_username
  );
  return respondOk(response, result, result.transferred ? "TRANSFERRED" : "TRANSFER_FAILED");
});

router.post("/approvehwid", async (request, response) => {
  const schema = z.object({ discord_id: z.string().min(1), reviewed_by: z.string().min(1) });
  const parsed = schema.safeParse(request.body);
  if (!parsed.success) {
    return respondError(response, "BAD_REQUEST", parsed.error.message, 400);
  }
  const result = await hwidService.approveReset(parsed.data.discord_id, parsed.data.reviewed_by);
  return respondOk(response, result, result.approved ? "HWID_APPROVED" : "HWID_APPROVE_FAILED");
});

router.post("/denyhwid", async (request, response) => {
  const schema = z.object({ discord_id: z.string().min(1), reviewed_by: z.string().min(1), reason: z.string().min(1) });
  const parsed = schema.safeParse(request.body);
  if (!parsed.success) {
    return respondError(response, "BAD_REQUEST", parsed.error.message, 400);
  }
  const result = await hwidService.denyReset(parsed.data.discord_id, parsed.data.reviewed_by, parsed.data.reason);
  return respondOk(response, result, result.denied ? "HWID_DENIED" : "HWID_DENY_FAILED");
});

router.get("/stats", async (_request, response) => {
  const stats = await userService.getStats();
  return respondOk(response, stats, "STATS");
});

router.get("/logs/:discordId", async (request, response) => {
  const page = Number(request.query.page ?? 1);
  const pageSize = Number(request.query.pageSize ?? 25);
  const logs = await logService.getLogsForDiscordId(request.params.discordId, page, pageSize);
  return respondOk(response, logs, "LOGS");
});

router.get("/notes/:discordId", async (request, response) => {
  const user = await userService.getByDiscordId(request.params.discordId);
  if (!user) {
    return respondError(response, "NOT_FOUND", "User not found", 404);
  }
  return respondOk(response, user.notes, "NOTES");
});

router.get("/listkeys", async (request, response) => {
  const rank = request.query.rank ? rankSchema.parse(request.query.rank) : null;
  const status = typeof request.query.status === "string" ? request.query.status as "unused" | "used" | "revoked" : null;
  const type = request.query.type ? keyTypeSchema.parse(request.query.type) : null;
  const limit = request.query.limit ? Number(request.query.limit) : 50;
  const keys = await keyService.listKeys({ rank, status, keyType: type, limit });
  return respondOk(response, keys.map((key) => keyService.toAdminView(key)), "KEY_LIST");
});

router.get("/lookupkey/:key", async (request, response) => {
  const key = await keyService.lookupKey(request.params.key);
  if (!key) {
    return respondError(response, "NOT_FOUND", "Key not found", 404);
  }
  return respondOk(response, keyService.toAdminView(key), "KEY");
});

router.get("/lookupip/:ipPrefix", async (request, response) => {
  const users = await userService.lookupByIpPrefixHash(hashIpPrefix(request.params.ipPrefix));
  return respondOk(response, users.map((user) => userService.toUserData(user)), "LOOKUP");
});

router.get("/lookuphwid/:prefix", async (request, response) => {
  const users = await userService.lookupByHwidPrefix(request.params.prefix);
  return respondOk(response, users.map((user) => userService.toUserData(user)), "LOOKUP");
});

router.get("/search", async (request, response) => {
  const query = String(request.query.query ?? "");
  const users = await userService.search(query);
  return respondOk(response, users.map((user) => userService.toUserData(user)), "SEARCH");
});

router.get("/alerts", async (request, response) => {
  const limit = Number(request.query.limit ?? 20);
  const alerts = await logService.recentAlerts(limit);
  return respondOk(response, alerts, "ALERTS");
});

router.get("/activity", async (request, response) => {
  const limit = Number(request.query.limit ?? 10);
  const users = await userService.listMostActive(limit);
  return respondOk(response, users.map((user) => userService.toUserData(user)), "ACTIVITY");
});

router.get("/users", async (request, response) => {
  const rank = request.query.rank ? rankSchema.parse(request.query.rank) : null;
  const activeOnly = String(request.query.activeOnly ?? "false") === "true";
  const limit = Number(request.query.limit ?? 250);
  const users = await userService.listUsers({ rank, activeOnly, limit });
  return respondOk(response, users.map((user) => userService.toUserData(user)), "USERS");
});

router.get("/user/:discordId", async (request, response) => {
  const user = await buildUserAccessPayload(request.params.discordId);
  if (!user) {
    return respondError(response, "NOT_FOUND", "User not found", 404);
  }
  return respondOk(response, user, "USER");
});

export default router;
