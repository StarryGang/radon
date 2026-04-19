import type { Response } from "express";
import type { ApiEnvelope } from "../models/contracts.js";

export function respondOk<T>(response: Response, data: T, code = "OK", status = 200): Response<ApiEnvelope<T>> {
  return response.status(status).json({
    success: true,
    data,
    error: null,
    code,
    timestamp: Date.now()
  });
}

export function respondError(
  response: Response,
  code: string,
  error: string,
  status = 400
): Response<ApiEnvelope<null>> {
  return response.status(status).json({
    success: false,
    data: null,
    error,
    code,
    timestamp: Date.now()
  });
}
