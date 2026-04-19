import type { NextFunction, Request, Response } from "express";
import { env } from "../config/env.js";
import { respondError } from "../utils/api.js";

export function adminAuth(request: Request, response: Response, next: NextFunction): void {
  const supplied = request.header("X-Admin-Secret");
  if (!supplied || supplied !== env.ADMIN_SECRET) {
    respondError(response, "ADMIN_AUTH_FAILED", "Missing or invalid admin secret", 401);
    return;
  }
  next();
}
