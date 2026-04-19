import cors from "cors";
import express from "express";
import helmet from "helmet";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { env, parseOrigins } from "./config/env.js";
import { pool } from "./db/pool.js";
import { errorHandler } from "./middleware/errorHandler.js";
import adminRoutes from "./routes/adminRoutes.js";
import authRoutes from "./routes/authRoutes.js";
import { logger } from "./utils/logger.js";

const app = express();
const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const downloadsDir = path.resolve(__dirname, "../../downloads");

fs.mkdirSync(downloadsDir, { recursive: true });

app.set("trust proxy", true);
app.use(helmet());
app.use(cors({
  origin: parseOrigins()[0] === "*" ? true : parseOrigins()
}));
app.use(express.json({ limit: "1mb" }));
app.use("/downloads", express.static(downloadsDir, {
  fallthrough: true,
  index: false,
  maxAge: "1h"
}));

app.get("/health", async (_request, response) => {
  const dbResult = await pool.query("SELECT 1");
  response.json({
    success: true,
    data: {
      status: "ok",
      db: dbResult.rowCount === 1 ? "connected" : "unknown"
    },
    error: null,
    code: "HEALTHY",
    timestamp: Date.now()
  });
});

app.use("/auth", authRoutes);
app.use("/admin", adminRoutes);
app.use(errorHandler);

app.listen(env.PORT, () => {
  logger.info(`Radon auth backend listening on port ${env.PORT}`);
});
