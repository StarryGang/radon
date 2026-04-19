import { SlashCommandBuilder } from "@discordjs/builders";

export const botConfigCommands = [
  new SlashCommandBuilder()
    .setName("jarlink")
    .setDescription("Manage the approved jar download link")
    .addSubcommand((subcommand) =>
      subcommand
        .setName("set")
        .setDescription("Set the jar download URL")
        .addStringOption((option) => option.setName("url").setDescription("Direct jar download URL").setRequired(true)))
    .addSubcommand((subcommand) =>
      subcommand
        .setName("view")
        .setDescription("View the current jar download URL"))
    .addSubcommand((subcommand) =>
      subcommand
        .setName("clear")
        .setDescription("Clear the current jar download URL")),
  new SlashCommandBuilder()
    .setName("config")
    .setDescription("View or update bot configuration")
    .addStringOption((option) => option.setName("action").setDescription("Config action").setRequired(true).addChoices(
      { name: "view", value: "view" },
      { name: "setalertsChannel", value: "setalertsChannel" },
      { name: "setlogsChannel", value: "setlogsChannel" },
      { name: "setredeemChannel", value: "setredeemChannel" },
      { name: "setdownloadChannel", value: "setdownloadChannel" },
      { name: "setadminrole", value: "setadminrole" },
      { name: "setmodrole", value: "setmodrole" },
      { name: "setapiurl", value: "setapiurl" }
    ))
    .addStringOption((option) => option.setName("value").setDescription("New value").setRequired(false)),
  new SlashCommandBuilder().setName("reload").setDescription("Reload bot configuration")
];
