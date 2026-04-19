import { webcrypto } from "node:crypto";
import { env } from "../config/env.js";

export interface SessionClaims {
  sessionId: string;
  userId: string;
  discordId: string | null;
  rank: string;
}

function normalizePem(value: string): string {
  return value.replace(/\\n/g, "\n");
}

type JoseModule = typeof import("jose");

let joseModulePromise: Promise<JoseModule> | null = null;

async function loadJose(): Promise<JoseModule> {
  if (!("crypto" in globalThis) || !globalThis.crypto) {
    Reflect.set(globalThis, "crypto", webcrypto);
  }

  if (!joseModulePromise) {
    joseModulePromise = import("jose");
  }

  return joseModulePromise;
}

export class TokenService {
  async issueSessionToken(claims: SessionClaims): Promise<{ token: string; expiresAt: Date }> {
    const { importPKCS8, SignJWT } = await loadJose();
    const privateKey = await importPKCS8(normalizePem(env.JWT_PRIVATE_KEY), "RS256");
    const expiresAt = new Date(Date.now() + env.JWT_EXPIRY_MINUTES * 60 * 1000);

    const token = await new SignJWT({
      discordId: claims.discordId,
      rank: claims.rank
    })
      .setProtectedHeader({ alg: "RS256" })
      .setIssuedAt()
      .setIssuer(env.JWT_ISSUER)
      .setAudience(env.JWT_AUDIENCE)
      .setSubject(claims.userId)
      .setJti(claims.sessionId)
      .setExpirationTime(expiresAt)
      .sign(privateKey);

    return { token, expiresAt };
  }

  async verifySessionToken(token: string): Promise<{ valid: boolean; claims: SessionClaims | null; reason: string }> {
    try {
      const { importSPKI, jwtVerify } = await loadJose();
      const publicKey = await importSPKI(normalizePem(env.JWT_PUBLIC_KEY), "RS256");
      const verified = await jwtVerify(token, publicKey, {
        issuer: env.JWT_ISSUER,
        audience: env.JWT_AUDIENCE
      });

      return {
        valid: true,
        claims: {
          sessionId: verified.payload.jti ?? "",
          userId: verified.payload.sub ?? "",
          discordId: typeof verified.payload.discordId === "string" ? verified.payload.discordId : null,
          rank: typeof verified.payload.rank === "string" ? verified.payload.rank : "USER"
        },
        reason: "VALID"
      };
    } catch (error) {
      return {
        valid: false,
        claims: null,
        reason: error instanceof Error ? error.message : "TOKEN_INVALID"
      };
    }
  }
}
