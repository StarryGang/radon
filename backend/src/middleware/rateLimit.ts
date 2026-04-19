import rateLimit, { ipKeyGenerator } from "express-rate-limit";

export const authRateLimiter = rateLimit({
  windowMs: 10 * 60 * 1000,
  limit: 5,
  standardHeaders: true,
  legacyHeaders: false,
  keyGenerator: (request) => ipKeyGenerator(request.ip ?? "unknown-ip"),
  handler: (_request, response) => {
    response.status(429).json({
      success: false,
      data: null,
      error: "Too many auth attempts",
      code: "RATE_LIMITED",
      timestamp: Date.now()
    });
  }
});
