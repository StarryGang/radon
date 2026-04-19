import path from "node:path";
import winston from "winston";
import DailyRotateFile from "winston-daily-rotate-file";
import { env } from "../config/env.js";

const logDir = path.resolve(process.cwd(), "logs");

export const logger = winston.createLogger({
  level: env.LOG_LEVEL,
  format: winston.format.combine(
    winston.format.timestamp(),
    winston.format.errors({ stack: true }),
    winston.format.json()
  ),
  transports: [
    new winston.transports.Console({
      format: winston.format.combine(
        winston.format.colorize(),
        winston.format.timestamp(),
        winston.format.printf((info) => `${info.timestamp} ${info.level}: ${info.message}`)
      )
    }),
    new DailyRotateFile({
      dirname: logDir,
      filename: "backend-%DATE%.log",
      datePattern: "YYYY-MM-DD",
      maxFiles: "14d"
    })
  ]
});
