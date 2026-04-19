import { env } from "../config/env.js";
import { logger } from "../utils/logger.js";

interface EmbedField {
  name: string;
  value: string;
  inline?: boolean;
}

interface WebhookEmbed {
  title: string;
  description?: string;
  color: number;
  fields?: EmbedField[];
  timestamp?: string;
}

export class WebhookService {
  async sendAlert(embed: WebhookEmbed): Promise<{ delivered: boolean }> {
    return this.post(env.DISCORD_ALERT_WEBHOOK_URL, embed);
  }

  async sendAudit(embed: WebhookEmbed): Promise<{ delivered: boolean }> {
    const target = env.DISCORD_AUDIT_WEBHOOK_URL ?? env.DISCORD_ALERT_WEBHOOK_URL;
    return this.post(target, embed);
  }

  private async post(url: string, embed: WebhookEmbed): Promise<{ delivered: boolean }> {
    try {
      const response = await fetch(url, {
        method: "POST",
        headers: {
          "Content-Type": "application/json"
        },
        body: JSON.stringify({
          username: "Radon Auth",
          embeds: [
            {
              ...embed,
              timestamp: embed.timestamp ?? new Date().toISOString()
            }
          ]
        })
      });

      if (!response.ok) {
        logger.warn(`Webhook delivery failed with status ${response.status}`);
        return { delivered: false };
      }

      return { delivered: true };
    } catch (error) {
      logger.warn(`Webhook delivery error: ${error instanceof Error ? error.message : String(error)}`);
      return { delivered: false };
    }
  }
}
