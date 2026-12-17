export interface Env {
  /** Anthropic API-sleutel: `wrangler secret put ANTHROPIC_API_KEY` */
  ANTHROPIC_API_KEY: string;
  /** Gedeelde sleutel die de apps meesturen in de header X-App-Token: `wrangler secret put APP_TOKEN` */
  APP_TOKEN: string;
  /** D1-database voor accounts, honden en gebeurtenissen (binding `DB`). */
  DB: D1Database;
  /** Optioneel, voor pushmeldingen: `wrangler secret put APNS_KEY_ID` (key-id van de .p8-sleutel) */
  APNS_KEY_ID?: string;
  /** Optioneel: `wrangler secret put APNS_TEAM_ID` */
  APNS_TEAM_ID?: string;
  /** Optioneel: inhoud van het .p8-bestand (PKCS8 PEM): `wrangler secret put APNS_PRIVATE_KEY` */
  APNS_PRIVATE_KEY?: string;
  /** Optioneel: bundle-id van de app, bv. app.mydog.ios: `wrangler secret put APNS_TOPIC` */
  APNS_TOPIC?: string;
}
