import { authenticate, generateToken } from "./auth";
import { sha256Hex } from "./encoding";
import { HttpError, json, noContent, parse, readJson } from "./http";
import type { RouteContext } from "./router";
import {
  CreateUserSchema,
  RegisterDeviceSchema,
  UnregisterDeviceSchema,
  UpdateUserSchema,
} from "./syncSchema";

const SIGNUP_LIMIT_PER_HOUR = 20;
const HOUR_MS = 60 * 60 * 1000;

/** Maximaal een paar nieuwe accounts per uur per IP; zonder header (bv. lokaal) laten we het verzoek door. */
async function enforceSignupLimit(db: D1Database, ip: string | null, now: number): Promise<string | null> {
  if (!ip) return null;
  const ipHash = await sha256Hex(ip);
  const row = await db
    .prepare("SELECT COUNT(*) AS total FROM signups WHERE ip_hash = ? AND created_at > ?")
    .bind(ipHash, now - HOUR_MS)
    .first<{ total: number }>();
  if ((row?.total ?? 0) >= SIGNUP_LIMIT_PER_HOUR) {
    throw new HttpError(429, "Te veel nieuwe accounts vanaf dit netwerk. Probeer het over een uur opnieuw.");
  }
  return ipHash;
}

export async function createUser({ request, env }: RouteContext): Promise<Response> {
  const { name } = parse(CreateUserSchema, await readJson(request, 2 * 1024));
  const now = Date.now();
  const ipHash = await enforceSignupLimit(env.DB, request.headers.get("cf-connecting-ip"), now);

  const userId = crypto.randomUUID();
  const { token, hash } = await generateToken();
  const statements = [
    env.DB.prepare("INSERT INTO users (id, name, token_hash, created_at) VALUES (?, ?, ?, ?)").bind(
      userId,
      name,
      hash,
      now,
    ),
    env.DB.prepare("DELETE FROM signups WHERE created_at < ?").bind(now - HOUR_MS),
  ];
  if (ipHash) {
    statements.push(
      env.DB.prepare("INSERT INTO signups (ip_hash, created_at) VALUES (?, ?)").bind(ipHash, now),
    );
  }
  await env.DB.batch(statements);
  return json({ userId, token }, 201);
}

export async function updateMe({ request, env }: RouteContext): Promise<Response> {
  const user = await authenticate(request, env.DB);
  const { name } = parse(UpdateUserSchema, await readJson(request, 2 * 1024));
  await env.DB.prepare("UPDATE users SET name = ? WHERE id = ?").bind(name, user.id).run();
  return json({ ok: true });
}

export async function registerDevice({ request, env }: RouteContext): Promise<Response> {
  const user = await authenticate(request, env.DB);
  const device = parse(RegisterDeviceSchema, await readJson(request, 2 * 1024));
  await env.DB.prepare(
    `INSERT INTO devices (push_token, user_id, platform, environment, updated_at) VALUES (?, ?, ?, ?, ?)
     ON CONFLICT(push_token) DO UPDATE SET user_id = excluded.user_id, platform = excluded.platform,
       environment = excluded.environment, updated_at = excluded.updated_at`,
  )
    .bind(device.pushToken, user.id, device.platform, device.environment, Date.now())
    .run();
  return noContent();
}

export async function unregisterDevice({ request, env }: RouteContext): Promise<Response> {
  const user = await authenticate(request, env.DB);
  const { pushToken } = parse(UnregisterDeviceSchema, await readJson(request, 2 * 1024));
  await env.DB.prepare("DELETE FROM devices WHERE push_token = ? AND user_id = ?")
    .bind(pushToken, user.id)
    .run();
  return noContent();
}
