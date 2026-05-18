import {
  ActionRowBuilder,
  AttachmentBuilder,
  ButtonBuilder,
  ButtonStyle,
  ChatInputCommandInteraction,
  EmbedBuilder,
  Guild,
  Message,
  MessageFlags,
  REST,
  Routes,
  type ColorResolvable,
  type InteractionEditReplyOptions,
  type InteractionReplyOptions
} from "discord.js";
import { allCommandBuilders } from "../commands/index.js";
import { env, splitIds } from "../config/env.js";
import { logger } from "../utils/logger.js";
import type { RuntimeConfig } from "./RuntimeConfigService.js";
import { RuntimeConfigService } from "./RuntimeConfigService.js";
import { RadonApiClient, type RadonUserData } from "./RadonApiClient.js";

type ApiEnvelope<T> = {
  success: boolean;
  data: T | null;
  error: string | null;
  code: string;
  timestamp: number;
};

type RedeemResponse = {
  user: RadonUserData;
  keyType: "MONTHLY" | "LIFETIME";
  rank: string;
  durationDays: number | null;
  alreadyActivated: boolean;
};

type ProvisionedAccessResponse = {
  key: string;
  user: RadonUserData;
  trialDays?: number;
};

type DownloadAccessResult = {
  ok: boolean;
  user: RadonUserData | null;
  message?: string;
};

type RadonKeyRow = {
  plain_key?: string | null;
  key_type: string;
  is_used: boolean;
  is_revoked: boolean;
  assigned_discord_id?: string | null;
  assigned_username?: string | null;
  created_at?: string | number | null;
};

type AlertLogRow = {
  action?: string;
  result?: string;
  reason?: string;
  timestamp?: string | number | null;
  hwid_hash?: string | null;
};

type BotReplyOptions = InteractionReplyOptions & {
  ephemeral?: boolean;
};

type BridgedInteraction = ChatInputCommandInteraction & {
  __radonResponseSent?: boolean;
  __radonReplyBridgeInstalled?: boolean;
};

export class BotCommandHandler {
  private readonly apiClient = new RadonApiClient();
  private currentConfig: RuntimeConfig | null = null;

  constructor(private readonly runtimeConfig = new RuntimeConfigService()) {}

  async registerCommands(): Promise<void> {
    const rest = new REST({ version: "10" }).setToken(env.DISCORD_BOT_TOKEN);
    const commands = allCommandBuilders.map((builder) => builder.toJSON());

    if (env.DISCORD_GUILD_ID) {
      await rest.put(
        Routes.applicationGuildCommands(env.DISCORD_APPLICATION_ID, env.DISCORD_GUILD_ID),
        { body: commands }
      );
      return;
    }

    await rest.put(Routes.applicationCommands(env.DISCORD_APPLICATION_ID), { body: commands });
  }

  async handleMessage(message: Message): Promise<void> {
    if (message.author.bot || !message.guildId) {
      return;
    }

    const config = await this.runtimeConfig.load();
    const member = message.member ?? await message.guild?.members.fetch(message.author.id).catch(() => null);
    if (member && this.isGuildAdminMember(member.roles.cache.map((role) => role.id), config, message.author.id)) {
      return;
    }

    const lockedChannels = [config.redeemChannelId, config.downloadChannelId].filter(Boolean);
    if (!lockedChannels.includes(message.channelId)) {
      return;
    }

    await message.delete().catch(() => null);
  }

  async handleInteraction(interaction: ChatInputCommandInteraction): Promise<void> {
    this.installReplyBridge(interaction);
    const config = await this.runtimeConfig.load();
    this.currentConfig = config;
    this.apiClient.setBaseUrl(config.apiUrl);
    try {
      if (!await this.deferCommandReply(interaction)) {
        return;
      }

      const shouldContinue = await this.enforceChannelPolicy(interaction, config);
      if (!shouldContinue) {
        return;
      }

      switch (interaction.commandName) {
      case "help":
        await this.handleHelp(interaction, config);
        break;
      case "links":
        await this.handleLinks(interaction, config);
        break;
      case "myaccess":
        await this.handleMyAccess(interaction, config);
        break;
      case "mykey":
        await this.handleMyKey(interaction, config);
        break;
      case "myplan":
        await this.handleMyPlan(interaction, config);
        break;
      case "myhwid":
        await this.handleMyHwid(interaction, config);
        break;
      case "redeem":
        await this.handleRedeem(interaction, config);
        break;
      case "download":
        await this.handleDownload(interaction, config);
        break;
      case "userinfo":
      case "lookup":
        await this.requireStaff(interaction, config, true);
        await this.handleUserLookup(interaction);
        break;
      case "adduser":
        await this.requireStaff(interaction, config, false);
        await this.handleAddUser(interaction);
        break;
      case "trial":
        await this.requireStaff(interaction, config, false);
        await this.handleTrial(interaction);
        break;
      case "removeuser":
        await this.requireStaff(interaction, config, false);
        await this.handleMutation(interaction, "/removeuser", { discord_id: this.requiredUser(interaction, "user").id }, "User removed", "License record revoked.");
        break;
      case "ban":
        await this.requireStaff(interaction, config, false);
        await this.handleMutation(interaction, "/ban", {
          discord_id: this.requiredUser(interaction, "user").id,
          reason: interaction.options.getString("reason", true),
          bannedBy: interaction.user.id
        }, "User banned", "Access has been blocked.");
        break;
      case "unban":
        await this.requireStaff(interaction, config, false);
        await this.handleMutation(interaction, "/unban", { discord_id: this.requiredUser(interaction, "user").id }, "User unbanned", "Access restored.");
        break;
      case "warn":
        await this.requireStaff(interaction, config, true);
        await this.handleMutation(interaction, "/warn", {
          discord_id: this.requiredUser(interaction, "user").id,
          reason: interaction.options.getString("reason", true)
        }, "Warning added", "User note updated.");
        break;
      case "notes":
        await this.requireStaff(interaction, config, true);
        await this.handleNotes(interaction);
        break;
      case "addnote":
        await this.requireStaff(interaction, config, true);
        await this.handleMutation(interaction, "/addnote", {
          discord_id: this.requiredUser(interaction, "user").id,
          note: interaction.options.getString("note", true)
        }, "Note added", "User note updated.");
        break;
      case "history":
      case "logs":
        await this.requireStaff(interaction, config, true);
        await this.handleLogs(interaction);
        break;
      case "setrank":
        await this.requireStaff(interaction, config, false);
        await this.handleMutation(interaction, "/setrank", {
          discord_id: this.requiredUser(interaction, "user").id,
          rank: interaction.options.getString("rank", true)
        }, "Rank updated", "User permissions changed.");
        break;
      case "addtime":
        await this.requireStaff(interaction, config, false);
        await this.handleMutation(interaction, "/addtime", {
          discord_id: this.requiredUser(interaction, "user").id,
          days: interaction.options.getInteger("days", true)
        }, "Time added", "Subscription extended.");
        break;
      case "removetime":
        await this.requireStaff(interaction, config, false);
        await this.handleMutation(interaction, "/removetime", {
          discord_id: this.requiredUser(interaction, "user").id,
          days: interaction.options.getInteger("days", true)
        }, "Time removed", "Subscription reduced.");
        break;
      case "setexpiry":
        await this.requireStaff(interaction, config, false);
        await this.handleMutation(interaction, "/setexpiry", {
          discord_id: this.requiredUser(interaction, "user").id,
          type: interaction.options.getString("type", true),
          expiry: interaction.options.getString("date")
        }, "Expiry updated", "Plan details changed.");
        break;
      case "transfer":
        await this.requireStaff(interaction, config, false);
        await this.handleMutation(interaction, "/transfer", {
          from_discord_id: this.requiredUser(interaction, "from_user").id,
          to_discord_id: this.requiredUser(interaction, "to_user").id,
          to_discord_tag: this.requiredUser(interaction, "to_user").tag,
          to_username: this.requiredUser(interaction, "to_user").username
        }, "License transferred", "Ownership updated.");
        break;
      case "checkhwid":
        await this.requireStaff(interaction, config, true);
        await this.handleUserLookup(interaction, true);
        break;
      case "resethwid":
        await this.requireStaff(interaction, config, false);
        await this.handleMutation(interaction, "/approvehwid", {
          discord_id: this.requiredUser(interaction, "user").id,
          reviewed_by: interaction.user.id
        }, "HWID reset", "The binding has been cleared.");
        break;
      case "resethwidrequest":
        await this.handleSelfResetRequest(interaction);
        break;
      case "approvehwid":
        await this.requireStaff(interaction, config, true);
        await this.handleMutation(interaction, "/approvehwid", {
          discord_id: this.requiredUser(interaction, "user").id,
          reviewed_by: interaction.user.id
        }, "HWID reset approved", "Pending request approved.");
        break;
      case "denyhwid":
        await this.requireStaff(interaction, config, true);
        await this.handleMutation(interaction, "/denyhwid", {
          discord_id: this.requiredUser(interaction, "user").id,
          reviewed_by: interaction.user.id,
          reason: interaction.options.getString("reason", true)
        }, "HWID reset denied", "Pending request denied.");
        break;
      case "genkey":
        await this.requireStaff(interaction, config, false);
        await this.handleGenKey(interaction, false);
        break;
      case "bulkgenkeys":
        await this.requireStaff(interaction, config, false);
        await this.handleGenKey(interaction, true);
        break;
      case "listkeys":
        await this.requireStaff(interaction, config, true);
        await this.handleListKeys(interaction);
        break;
      case "revokekey":
        await this.requireStaff(interaction, config, false);
        await this.handleMutation(interaction, "/revoke", { key: interaction.options.getString("key", true) }, "Key revoked", "Key can no longer be used.");
        break;
      case "lookupkey":
        await this.requireStaff(interaction, config, true);
        await this.handleLookupKey(interaction);
        break;
      case "users":
        await this.requireStaff(interaction, config, true);
        await this.handleUsers(interaction);
        break;
      case "lookupip":
        await this.requireStaff(interaction, config, true);
        await this.handleSimpleGet(interaction, `/lookupip/${encodeURIComponent(interaction.options.getString("ip_prefix", true))}`, "IP Lookup");
        break;
      case "lookuphwid":
        await this.requireStaff(interaction, config, true);
        await this.handleSimpleGet(interaction, `/lookuphwid/${encodeURIComponent(interaction.options.getString("hwid_prefix", true))}`, "HWID Lookup");
        break;
      case "search":
        await this.requireStaff(interaction, config, true);
        await this.handleSimpleGet(interaction, `/search?query=${encodeURIComponent(interaction.options.getString("query", true))}`, "Search");
        break;
      case "stats":
        await this.requireStaff(interaction, config, true);
        await this.handleStats(interaction);
        break;
      case "botstatus":
        await this.requireStaff(interaction, config, true);
        await this.handleBotStatus(interaction);
        break;
      case "alertlog":
        await this.requireStaff(interaction, config, true);
        await this.handleAlertLog(interaction);
        break;
      case "activity":
        await this.requireStaff(interaction, config, true);
        await this.handleSimpleGet(interaction, "/activity?limit=10", "Activity");
        break;
      case "announce":
        await this.requireStaff(interaction, config, false);
        await this.handleAnnounce(interaction);
        break;
      case "dm":
        await this.requireStaff(interaction, config, false);
        await this.handleDirectMessage(interaction);
        break;
      case "massban":
        await this.requireStaff(interaction, config, false);
        await this.handleMassBan(interaction);
        break;
      case "config":
        await this.requireOwner(interaction);
        await this.handleConfig(interaction);
        break;
      case "jarlink":
        await this.requireStaff(interaction, config, false);
        await this.handleJarLink(interaction);
        break;
      case "reload":
        await this.requireOwner(interaction);
        await this.runtimeConfig.reload();
        await interaction.reply({ ephemeral: true, embeds: [this.embed("Reloaded", "Bot configuration reloaded.", 0x57F287)] });
        break;
        default:
          await interaction.reply({ ephemeral: true, embeds: [this.embed("Unknown Command", interaction.commandName, 0xED4245)] });
      }
    } catch (error) {
      if (!this.hasSentResponse(interaction)) {
        await interaction.reply({ ephemeral: true, embeds: [this.embed("Command failed", error instanceof Error ? error.message : "Unknown error", 0xED4245)] });
      }

      if (!this.isStaleInteractionError(error) && error instanceof Error && error.message !== "OWNER_ONLY" && error.message !== "PERMISSION_DENIED" && error.message !== "GUILD_ONLY") {
        logger.error(`Command ${interaction.commandName} failed: ${error.stack ?? error.message}`);
      }
    }
  }

  private installReplyBridge(interaction: ChatInputCommandInteraction): void {
    const bridgedInteraction = interaction as BridgedInteraction;
    if (bridgedInteraction.__radonReplyBridgeInstalled) {
      return;
    }

    bridgedInteraction.__radonReplyBridgeInstalled = true;
    const rawReply = interaction.reply.bind(interaction);

    interaction.reply = (async (options: string | BotReplyOptions) => {
      const normalized = this.normalizeReplyOptions(
        typeof options === "string" ? { content: options } : options
      );

      try {
        if (interaction.deferred || interaction.replied) {
          const response = await interaction.editReply(normalized.edit);
          bridgedInteraction.__radonResponseSent = true;
          return response as never;
        }

        const response = await rawReply(normalized.reply);
        bridgedInteraction.__radonResponseSent = true;
        return response;
      } catch (error) {
        if (this.isStaleInteractionError(error)) {
          logger.warn(`Discarded stale Discord interaction reply for /${interaction.commandName}`);
          return undefined as never;
        }

        throw error;
      }
    }) as typeof interaction.reply;
  }

  private normalizeReplyOptions(options: BotReplyOptions): {
    reply: InteractionReplyOptions;
    edit: InteractionEditReplyOptions;
  } {
    const { ephemeral, flags, ...rest } = options;
    const reply: InteractionReplyOptions = { ...rest };
    if (flags !== undefined) {
      reply.flags = flags;
    }
    if (ephemeral) {
      reply.flags = MessageFlags.Ephemeral;
    }

    const edit: InteractionEditReplyOptions = { ...rest };
    return { reply, edit };
  }

  private async deferCommandReply(interaction: ChatInputCommandInteraction): Promise<boolean> {
    if (interaction.deferred || interaction.replied) {
      return true;
    }

    try {
      await interaction.deferReply({ flags: MessageFlags.Ephemeral });
      return true;
    } catch (error) {
      if (this.isStaleInteractionError(error)) {
        logger.warn(`Discarded stale Discord interaction defer for /${interaction.commandName}`);
        return false;
      }

      throw error;
    }
  }

  private hasSentResponse(interaction: ChatInputCommandInteraction): boolean {
    return Boolean((interaction as BridgedInteraction).__radonResponseSent);
  }

  private isStaleInteractionError(error: unknown): boolean {
    if (!error || typeof error !== "object") {
      return false;
    }

    const apiError = error as { code?: number; message?: string };
    return apiError.code === 10062 || apiError.message === "Unknown interaction";
  }

  private async handleUserLookup(interaction: ChatInputCommandInteraction, hwidOnly = false): Promise<void> {
    const user = this.requiredUser(interaction, "user");
    const result = await this.apiClient.adminGet<RadonUserData>(`/user/${user.id}`);
    if (!result.success || !result.data) {
      await interaction.reply({ ephemeral: true, embeds: [this.embed("Lookup failed", result.error ?? "User not found", 0xED4245)] });
      return;
    }

    const data = result.data;
    const embed = this.embed(hwidOnly ? "HWID Check" : "User Info", `${user.tag}`, 0x5865F2)
      .addFields(
        { name: "Plan", value: this.formatPlanLabel(data.keyType, data.expiry), inline: true },
        { name: "Expiry", value: this.formatExpiry(data), inline: true },
        { name: "Status", value: this.resolveAccessStatus(data), inline: true },
        { name: "HWID", value: data.hwid || "Unbound", inline: true },
        { name: "Logins", value: String(data.loginCount), inline: true },
      );

    if (!hwidOnly) {
      embed.addFields(
        { name: "Key", value: this.formatPlainKey(data.plainKey), inline: false },
        { name: "Key Status", value: data.keyStatus ?? "UNKNOWN", inline: true }
      );
    }

    await interaction.reply({ ephemeral: true, embeds: [embed] });
  }

  private async handleHelp(interaction: ChatInputCommandInteraction, config: RuntimeConfig): Promise<void> {
    const access = await this.getAccessFlags(interaction, config);
    const userCommands = [
      "`/redeem` redeem your key",
      "`/download` get the current approved jar",
      "`/myaccess` show your linked account details",
      "`/mykey` show your linked key",
      "`/myplan` show your plan and expiry",
      "`/myhwid` show your HWID bind status",
      "`/links` show the important Radon channels"
    ];
    const staffCommands = [
      "`/users` browse users with filters",
      "`/lookup` and `/userinfo` inspect a user",
      "`/genkey`, `/adduser`, `/trial`, `/addtime` manage access",
      "`/jarlink`, `/config`, `/reload` manage bot setup",
      "`/stats`, `/botstatus`, `/alertlog`, `/activity` review system health"
    ];

    const embed = this.embed("Radon Bot Help", "Quick command guide for this server.", 0x5865F2)
      .addFields(
        { name: "User Commands", value: userCommands.join("\n"), inline: false },
        {
          name: "Important Channels",
          value: `Redeem: ${this.formatChannel(config.redeemChannelId)}\nDownload: ${this.formatChannel(config.downloadChannelId)}`,
          inline: false
        }
      );

    if (access.isAdmin || access.isMod) {
      embed.addFields({ name: "Staff Commands", value: staffCommands.join("\n"), inline: false });
    }

    await interaction.reply({ ephemeral: true, embeds: [embed] });
  }

  private async handleLinks(interaction: ChatInputCommandInteraction, config: RuntimeConfig): Promise<void> {
    const embed = this.embed("Radon Links", "Current server flow for redeeming and downloading the client.", 0x5865F2)
      .addFields(
        { name: "Redeem", value: this.formatChannel(config.redeemChannelId), inline: true },
        { name: "Download", value: this.formatChannel(config.downloadChannelId), inline: true },
        { name: "Updates", value: this.formatChannel(config.generalChannelId), inline: true },
        { name: "Jar Status", value: config.jarDownloadUrl ? "Configured" : "Not configured yet", inline: true },
        { name: "Logs", value: this.formatChannel(config.logsChannelId), inline: true },
        { name: "Alerts", value: this.formatChannel(config.alertsChannelId), inline: true }
      );

    await interaction.reply({ ephemeral: true, embeds: [embed] });
  }

  private async handleMyAccess(interaction: ChatInputCommandInteraction, config: RuntimeConfig): Promise<void> {
    const result = await this.apiClient.adminGet<RadonUserData>(`/user/${interaction.user.id}`);
    if (!result.success || !result.data) {
      await interaction.reply({
        ephemeral: true,
        embeds: [
          this.embed(
            "No linked access",
            `No redeemed Radon account is linked to this Discord user yet. Use /redeem in ${this.formatChannel(config.redeemChannelId)} first.`,
            0xFEE75C
          )
        ]
      });
      return;
    }

    const user = result.data;
    const embed = this.embed("My Access", `${interaction.user.tag}`, 0x57F287)
      .addFields(
        { name: "Plan", value: this.formatPlanLabel(user.keyType, user.expiry), inline: true },
        { name: "Expiry", value: this.formatExpiry(user), inline: true },
        { name: "Status", value: this.resolveAccessStatus(user), inline: true },
        { name: "Key", value: this.formatPlainKey(user.plainKey), inline: false },
        { name: "HWID", value: this.maskHwid(user.hwid), inline: true },
        { name: "Logins", value: String(user.loginCount), inline: true },
        { name: "Last Login", value: this.formatDateTime(user.lastLogin), inline: true }
      );

    await interaction.reply({ ephemeral: true, embeds: [embed] });
  }

  private async handleMyKey(interaction: ChatInputCommandInteraction, config: RuntimeConfig): Promise<void> {
    const result = await this.apiClient.adminGet<RadonUserData>(`/user/${interaction.user.id}`);
    if (!result.success || !result.data) {
      await interaction.reply({
        ephemeral: true,
        embeds: [
          this.embed(
            "No linked key",
            `No redeemed Radon account is linked to this Discord user yet. Use /redeem in ${this.formatChannel(config.redeemChannelId)} first.`,
            0xFEE75C
          )
        ]
      });
      return;
    }

    const user = result.data;
    const embed = this.embed("My Key", `${interaction.user.tag}`, 0x57F287)
      .addFields(
        { name: "Key", value: this.formatPlainKey(user.plainKey), inline: false },
        { name: "Plan", value: this.formatPlanLabel(user.keyType, user.expiry), inline: true },
        { name: "Expiry", value: this.formatExpiry(user), inline: true },
        { name: "Status", value: this.resolveAccessStatus(user), inline: true }
      );

    await interaction.reply({ ephemeral: true, embeds: [embed] });
  }

  private async handleMyPlan(interaction: ChatInputCommandInteraction, config: RuntimeConfig): Promise<void> {
    const result = await this.apiClient.adminGet<RadonUserData>(`/user/${interaction.user.id}`);
    if (!result.success || !result.data) {
      await interaction.reply({
        ephemeral: true,
        embeds: [
          this.embed(
            "No active plan",
            `You do not have a linked plan yet. Redeem in ${this.formatChannel(config.redeemChannelId)} to get started.`,
            0xFEE75C
          )
        ]
      });
      return;
    }

    const user = result.data;
    const isExpired = user.keyType !== "LIFETIME" && !!user.expiry && user.expiry <= Date.now();
    const embed = this.embed("My Plan", `${interaction.user.tag}`, isExpired ? 0xED4245 : 0x57F287)
      .addFields(
        { name: "Plan", value: this.formatPlanLabel(user.keyType, user.expiry), inline: true },
        { name: "Expiry", value: this.formatExpiry(user), inline: true },
        { name: "Status", value: isExpired ? "Expired" : "Active", inline: true },
        { name: "Key Status", value: user.keyStatus ?? "UNKNOWN", inline: true }
      );

    await interaction.reply({ ephemeral: true, embeds: [embed] });
  }

  private async handleMyHwid(interaction: ChatInputCommandInteraction, config: RuntimeConfig): Promise<void> {
    const result = await this.apiClient.adminGet<RadonUserData>(`/user/${interaction.user.id}`);
    if (!result.success || !result.data) {
      await interaction.reply({
        ephemeral: true,
        embeds: [
          this.embed(
            "No HWID found",
            `There is no linked Radon account for this Discord user yet. Redeem in ${this.formatChannel(config.redeemChannelId)} first.`,
            0xFEE75C
          )
        ]
      });
      return;
    }

    const user = result.data;
    const bound = Boolean(user.hwid);
    const embed = this.embed("My HWID", `${interaction.user.tag}`, bound ? 0x57F287 : 0xFEE75C)
      .addFields(
        { name: "Bound", value: bound ? "Yes" : "Not yet", inline: true },
        { name: "HWID Prefix", value: this.maskHwid(user.hwid), inline: true },
        { name: "Last Login", value: this.formatDateTime(user.lastLogin), inline: true },
        { name: "Logins", value: String(user.loginCount), inline: true }
      );

    await interaction.reply({ ephemeral: true, embeds: [embed] });
  }

  private async handleUsers(interaction: ChatInputCommandInteraction): Promise<void> {
    const query = new URLSearchParams();
    const activeOnly = interaction.options.getBoolean("active_only");
    const limit = Math.min(interaction.options.getInteger("limit") ?? 10, 25);

    if (activeOnly !== null) {
      query.set("activeOnly", String(activeOnly));
    }
    query.set("limit", String(limit));

    const result = await this.apiClient.adminGet<RadonUserData[]>(`/users?${query.toString()}`);
    if (!result.success || !result.data) {
      await interaction.reply({ ephemeral: true, embeds: [this.embed("User list failed", result.error ?? "Unknown error", 0xED4245)] });
      return;
    }

    const lines = result.data.map((user) => this.formatUserListLine(user));
    const filters = [
      activeOnly === null ? null : `activeOnly=${activeOnly ? "true" : "false"}`,
      `limit=${limit}`
    ].filter(Boolean).join(" | ");

    const embed = this.embed("User List", lines.length ? lines.join("\n") : "No users matched those filters.", 0x5865F2)
      .addFields({ name: "Filters", value: filters || "none", inline: false });

    await interaction.reply({ ephemeral: true, embeds: [embed] });
  }

  private async enforceChannelPolicy(interaction: ChatInputCommandInteraction, config: RuntimeConfig): Promise<boolean> {
    if (!interaction.guildId) {
      return true;
    }

    if (await this.isOwnerOrAdmin(interaction, config)) {
      return true;
    }

    const redeemChannelId = config.redeemChannelId;
    const downloadChannelId = config.downloadChannelId;

    if (interaction.commandName === "redeem" && redeemChannelId && interaction.channelId !== redeemChannelId) {
      await interaction.reply({
        ephemeral: true,
        embeds: [this.embed("Wrong channel", `Use /redeem in <#${redeemChannelId}>.`, 0xFEE75C)]
      });
      return false;
    }

    if (interaction.commandName === "download" && downloadChannelId && interaction.channelId !== downloadChannelId) {
      await interaction.reply({
        ephemeral: true,
        embeds: [this.embed("Wrong channel", `Use /download in <#${downloadChannelId}>.`, 0xFEE75C)]
      });
      return false;
    }

    if (redeemChannelId && interaction.channelId === redeemChannelId && interaction.commandName !== "redeem") {
      await interaction.reply({
        ephemeral: true,
        embeds: [this.embed("Redeem only", "This channel only allows /redeem.", 0xFEE75C)]
      });
      return false;
    }

    if (downloadChannelId && interaction.channelId === downloadChannelId && interaction.commandName !== "download") {
      await interaction.reply({
        ephemeral: true,
        embeds: [this.embed("Download only", "This channel only allows /download.", 0xFEE75C)]
      });
      return false;
    }

    return true;
  }

  private async resolveDownloadAccess(interaction: ChatInputCommandInteraction): Promise<DownloadAccessResult> {
    const result = await this.apiClient.adminGet<RadonUserData>(`/user/${interaction.user.id}`);
    if (!result.success || !result.data) {
      return {
        ok: false,
        user: null,
        message: "No redeemed license is linked to this Discord account yet."
      };
    }

    const user = result.data;
    if (user.keyType !== "LIFETIME" && user.expiry && user.expiry <= Date.now()) {
      return {
        ok: false,
        user,
        message: "Your monthly access has expired."
      };
    }

    return { ok: true, user };
  }

  private async handleDownload(interaction: ChatInputCommandInteraction, config: RuntimeConfig): Promise<void> {
    const ownerOrAdmin = await this.isOwnerOrAdmin(interaction, config);
    if (ownerOrAdmin) {
      if (!config.jarDownloadUrl) {
        await interaction.reply({
          ephemeral: true,
          embeds: [this.embed("Jar not configured", "Staff has not set the current jar download URL yet.", 0xFEE75C)]
        });
        return;
      }

      const embed = this.embed("Download Ready", "Admin override active. Use the button below to download the current approved client jar.", 0x57F287)
        .addFields(
          { name: "Access", value: "Admin override", inline: true },
          { name: "Plan", value: "Staff access", inline: true }
        );

      const row = new ActionRowBuilder<ButtonBuilder>().addComponents(
        new ButtonBuilder()
          .setLabel("Download Jar")
          .setStyle(ButtonStyle.Link)
          .setURL(config.jarDownloadUrl)
      );

      await interaction.reply({ ephemeral: true, embeds: [embed], components: [row] });
      return;
    }

    const access = await this.resolveDownloadAccess(interaction);
    if (!access.ok || !access.user) {
      await interaction.reply({
        ephemeral: true,
        embeds: [this.embed("Download unavailable", access.message ?? "Access check failed.", 0xED4245)]
      });
      return;
    }

    if (!config.jarDownloadUrl) {
      await interaction.reply({
        ephemeral: true,
        embeds: [this.embed("Jar not configured", "Staff has not set the current jar download URL yet.", 0xFEE75C)]
      });
      return;
    }

    const planText = this.formatExpiry(access.user);
    const embed = this.embed("Download Ready", "Use the button below to download the current approved client jar.", 0x57F287)
      .addFields(
        { name: "Plan", value: this.formatPlanLabel(access.user.keyType, access.user.expiry), inline: true },
        { name: "Expiry", value: planText, inline: true }
      );

    const row = new ActionRowBuilder<ButtonBuilder>().addComponents(
      new ButtonBuilder()
        .setLabel("Download Jar")
        .setStyle(ButtonStyle.Link)
        .setURL(config.jarDownloadUrl)
    );

    await interaction.reply({ ephemeral: true, embeds: [embed], components: [row] });
  }

  private async handleJarLink(interaction: ChatInputCommandInteraction): Promise<void> {
    const action = interaction.options.getSubcommand(true);
    const current = await this.runtimeConfig.load();

    if (action === "view") {
      await interaction.reply({
        ephemeral: true,
        embeds: [this.embed("Jar Link", current.jarDownloadUrl ?? "No jar link is configured.", current.jarDownloadUrl ? 0x5865F2 : 0xFEE75C)]
      });
      return;
    }

    if (action === "clear") {
      await this.runtimeConfig.update({ jarDownloadUrl: null });
      await interaction.reply({
        ephemeral: true,
        embeds: [this.embed("Jar Link Cleared", "The download URL has been removed.", 0x57F287)]
      });
      return;
    }

    const url = interaction.options.getString("url", true).trim();
    try {
      new URL(url);
    } catch {
      await interaction.reply({
        ephemeral: true,
        embeds: [this.embed("Invalid URL", "Provide a valid direct download URL.", 0xED4245)]
      });
      return;
    }

    await this.runtimeConfig.update({ jarDownloadUrl: url });
    await interaction.reply({
      ephemeral: true,
      embeds: [this.embed("Jar Link Updated", url, 0x57F287)]
    });
  }

  private async handleRedeem(interaction: ChatInputCommandInteraction, config: RuntimeConfig): Promise<void> {
    if (!interaction.guild) {
      await interaction.reply({ ephemeral: true, embeds: [this.embed("Guild only", "Redeem your key inside the Discord server.", 0xED4245)] });
      return;
    }

    const result = await this.apiClient.adminPost<RedeemResponse>("/redeem", {
      key: interaction.options.getString("key", true),
      discordId: interaction.user.id,
      discordTag: interaction.user.tag,
      username: interaction.user.username
    });

    if (!result.success || !result.data) {
      await interaction.reply({
        ephemeral: true,
        embeds: [this.embed("Redeem failed", result.error ?? "That key could not be redeemed.", 0xED4245)]
      });
      return;
    }

    if (config.generalChannelId) {
      const channel = await interaction.guild.channels.fetch(config.generalChannelId).catch(() => null);
      if (channel && channel.isTextBased()) {
        await channel.send({
          embeds: [
            this.embed(
              "Key Redeemed",
              `${interaction.user} redeemed ${this.formatPlanLabel(result.data.keyType, result.data.user?.expiry)} access.`,
              0x57F287
            )
          ]
        }).catch(() => null);
      }
    }

    const planText = this.formatPlanLabel(result.data.keyType, result.data.user?.expiry);

    const embed = this.embed("Redeemed", `Your key is now linked to this Discord account.`, 0x57F287)
      .addFields(
        { name: "Plan", value: planText, inline: true },
        { name: "Status", value: result.data.alreadyActivated ? "Already activated in client" : "Ready for first client activation", inline: true },
        { name: "Next Step", value: "Open the client and enter the same key in the auth panel to bind HWID.", inline: false },
        {
          name: "Download",
          value: config.downloadChannelId
            ? `Go to <#${config.downloadChannelId}> and use /download once you want the current build.`
            : "Use /download once staff sets the download channel.",
          inline: false
        }
      );

    await this.sendGuildLog(
      interaction.guild,
      config,
      this.embed("Redeem Completed", `${interaction.user.tag} linked a license.`, 0x57F287)
    );

    await interaction.reply({ ephemeral: true, embeds: [embed] });
  }

  private async handleAddUser(interaction: ChatInputCommandInteraction): Promise<void> {
    const user = this.requiredUser(interaction, "user");
    const type = interaction.options.getString("type", true);
    const result = await this.apiClient.adminPost<ProvisionedAccessResponse>("/adduser", {
      discordId: user.id,
      discordTag: user.tag,
      username: user.username,
      type,
      createdByDiscordId: interaction.user.id
    });

    await this.handleProvisionAccessGrant(
      interaction,
      result,
      user,
      "Add user failed",
      "User Added",
      `${interaction.user.tag} created access for ${user.tag}.`,
      "Radon access has been created for you."
    );
  }

  private async handleTrial(interaction: ChatInputCommandInteraction): Promise<void> {
    const user = this.requiredUser(interaction, "user");
    const note = interaction.options.getString("note")?.trim() || undefined;
    const result = await this.apiClient.adminPost<ProvisionedAccessResponse>("/trial", {
      discordId: user.id,
      discordTag: user.tag,
      username: user.username,
      note,
      createdByDiscordId: interaction.user.id
    });

    await this.handleProvisionAccessGrant(
      interaction,
      result,
      user,
      "Trial issue failed",
      "Trial Issued",
      `${interaction.user.tag} issued a 3-day trial to ${user.tag}.`,
      "Your 3-day Radon trial has been created."
    );
  }

  private async handleProvisionAccessGrant(
    interaction: ChatInputCommandInteraction,
    result: ApiEnvelope<ProvisionedAccessResponse>,
    user: ReturnType<BotCommandHandler["requiredUser"]>,
    failureTitle: string,
    logTitle: string,
    logDescription: string,
    dmLead: string
  ): Promise<void> {
    if (!result.success || !result.data) {
      await interaction.reply({ ephemeral: true, embeds: [this.embed(failureTitle, result.error ?? "Unknown error", 0xED4245)] });
      return;
    }

    const dmMessage = this.buildProvisionedAccessMessage(dmLead, result.data);
    try {
      await user.send(dmMessage);
      await this.sendGuildLog(
        interaction.guild,
        this.currentConfig ?? await this.runtimeConfig.load(),
        this.embed(logTitle, logDescription, 0x57F287)
      );
      await interaction.reply({ ephemeral: true, embeds: [this.embed(logTitle, `Key sent to ${user.tag}`, 0x57F287)] });
    } catch {
      await interaction.reply({
        ephemeral: true,
        embeds: [this.embed(logTitle, `DM failed, key for ${user.tag}: \`${result.data.key}\``, 0xFEE75C)]
      });
    }
  }

  private buildProvisionedAccessMessage(lead: string, data: ProvisionedAccessResponse): string {
    const lines = [
      lead,
      `Key: \`${data.key}\``,
      `Plan: ${this.formatPlanLabel(data.user.keyType, data.user.expiry, data.trialDays)}`
    ];

    if (data.trialDays) {
      lines.push(`Trial Length: ${data.trialDays} days`);
    }

    return lines.join("\n");
  }

  private async handleNotes(interaction: ChatInputCommandInteraction): Promise<void> {
    const user = this.requiredUser(interaction, "user");
    const result = await this.apiClient.adminGet<string[]>(`/notes/${user.id}`);
    if (!result.success || !result.data) {
      await interaction.reply({ ephemeral: true, embeds: [this.embed("Notes unavailable", result.error ?? "Not found", 0xED4245)] });
      return;
    }
    await interaction.reply({
      ephemeral: true,
      embeds: [this.embed("User Notes", result.data.length ? result.data.join("\n") : "No notes recorded.", 0x5865F2)]
    });
  }

  private async handleLogs(interaction: ChatInputCommandInteraction): Promise<void> {
    const user = this.requiredUser(interaction, "user");
    const limit = interaction.options.getInteger("limit") ?? 10;
    const result = await this.apiClient.adminGet<{ rows: Array<Record<string, unknown>>; total: number }>(`/logs/${user.id}?pageSize=${limit}`);
    if (!result.success || !result.data) {
      await interaction.reply({ ephemeral: true, embeds: [this.embed("History unavailable", result.error ?? "Not found", 0xED4245)] });
      return;
    }

    const lines = result.data.rows.map((row) => `${row.action ?? "?"} | ${row.result ?? "?"} | ${row.reason ?? ""}`);
    await interaction.reply({
      ephemeral: true,
      embeds: [this.embed("User History", lines.length ? lines.join("\n") : "No auth events found.", 0x5865F2)]
    });
  }

  private async handleGenKey(interaction: ChatInputCommandInteraction, bulk: boolean): Promise<void> {
    const type = interaction.options.getString("type", true);
    const qty = interaction.options.getInteger("qty") ?? (bulk ? 10 : 1);

    const result = await this.apiClient.adminPost<{ keys: string[] }>("/genkey", {
      type,
      qty,
      createdByDiscordId: interaction.user.id
    });

    if (!result.success || !result.data) {
      await interaction.reply({ ephemeral: true, embeds: [this.embed("Key generation failed", result.error ?? "Unknown error", 0xED4245)] });
      return;
    }

    if (bulk) {
      const attachment = new AttachmentBuilder(Buffer.from(result.data.keys.join("\n"), "utf8"), { name: "radon-keys.txt" });
      await interaction.reply({
        ephemeral: true,
        embeds: [this.embed("Bulk keys generated", `${result.data.keys.length} keys ready.`, 0x57F287)],
        files: [attachment]
      });
      return;
    }

    await interaction.reply({
      ephemeral: true,
      embeds: [this.embed("Key generated", result.data.keys.map((value) => `\`${value}\``).join("\n"), 0x57F287)]
    });
  }

  private async handleListKeys(interaction: ChatInputCommandInteraction): Promise<void> {
    const query = new URLSearchParams();
    const status = interaction.options.getString("status");
    const type = interaction.options.getString("type");
    if (status) query.set("status", status);
    if (type) query.set("type", type);
    const result = await this.apiClient.adminGet<RadonKeyRow[]>(`/listkeys?${query.toString()}`);
    if (!result.success || !result.data) {
      await interaction.reply({ ephemeral: true, embeds: [this.embed("Key list failed", result.error ?? "Unknown error", 0xED4245)] });
      return;
    }

    if (!result.data.length) {
      await interaction.reply({ ephemeral: true, embeds: [this.embed("Keys", "No keys found.", 0x5865F2)] });
      return;
    }

    const lines = result.data.map((row) => [
      row.plain_key ?? "<plain key unavailable>",
      row.key_type,
      row.is_revoked ? "REVOKED" : row.is_used ? "USED" : "UNUSED",
      row.assigned_username || row.assigned_discord_id || "unassigned"
    ].join(" | "));
    const attachment = new AttachmentBuilder(Buffer.from(lines.join("\n"), "utf8"), { name: "radon-key-list.txt" });
    const preview = lines.slice(0, 8).map((line) => `\`${line}\``).join("\n");
    await interaction.reply({
      ephemeral: true,
      embeds: [this.embed("Keys", preview, 0x5865F2)],
      files: [attachment]
    });
  }

  private async handleLookupKey(interaction: ChatInputCommandInteraction): Promise<void> {
    const result = await this.apiClient.adminGet<RadonKeyRow>(`/lookupkey/${encodeURIComponent(interaction.options.getString("key", true))}`);
    if (!result.success || !result.data) {
      await interaction.reply({ ephemeral: true, embeds: [this.embed("Lookup failed", result.error ?? "Unknown error", 0xED4245)] });
      return;
    }
    const row = result.data;
    await interaction.reply({
      ephemeral: true,
      embeds: [
        this.embed("Key Details", `\`${row.plain_key ?? "<plain key unavailable>"}\``, 0x5865F2)
          .addFields(
            { name: "Plan", value: row.key_type, inline: true },
            { name: "Status", value: row.is_revoked ? "REVOKED" : row.is_used ? "USED" : "UNUSED", inline: true },
            { name: "Assigned", value: row.assigned_username || row.assigned_discord_id || "Unassigned", inline: true }
          )
      ]
    });
  }

  private async handleStats(interaction: ChatInputCommandInteraction): Promise<void> {
    const result = await this.apiClient.adminGet<Record<string, number>>("/stats");
    if (!result.success || !result.data) {
      await interaction.reply({ ephemeral: true, embeds: [this.embed("Stats unavailable", result.error ?? "Unknown error", 0xED4245)] });
      return;
    }

    const data = result.data;
    const embed = this.embed("System Stats", "Auth backend overview", 0x5865F2)
      .addFields(
        { name: "Users", value: `Total: ${data.totalUsers}\nActive: ${data.activeUsers}\nBanned: ${data.bannedUsers}\nExpired: ${data.expiredUsers}`, inline: true },
        { name: "Plans", value: `Monthly: ${data.monthlyUsers}\nLifetime: ${data.lifetimeUsers}`, inline: true },
        { name: "Keys", value: `Generated: ${data.keysGenerated}\nUsed: ${data.keysUsed}\nMonthly: ${data.monthlyKeys}\nLifetime: ${data.lifetimeKeys}`, inline: true },
        { name: "Sessions", value: `Active: ${data.activeSessionCount}\nLogins today: ${data.loginsToday}`, inline: true }
      );

    await interaction.reply({ ephemeral: true, embeds: [embed] });
  }

  private async handleAlertLog(interaction: ChatInputCommandInteraction): Promise<void> {
    const limit = interaction.options.getInteger("limit") ?? 20;
    const result = await this.apiClient.adminGet<AlertLogRow[]>(`/alerts?limit=${limit}`);
    if (!result.success || !result.data) {
      await interaction.reply({ ephemeral: true, embeds: [this.embed("Alerts unavailable", result.error ?? "Unknown error", 0xED4245)] });
      return;
    }

    const lines = result.data.map((row) => this.formatAlertLogLine(row)).slice(0, limit);
    await interaction.reply({
      ephemeral: true,
      embeds: [this.embed("Recent Alerts", lines.length ? lines.join("\n") : "No recent alerts.", 0x5865F2)]
    });
  }

  private async handleBotStatus(interaction: ChatInputCommandInteraction): Promise<void> {
    const status = await this.apiClient.publicGet<{ salt: string; environment: string; activeSessionCount: number }>("/auth/status");
    const health = await this.apiClient.publicGet<{ status: string; db: string }>("/health");
    if (!status.success || !status.data || !health.success || !health.data) {
      await interaction.reply({ ephemeral: true, embeds: [this.embed("Backend unavailable", status.error ?? "Unknown error", 0xED4245)] });
      return;
    }

    await interaction.reply({
      ephemeral: true,
      embeds: [
        this.embed(
          "Bot Status",
          `Environment: ${status.data.environment}\nActive sessions: ${status.data.activeSessionCount}\nAPI: ${health.data.status}\nDB: ${health.data.db}\nBot uptime: ${Math.floor(process.uptime())}s`,
          0x57F287
        )
      ]
    });
  }

  private async handleAnnounce(interaction: ChatInputCommandInteraction): Promise<void> {
    const message = interaction.options.getString("message", true);
    const query = new URLSearchParams({ activeOnly: "true", limit: "250" });
    const result = await this.apiClient.adminGet<RadonUserData[]>(`/users?${query.toString()}`);
    if (!result.success || !result.data) {
      await interaction.reply({ ephemeral: true, embeds: [this.embed("Announce failed", result.error ?? "Unknown error", 0xED4245)] });
      return;
    }

    let delivered = 0;
    for (const user of result.data) {
      if (!user.discordId) {
        continue;
      }
      try {
        const target = await interaction.client.users.fetch(user.discordId);
        await target.send(message);
        delivered += 1;
      } catch {
      }
    }

    await interaction.reply({ ephemeral: true, embeds: [this.embed("Announcement sent", `Delivered to ${delivered} users.`, 0x57F287)] });
  }

  private async handleDirectMessage(interaction: ChatInputCommandInteraction): Promise<void> {
    const user = this.requiredUser(interaction, "user");
    try {
      await user.send(interaction.options.getString("message", true));
      await this.sendGuildLog(
        interaction.guild,
        this.currentConfig ?? await this.runtimeConfig.load(),
        this.embed("Direct Message", `${interaction.user.tag} sent a DM to ${user.tag}.`, 0x5865F2)
      );
      await interaction.reply({ ephemeral: true, embeds: [this.embed("DM sent", `Delivered to ${user.tag}.`, 0x57F287)] });
    } catch {
      await interaction.reply({ ephemeral: true, embeds: [this.embed("DM failed", `Could not deliver a DM to ${user.tag}.`, 0xED4245)] });
    }
  }

  private async handleMassBan(interaction: ChatInputCommandInteraction): Promise<void> {
    const attachment = interaction.options.getAttachment("file", true);
    const response = await fetch(attachment.url);
    const text = await response.text();
    const ids = text.split(/\r?\n/).map((value) => value.trim()).filter(Boolean);

    let banned = 0;
    for (const discordId of ids) {
      const result = await this.apiClient.adminPost("/ban", {
        discord_id: discordId,
        reason: "Mass ban import",
        bannedBy: interaction.user.id
      });
      if (result.success) {
        banned += 1;
      }
    }

    await interaction.reply({ ephemeral: true, embeds: [this.embed("Mass ban complete", `${banned}/${ids.length} users banned.`, 0x57F287)] });
  }

  private async handleConfig(interaction: ChatInputCommandInteraction): Promise<void> {
    const action = interaction.options.getString("action", true);
    const value = interaction.options.getString("value");
    if (action === "view") {
      const config = await this.runtimeConfig.load();
      const embed = this.embed("Bot Config", JSON.stringify(config, null, 2), 0x5865F2);
      await interaction.reply({ ephemeral: true, embeds: [embed] });
      return;
    }

    if (!value) {
      await interaction.reply({ ephemeral: true, embeds: [this.embed("Missing value", "This action requires a value.", 0xFEE75C)] });
      return;
    }

    let updated: RuntimeConfig;
    switch (action) {
      case "setalertsChannel":
        updated = await this.runtimeConfig.update({ alertsChannelId: value });
        break;
      case "setlogsChannel":
        updated = await this.runtimeConfig.update({ logsChannelId: value });
        break;
      case "setredeemChannel":
        updated = await this.runtimeConfig.update({ redeemChannelId: value });
        break;
      case "setdownloadChannel":
        updated = await this.runtimeConfig.update({ downloadChannelId: value });
        break;
      case "setadminrole":
        updated = await this.runtimeConfig.update({ adminRoleIds: splitIds(value) });
        break;
      case "setmodrole":
        updated = await this.runtimeConfig.update({ modRoleIds: splitIds(value) });
        break;
      case "setapiurl":
        updated = await this.runtimeConfig.update({ apiUrl: value });
        this.apiClient.setBaseUrl(value);
        break;
      default:
        await interaction.reply({ ephemeral: true, embeds: [this.embed("Unknown config action", action, 0xED4245)] });
        return;
    }

    await interaction.reply({ ephemeral: true, embeds: [this.embed("Config updated", JSON.stringify(updated, null, 2), 0x57F287)] });
  }

  private async handleSimpleGet(interaction: ChatInputCommandInteraction, path: string, title: string): Promise<void> {
    const result = await this.apiClient.adminGet<unknown>(path);
    await interaction.reply({
      ephemeral: true,
      embeds: [this.embed(title, result.success ? JSON.stringify(result.data, null, 2) : (result.error ?? "Unknown error"), result.success ? 0x5865F2 : 0xED4245)]
    });
  }

  private async handleSelfResetRequest(interaction: ChatInputCommandInteraction): Promise<void> {
    const result = await this.apiClient.publicPost<{ verificationCode: string | null }>("/auth/reset-hwid", {
      discord_id: interaction.user.id
    });
    if (!result.success || !result.data) {
      await interaction.reply({ ephemeral: true, embeds: [this.embed("Request failed", result.error ?? "Unknown error", 0xED4245)] });
      return;
    }
    await interaction.reply({
      ephemeral: true,
      embeds: [this.embed("Reset request created", `Verification code: ${result.data.verificationCode ?? "n/a"}`, 0x57F287)]
    });
  }

  private async handleMutation(interaction: ChatInputCommandInteraction, path: string, body: unknown, title: string, description: string): Promise<void> {
    const result = await this.apiClient.adminPost(path, body);
    if (result.success) {
      await this.afterMutation(interaction, this.currentConfig ?? await this.runtimeConfig.load(), path, body);
    }
    await interaction.reply({
      ephemeral: true,
      embeds: [this.embed(title, result.success ? description : (result.error ?? "Unknown error"), result.success ? 0x57F287 : 0xED4245)]
    });
  }

  private formatExpiry(data: RadonUserData): string {
    if ("LIFETIME" === data.keyType) {
      return "Never";
    }
    if (!data.expiry) {
      return "Unknown";
    }
    return new Date(data.expiry).toISOString().slice(0, 10);
  }

  private formatPlanLabel(keyType: RadonUserData["keyType"], expiry?: number | null, explicitDays?: number): string {
    if (keyType === "LIFETIME") {
      return "Lifetime";
    }

    if (explicitDays && explicitDays > 0) {
      return `Monthly (${explicitDays} days)`;
    }

    if (expiry) {
      const remainingMs = expiry - Date.now();
      const remainingDays = Math.max(1, Math.ceil(remainingMs / 86_400_000));
      return `Monthly (${remainingDays} day${remainingDays === 1 ? "" : "s"} left)`;
    }

    return "Monthly (30 days)";
  }

  private resolveAccessStatus(user: RadonUserData): string {
    if (user.keyType !== "LIFETIME" && user.expiry && user.expiry <= Date.now()) {
      return "Expired";
    }
    return "Active";
  }

  private formatChannel(channelId: string | null): string {
    return channelId ? `<#${channelId}>` : "Not configured";
  }

  private formatDateTime(value: number | null): string {
    if (!value) {
      return "Never";
    }
    return new Date(value).toISOString().replace("T", " ").slice(0, 16) + " UTC";
  }

  private maskHwid(hwid: string): string {
    if (!hwid) {
      return "Unbound";
    }
    if (hwid.length <= 12) {
      return hwid;
    }
    return `${hwid.slice(0, 12)}...`;
  }

  private formatUserListLine(user: RadonUserData): string {
    const expiry = this.formatExpiry(user);
    const identity = user.discordId ? `<@${user.discordId}>` : user.username;
    return `${identity} | ${this.formatPlanLabel(user.keyType, user.expiry)} | ${expiry} | logins=${user.loginCount}`;
  }

  private formatAlertLogLine(row: AlertLogRow): string {
    const timestamp = this.formatLogTimestamp(row.timestamp);
    const result = row.result ?? row.action ?? "UNKNOWN";
    const reason = row.reason ?? "No reason provided";
    const hwid = row.hwid_hash ? `${String(row.hwid_hash).slice(0, 12)}...` : "unknown";
    return `\`${timestamp}\` | \`${result}\` | hwid \`${hwid}\` | ip hidden | ${reason}`;
  }

  private formatLogTimestamp(value: string | number | null | undefined): string {
    if (value === null || value === undefined) {
      return "unknown";
    }

    const date = typeof value === "number" ? new Date(value) : new Date(String(value));
    if (Number.isNaN(date.getTime())) {
      return "unknown";
    }

    return date.toISOString().replace("T", " ").slice(0, 16);
  }

  private formatPlainKey(value: string | null | undefined): string {
    if (!value || value.trim().length === 0) {
      return "Unavailable for older generated keys. Generate or reissue a fresh key to enable direct retrieval.";
    }
    return `\`${value}\``;
  }

  private async getAccessFlags(interaction: ChatInputCommandInteraction, config: RuntimeConfig): Promise<{ isAdmin: boolean; isMod: boolean }> {
    if (!interaction.guild) {
      return { isAdmin: interaction.user.id === env.BOT_OWNER_ID, isMod: false };
    }

    const member = await interaction.guild.members.fetch(interaction.user.id);
    const modRoles = new Set(config.modRoleIds);
    return {
      isAdmin: this.isGuildAdminMember(member.roles.cache.map((role) => role.id), config, interaction.user.id),
      isMod: member.roles.cache.some((role) => modRoles.has(role.id))
    };
  }

  private embed(title: string, description: string, color: ColorResolvable): EmbedBuilder {
    return new EmbedBuilder()
      .setTitle(title)
      .setDescription(description)
      .setColor(color)
      .setTimestamp(new Date());
  }

  private requiredUser(interaction: ChatInputCommandInteraction, optionName: string) {
    return interaction.options.getUser(optionName, true);
  }

  private async requireOwner(interaction: ChatInputCommandInteraction): Promise<void> {
    const config = await this.runtimeConfig.load();
    if (await this.isOwnerOrAdmin(interaction, config)) {
      return;
    }

    await interaction.reply({ ephemeral: true, embeds: [this.embed("Owner or admin only", "This command is restricted.", 0xED4245)] });
    throw new Error("OWNER_ONLY");
  }

  private async requireStaff(interaction: ChatInputCommandInteraction, config: RuntimeConfig, allowMod: boolean): Promise<void> {
    if (!interaction.guild) {
      await interaction.reply({ ephemeral: true, embeds: [this.embed("Guild only", "Run this command inside the server.", 0xED4245)] });
      throw new Error("GUILD_ONLY");
    }

    const member = await interaction.guild.members.fetch(interaction.user.id);

    const modRoles = new Set(config.modRoleIds);
    const hasAdmin = this.isGuildAdminMember(member.roles.cache.map((role) => role.id), config, interaction.user.id);
    const hasMod = allowMod && member.roles.cache.some((role) => modRoles.has(role.id));
    if (!hasAdmin && !hasMod) {
      await interaction.reply({ ephemeral: true, embeds: [this.embed("Permission denied", "You do not have access to this command.", 0xED4245)] });
      throw new Error("PERMISSION_DENIED");
    }
  }

  private async isOwnerOrAdmin(interaction: ChatInputCommandInteraction, config?: RuntimeConfig): Promise<boolean> {
    if (interaction.user.id === env.BOT_OWNER_ID) {
      return true;
    }

    if (!interaction.guild) {
      return false;
    }

    const resolvedConfig = config ?? await this.runtimeConfig.load();
    const member = await interaction.guild.members.fetch(interaction.user.id);
    return this.isGuildAdminMember(member.roles.cache.map((role) => role.id), resolvedConfig, interaction.user.id);
  }

  private isGuildAdminMember(roleIds: string[], config: RuntimeConfig, userId?: string): boolean {
    if (userId && userId === env.BOT_OWNER_ID) {
      return true;
    }

    const adminRoles = new Set(config.adminRoleIds);
    return roleIds.some((roleId) => adminRoles.has(roleId));
  }

  private async afterMutation(interaction: ChatInputCommandInteraction, config: RuntimeConfig, path: string, body: unknown): Promise<void> {
    if (!interaction.guild || !body || typeof body !== "object") {
      return;
    }

    const payload = body as Record<string, unknown>;
    const targetDiscordId = typeof payload.discord_id === "string"
      ? payload.discord_id
      : typeof payload.to_discord_id === "string"
        ? payload.to_discord_id
        : null;

    await this.sendGuildLog(
      interaction.guild,
      config,
      this.embed(
        "Staff Action",
        `${interaction.user.tag} ran \`${path}\`${targetDiscordId ? ` for \`${targetDiscordId}\`` : ""}.`,
        0x5865F2
      )
    );
  }

  private async sendGuildLog(guild: Guild | null, config: RuntimeConfig, embed: EmbedBuilder): Promise<void> {
    if (!guild) {
      return;
    }

    const channelIds = [config.logsChannelId, config.alertsChannelId, config.generalChannelId].filter(Boolean) as string[];
    for (const channelId of channelIds) {
      const channel = await guild.channels.fetch(channelId).catch(() => null);
      if (channel && channel.isTextBased()) {
        await channel.send({ embeds: [embed] }).catch(() => null);
        return;
      }
    }
  }
}
