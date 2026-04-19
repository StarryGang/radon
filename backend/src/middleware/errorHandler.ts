import type { NextFunction, Request, Response } from "express";
import { logger } from "../utils/logger.js";
import { respondError } from "../utils/api.js";

export function errorHandler(error: unknown, _request: Request, response: Response, _next: NextFunction): void {
  logger.error(error instanceof Error ? error.stack ?? error.message : String(error));
  respondError(response, "INTERNAL_ERROR", error instanceof Error ? error.message : "Unexpected server error", 500);
}
