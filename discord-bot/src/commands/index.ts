import { botConfigCommands } from "./categories/botConfig.js";
import { communicationCommands } from "./categories/communication.js";
import { hwidManagementCommands } from "./categories/hwidManagement.js";
import { keyManagementCommands } from "./categories/keyManagement.js";
import { lookupSearchCommands } from "./categories/lookupSearch.js";
import { systemStatsCommands } from "./categories/systemStats.js";
import { userManagementCommands } from "./categories/userManagement.js";

export const allCommandBuilders = [
  ...userManagementCommands,
  ...hwidManagementCommands,
  ...keyManagementCommands,
  ...lookupSearchCommands,
  ...systemStatsCommands,
  ...communicationCommands,
  ...botConfigCommands
];
