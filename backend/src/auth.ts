import { base64url, sha256Hex } from "./encoding";
import { HttpError } from "./http";

export interface AuthUser {
  id: string;
  name: string;
}

export async function generateToken(): Promise<{ token: string; hash: string }> {
  const token = base64url(crypto.getRandomValues(new Uint8Array(32)));
  return { token, hash: await sha256Hex(token) };
}

/** Zoekt de gebruiker bij `Authorization: Bearer <token>`; alleen de hash komt in de query. */
export async function authenticate(request: Request, db: D1Database): Promise<AuthUser> {
  const match = /^Bearer ([A-Za-z0-9_-]{43})$/.exec(request.headers.get("authorization") ?? "");
  if (!match?.[1]) throw new HttpError(401, "Niet ingelogd.");
  const user = await db
    .prepare("SELECT id, name FROM users WHERE token_hash = ?")
    .bind(await sha256Hex(match[1]))
    .first<AuthUser>();
  if (!user) throw new HttpError(401, "Niet ingelogd.");
  return user;
}

export type Role = "owner" | "member";

/** Geeft 404 (geen 403) aan niet-leden, zodat het bestaan van een hond niet lekt. */
export async function requireMember(db: D1Database, dogId: string, userId: string): Promise<Role> {
  const row = await db
    .prepare("SELECT role FROM members WHERE dog_id = ? AND user_id = ?")
    .bind(dogId, userId)
    .first<{ role: Role }>();
  if (!row) throw new HttpError(404, "Hond niet gevonden.");
  return row.role;
}
