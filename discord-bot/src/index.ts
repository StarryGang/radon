import { Client, Events, GatewayIntentBits } from "discord.js";
import { env } from "./config/env.js";
import { BotCommandHandler } from "./services/BotCommandHandler.js";
import { logger } from "./utils/logger.js";

const client = new Client({
  intents: [
    GatewayIntentBits.Guilds,
    GatewayIntentBits.GuildMessages,
    GatewayIntentBits.GuildMembers,
    GatewayIntentBits.DirectMessages,
    GatewayIntentBits.MessageContent
  ]
});

const handler = new BotCommandHandler();

client.once(Events.ClientReady, async (readyClient) => {
  logger.info(`Discord bot ready as ${readyClient.user.tag}`);
  await handler.registerCommands();
  logger.info("Slash commands registered");
});

client.on(Events.InteractionCreate, async (interaction) => {
  if (!interaction.isChatInputCommand()) {
    return;
  }

  await handler.handleInteraction(interaction);
});

client.on(Events.MessageCreate, async (message) => {
  await handler.handleMessage(message);
});

client.on(Events.Error, (error) => {
  logger.error(`Discord client error: ${error instanceof Error ? error.stack ?? error.message : String(error)}`);
});

client.on(Events.Warn, (warning) => {
  logger.warn(`Discord client warning: ${warning}`);
});

client.login(env.DISCORD_BOT_TOKEN).catch((error) => {
  logger.error(`Discord login failed: ${error instanceof Error ? error.stack ?? error.message : String(error)}`);
  process.exit(1);
});
