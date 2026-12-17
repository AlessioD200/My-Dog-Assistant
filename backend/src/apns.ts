import { base64url } from "./encoding";
import type { Env } from "./env";
import { LegacyOutsideActivitySchema, MealPayloadSchema, OutsideActivitiesSchema } from "./syncSchema";

const FALLBACK_DOG_NAME = "je hond";
const MAX_PUSHES_PER_REQUEST = 3;
const JWT_LIFETIME_MS = 40 * 60 * 1000;

export interface PushEvent {
  kind: string;
  payload: Record<string, unknown>;
}

export interface Notification {
  title: string;
  body: string;
}

type OutsideActivity = "walk" | "pee" | "poop" | "other";

/** " (wandeling, klein en groot toilet)": vaste volgorde, plas + poep samen, "other" telt niet mee. */
function outsideSuffix(activities: OutsideActivity[]): string {
  const walk = activities.includes("walk");
  const pee = activities.includes("pee");
  const poop = activities.includes("poop");
  const toilet = pee && poop ? "klein en groot toilet" : pee ? "klein toilet" : poop ? "groot toilet" : "";
  const labels = [walk ? "wandeling" : "", toilet].filter(Boolean);
  if (labels.length === 0) return "";
  return ` (${labels.join(pee && poop ? ", " : " en ")})`;
}

function outsideActivities(payload: Record<string, unknown>): OutsideActivity[] | null {
  const activities = OutsideActivitiesSchema.safeParse(payload.activities);
  if (activities.success) return activities.data;
  const legacy = LegacyOutsideActivitySchema.safeParse(payload.activity);
  if (!legacy.success) return null;
  return legacy.data === "pee_poop" ? ["pee", "poop"] : [legacy.data];
}

const MEAL_TEXT = {
  FOOD: {
    EATEN: "heeft gegeten",
    PARTIAL: "at maar een deel",
    REFUSED: "wilde niet eten",
  },
  WATER: {
    EATEN: "heeft gedronken",
    PARTIAL: "dronk maar een beetje",
    REFUSED: "wilde niet drinken",
  },
} as const;

function clean(value: unknown, maxLength: number): string {
  return typeof value === "string" ? value.trim().slice(0, maxLength) : "";
}

/**
 * Naam van de hond: de entry in `profile.dogs` met `dogId` (hoofdletterongevoelig), anders de eerste hond,
 * anders het oude `profile.dog.name`, en anders "je hond".
 */
export function dogNameFromProfile(profile: unknown, dogId?: unknown): string {
  type Named = { name?: unknown };
  const root = profile as { dogs?: unknown; dog?: Named } | null | undefined;
  const entries = Array.isArray(root?.dogs)
    ? (root.dogs as ({ id?: unknown; dog?: Named } | null | undefined)[])
    : [];
  const wanted = typeof dogId === "string" ? dogId.trim().toLowerCase() : "";
  const match = wanted
    ? entries.find((entry) => typeof entry?.id === "string" && entry.id.toLowerCase() === wanted)
    : undefined;
  return (
    clean(match?.dog?.name, 60) ||
    clean(entries[0]?.dog?.name, 60) ||
    clean(root?.dog?.name, 60) ||
    FALLBACK_DOG_NAME
  );
}

/** Stelt de Nederlandse melding samen; `null` voor onbekende soorten of onvolledige gegevens. */
export function composeNotification(
  event: PushEvent,
  authorName: string,
  dogName?: string | null,
): Notification | null {
  const dog = clean(dogName, 60) || FALLBACK_DOG_NAME;
  const author = clean(authorName, 40);

  if (event.kind === "outside") {
    const activities = outsideActivities(event.payload);
    if (!activities) return null;
    return { title: dog, body: `${author} is buiten geweest met ${dog}${outsideSuffix(activities)}` };
  }

  if (event.kind === "meal") {
    const parsed = MealPayloadSchema.safeParse(event.payload);
    if (!parsed.success) return null;
    const label = clean(parsed.data.itemLabel, 80);
    const text = MEAL_TEXT[parsed.data.mealType][parsed.data.outcome];
    return { title: dog, body: `${author} meldt: ${dog} ${text}${label ? ` (${label})` : ""}` };
  }

  return null;
}

function pemToBytes(pem: string): Uint8Array {
  const base64 = pem
    .replace(/\\n/g, "\n")
    .replace(/-----(BEGIN|END)[A-Z ]*-----/g, "")
    .replace(/\s+/g, "");
  return Uint8Array.from(atob(base64), (char) => char.charCodeAt(0));
}

interface Credentials {
  keyId: string;
  teamId: string;
  privateKey: string;
  topic: string;
}

function credentialsFrom(env: Env): Credentials | undefined {
  const { APNS_KEY_ID: keyId, APNS_TEAM_ID: teamId, APNS_PRIVATE_KEY: privateKey, APNS_TOPIC: topic } = env;
  return keyId && teamId && privateKey && topic ? { keyId, teamId, privateKey, topic } : undefined;
}

let cachedToken: { cacheKey: string; jwt: string; issuedAt: number } | undefined;

/** Provider-JWT (ES256); Apple wil dat hij tussen 20 en 60 minuten oud is, dus we hergebruiken hem 40 minuten. */
async function providerToken(credentials: Credentials, now = Date.now()): Promise<string> {
  const cacheKey = `${credentials.keyId}|${credentials.teamId}|${credentials.privateKey}`;
  if (cachedToken?.cacheKey === cacheKey && now - cachedToken.issuedAt < JWT_LIFETIME_MS) {
    return cachedToken.jwt;
  }

  const encoder = new TextEncoder();
  const header = base64url(encoder.encode(JSON.stringify({ alg: "ES256", kid: credentials.keyId })));
  const claims = base64url(
    encoder.encode(JSON.stringify({ iss: credentials.teamId, iat: Math.floor(now / 1000) })),
  );
  const key = await crypto.subtle.importKey(
    "pkcs8",
    pemToBytes(credentials.privateKey),
    { name: "ECDSA", namedCurve: "P-256" },
    false,
    ["sign"],
  );
  const signature = await crypto.subtle.sign(
    { name: "ECDSA", hash: "SHA-256" },
    key,
    encoder.encode(`${header}.${claims}`),
  );
  const jwt = `${header}.${claims}.${base64url(new Uint8Array(signature))}`;
  cachedToken = { cacheKey, jwt, issuedAt: now };
  return jwt;
}

interface Device {
  pushToken: string;
  environment: string;
}

async function sendPush(
  env: Env,
  credentials: Credentials,
  device: Device,
  notification: Notification,
  dogId: string,
): Promise<void> {
  const host = device.environment === "production" ? "api.push.apple.com" : "api.sandbox.push.apple.com";
  const response = await fetch(`https://${host}/3/device/${device.pushToken}`, {
    method: "POST",
    headers: {
      authorization: `bearer ${await providerToken(credentials)}`,
      "apns-topic": credentials.topic,
      "apns-push-type": "alert",
      "apns-priority": "10",
      "content-type": "application/json",
    },
    body: JSON.stringify({
      aps: {
        alert: { title: notification.title, body: notification.body },
        sound: "default",
        "content-available": 1,
        "thread-id": dogId,
      },
      dogId,
    }),
  });
  if (response.ok) return;

  const reason = ((await response.json().catch(() => ({}))) as { reason?: string }).reason ?? "";
  if (response.status === 410 || reason === "BadDeviceToken" || reason === "Unregistered") {
    await env.DB.prepare("DELETE FROM devices WHERE push_token = ?").bind(device.pushToken).run();
  } else if (reason === "ExpiredProviderToken" || reason === "InvalidProviderToken") {
    cachedToken = undefined;
  }
  console.warn(`APNs gaf status ${response.status} ${reason}`);
}

/** Alleen de melding loggen, nooit het hele foutobject: dat kan een pushtoken bevatten. */
function errorText(err: unknown): string {
  return err instanceof Error ? err.message : "onbekende fout";
}

export interface NewEvents {
  dogId: string;
  authorId: string;
  authorName: string;
  events: PushEvent[];
}

/** Stuurt de leden die niet de auteur zijn een melding. Best effort: een fout breekt nooit het verzoek af. */
export async function notifyMembers(env: Env, { dogId, authorId, authorName, events }: NewEvents) {
  try {
    const credentials = credentialsFrom(env);
    if (!credentials || events.length === 0) return;

    const dog = await env.DB.prepare("SELECT profile FROM dogs WHERE id = ?")
      .bind(dogId)
      .first<{ profile: string }>();
    if (!dog) return;
    const profile = JSON.parse(dog.profile);

    const notifications = events
      .map((event) =>
        composeNotification(event, authorName, dogNameFromProfile(profile, event.payload.dogId)),
      )
      .filter((notification): notification is Notification => notification !== null)
      .slice(0, MAX_PUSHES_PER_REQUEST);
    if (notifications.length === 0) return;

    const { results: devices } = await env.DB.prepare(
      `SELECT d.push_token AS pushToken, d.environment AS environment
       FROM devices d JOIN members m ON m.user_id = d.user_id
       WHERE m.dog_id = ? AND d.user_id != ?`,
    )
      .bind(dogId, authorId)
      .all<Device>();

    const results = await Promise.allSettled(
      notifications.flatMap((notification) =>
        devices.map((device) => sendPush(env, credentials, device, notification, dogId)),
      ),
    );
    for (const result of results) {
      if (result.status === "rejected") console.warn("Pushmelding mislukt:", errorText(result.reason));
    }
  } catch (err) {
    console.warn("Pushmeldingen mislukt:", errorText(err));
  }
}
