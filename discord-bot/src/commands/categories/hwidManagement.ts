import { SlashCommandBuilder } from "@discordjs/builders";

export const hwidManagementCommands = [
  new SlashCommandBuilder().setName("checkhwid").setDescription("Show stored HWID prefix").addUserOption((option) => option.setName("user").setDescription("Discord user").setRequired(true)),
  new SlashCommandBuilder().setName("resethwid").setDescription("Reset HWID binding").addUserOption((option) => option.setName("user").setDescription("Discord user").setRequired(true)),
  new SlashCommandBuilder().setName("resethwidrequest").setDescription("Request an HWID reset for yourself"),
  new SlashCommandBuilder().setName("approvehwid").setDescription("Approve a pending HWID reset").addUserOption((option) => option.setName("user").setDescription("Discord user").setRequired(true)),
  new SlashCommandBuilder().setName("denyhwid").setDescription("Deny a pending HWID reset").addUserOption((option) => option.setName("user").setDescription("Discord user").setRequired(true)).addStringOption((option) => option.setName("reason").setDescription("Reason").setRequired(true))
];
