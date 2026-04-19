import { SlashCommandBuilder } from "@discordjs/builders";

export const lookupSearchCommands = [
  new SlashCommandBuilder()
    .setName("users")
    .setDescription("List users with optional filters")
    .addStringOption((option) => option.setName("rank").setDescription("Optional rank filter").setRequired(false).addChoices(
      { name: "USER", value: "USER" },
      { name: "PREMIUM", value: "PREMIUM" },
      { name: "ADMIN", value: "ADMIN" },
      { name: "OWNER", value: "OWNER" }
    ))
    .addBooleanOption((option) => option.setName("active_only").setDescription("Only show active non-expired users").setRequired(false))
    .addIntegerOption((option) => option.setName("limit").setDescription("How many users to show (max 25)").setRequired(false)),
  new SlashCommandBuilder().setName("lookup").setDescription("Lookup user record").addUserOption((option) => option.setName("user").setDescription("Discord user").setRequired(true)),
  new SlashCommandBuilder().setName("lookupip").setDescription("Lookup users by IP prefix").addStringOption((option) => option.setName("ip_prefix").setDescription("IP prefix").setRequired(true)),
  new SlashCommandBuilder().setName("lookuphwid").setDescription("Lookup users by HWID prefix").addStringOption((option) => option.setName("hwid_prefix").setDescription("HWID prefix").setRequired(true)),
  new SlashCommandBuilder().setName("search").setDescription("Search by username or tag").addStringOption((option) => option.setName("query").setDescription("Query").setRequired(true))
];
