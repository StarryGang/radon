import { SlashCommandBuilder } from "@discordjs/builders";

export const communicationCommands = [
  new SlashCommandBuilder().setName("announce").setDescription("DM all active users").addStringOption((option) => option.setName("message").setDescription("Message").setRequired(true)).addStringOption((option) => option.setName("rank").setDescription("Optional rank filter").setRequired(false).addChoices(
    { name: "USER", value: "USER" },
    { name: "PREMIUM", value: "PREMIUM" },
    { name: "ADMIN", value: "ADMIN" },
    { name: "OWNER", value: "OWNER" }
  )),
  new SlashCommandBuilder().setName("dm").setDescription("DM a specific user").addUserOption((option) => option.setName("user").setDescription("Discord user").setRequired(true)).addStringOption((option) => option.setName("message").setDescription("Message").setRequired(true)),
  new SlashCommandBuilder().setName("massban").setDescription("Bulk ban users from a text file").addAttachmentOption((option) => option.setName("file").setDescription("Text file of Discord IDs").setRequired(true))
];
