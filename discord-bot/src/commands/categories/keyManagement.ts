import { SlashCommandBuilder } from "@discordjs/builders";

export const keyManagementCommands = [
  new SlashCommandBuilder()
    .setName("genkey")
    .setDescription("Generate Radon access keys")
    .addStringOption((option) => option.setName("type").setDescription("Key type").setRequired(true).addChoices(
      { name: "MONTHLY", value: "MONTHLY" },
      { name: "LIFETIME", value: "LIFETIME" }
    ))
    .addIntegerOption((option) => option.setName("qty").setDescription("Quantity").setRequired(false)),
  new SlashCommandBuilder()
    .setName("bulkgenkeys")
    .setDescription("Generate a bulk list of Radon access keys")
    .addStringOption((option) => option.setName("type").setDescription("Key type").setRequired(true).addChoices(
      { name: "MONTHLY", value: "MONTHLY" },
      { name: "LIFETIME", value: "LIFETIME" }
    ))
    .addIntegerOption((option) => option.setName("qty").setDescription("Quantity").setRequired(true)),
  new SlashCommandBuilder()
    .setName("listkeys")
    .setDescription("List generated keys")
    .addStringOption((option) => option.setName("status").setDescription("Status").setRequired(false).addChoices(
      { name: "unused", value: "unused" },
      { name: "used", value: "used" },
      { name: "revoked", value: "revoked" }
    ))
    .addStringOption((option) => option.setName("type").setDescription("Key type").setRequired(false).addChoices(
      { name: "MONTHLY", value: "MONTHLY" },
      { name: "LIFETIME", value: "LIFETIME" }
    )),
  new SlashCommandBuilder().setName("revokekey").setDescription("Revoke a specific key").addStringOption((option) => option.setName("key").setDescription("License key").setRequired(true)),
  new SlashCommandBuilder().setName("lookupkey").setDescription("Lookup a specific key").addStringOption((option) => option.setName("key").setDescription("License key").setRequired(true))
];
