import { SlashCommandBuilder } from "@discordjs/builders";

export const userManagementCommands = [
  new SlashCommandBuilder().setName("help").setDescription("Show the main Radon bot commands you can use"),
  new SlashCommandBuilder().setName("links").setDescription("Show the important Radon channels and download status"),
  new SlashCommandBuilder().setName("myaccess").setDescription("Show your linked Radon access details"),
  new SlashCommandBuilder().setName("myplan").setDescription("Show your current plan and expiry"),
  new SlashCommandBuilder().setName("myhwid").setDescription("Show your current HWID bind status"),
  new SlashCommandBuilder().setName("redeem").setDescription("Redeem a purchased Radon key").addStringOption((option) => option.setName("key").setDescription("Your purchased license key").setRequired(true)),
  new SlashCommandBuilder().setName("download").setDescription("Get the current approved Radon client jar"),
  new SlashCommandBuilder().setName("userinfo").setDescription("Show user info").addUserOption((option) => option.setName("user").setDescription("Discord user").setRequired(true)),
  new SlashCommandBuilder()
    .setName("adduser")
    .setDescription("Generate and assign a license to a user")
    .addUserOption((option) => option.setName("user").setDescription("Discord user").setRequired(true))
    .addStringOption((option) => option.setName("rank").setDescription("Rank").setRequired(true).addChoices(
      { name: "USER", value: "USER" },
      { name: "PREMIUM", value: "PREMIUM" },
      { name: "ADMIN", value: "ADMIN" },
      { name: "OWNER", value: "OWNER" }
    ))
    .addStringOption((option) => option.setName("type").setDescription("Key type").setRequired(true).addChoices(
      { name: "MONTHLY", value: "MONTHLY" },
      { name: "LIFETIME", value: "LIFETIME" }
    ))
    .addIntegerOption((option) => option.setName("days").setDescription("Duration in days for monthly keys").setRequired(false)),
  new SlashCommandBuilder().setName("removeuser").setDescription("Remove a licensed user").addUserOption((option) => option.setName("user").setDescription("Discord user").setRequired(true)),
  new SlashCommandBuilder().setName("ban").setDescription("Ban a user").addUserOption((option) => option.setName("user").setDescription("Discord user").setRequired(true)).addStringOption((option) => option.setName("reason").setDescription("Reason").setRequired(true)),
  new SlashCommandBuilder().setName("unban").setDescription("Unban a user").addUserOption((option) => option.setName("user").setDescription("Discord user").setRequired(true)),
  new SlashCommandBuilder().setName("warn").setDescription("Warn a user").addUserOption((option) => option.setName("user").setDescription("Discord user").setRequired(true)).addStringOption((option) => option.setName("reason").setDescription("Reason").setRequired(true)),
  new SlashCommandBuilder().setName("notes").setDescription("Show notes for a user").addUserOption((option) => option.setName("user").setDescription("Discord user").setRequired(true)),
  new SlashCommandBuilder().setName("addnote").setDescription("Add a note to a user").addUserOption((option) => option.setName("user").setDescription("Discord user").setRequired(true)).addStringOption((option) => option.setName("note").setDescription("Note").setRequired(true)),
  new SlashCommandBuilder().setName("history").setDescription("Show auth history for a user").addUserOption((option) => option.setName("user").setDescription("Discord user").setRequired(true)),
  new SlashCommandBuilder().setName("setrank").setDescription("Set user rank").addUserOption((option) => option.setName("user").setDescription("Discord user").setRequired(true)).addStringOption((option) => option.setName("rank").setDescription("Rank").setRequired(true).addChoices(
    { name: "USER", value: "USER" },
    { name: "PREMIUM", value: "PREMIUM" },
    { name: "ADMIN", value: "ADMIN" },
    { name: "OWNER", value: "OWNER" }
  )),
  new SlashCommandBuilder().setName("addtime").setDescription("Extend subscription").addUserOption((option) => option.setName("user").setDescription("Discord user").setRequired(true)).addIntegerOption((option) => option.setName("days").setDescription("Days").setRequired(true)),
  new SlashCommandBuilder().setName("removetime").setDescription("Reduce subscription").addUserOption((option) => option.setName("user").setDescription("Discord user").setRequired(true)).addIntegerOption((option) => option.setName("days").setDescription("Days").setRequired(true)),
  new SlashCommandBuilder().setName("setexpiry").setDescription("Set exact expiry date").addUserOption((option) => option.setName("user").setDescription("Discord user").setRequired(true)).addStringOption((option) => option.setName("type").setDescription("Key type").setRequired(true).addChoices(
    { name: "MONTHLY", value: "MONTHLY" },
    { name: "LIFETIME", value: "LIFETIME" }
  )).addStringOption((option) => option.setName("date").setDescription("ISO date, optional for lifetime").setRequired(false)),
  new SlashCommandBuilder()
    .setName("transfer")
    .setDescription("Transfer a license between users")
    .addUserOption((option) => option.setName("from_user").setDescription("Current owner").setRequired(true))
    .addUserOption((option) => option.setName("to_user").setDescription("New owner").setRequired(true))
];
