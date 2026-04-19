import { SlashCommandBuilder } from "@discordjs/builders";

export const systemStatsCommands = [
  new SlashCommandBuilder().setName("stats").setDescription("Show system stats"),
  new SlashCommandBuilder().setName("botstatus").setDescription("Show API and bot status"),
  new SlashCommandBuilder().setName("logs").setDescription("Show logs for a user").addUserOption((option) => option.setName("user").setDescription("Discord user").setRequired(true)).addIntegerOption((option) => option.setName("limit").setDescription("Limit").setRequired(false)),
  new SlashCommandBuilder().setName("alertlog").setDescription("Show recent security alerts").addIntegerOption((option) => option.setName("limit").setDescription("Limit").setRequired(false)),
  new SlashCommandBuilder().setName("activity").setDescription("Show most active users")
];
