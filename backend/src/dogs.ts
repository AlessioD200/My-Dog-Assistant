import { authenticate, requireMember } from "./auth";
import { HttpError, json, noContent, parse, readJson } from "./http";
import type { RouteContext } from "./router";
import { CreateDogSchema, JoinSchema, UpdateDogSchema, normalizeId } from "./syncSchema";

const INVITE_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"; // zonder 0, O, 1, I en L
const INVITE_LENGTH = 8;
const INVITE_VALID_MS = 7 * 24 * 60 * 60 * 1000;
const INVITE_MAX_USES = 20;

interface MemberRow {
  userId: string;
  name: string;
  role: string;
}

/** Haalt het dog-id uit het pad; een ongeldig id kan geen hond zijn en geeft dus ook 404. */
function dogIdFrom({ params }: RouteContext): string {
  const id = normalizeId(params.id ?? "");
  if (!id) throw new HttpError(404, "Hond niet gevonden.");
  return id;
}

async function loadMembers(db: D1Database, dogId: string): Promise<MemberRow[]> {
  const { results } = await db
    .prepare(
      `SELECT u.id AS userId, u.name AS name, m.role AS role
       FROM members m JOIN users u ON u.id = m.user_id
       WHERE m.dog_id = ? ORDER BY m.joined_at, u.id`,
    )
    .bind(dogId)
    .all<MemberRow>();
  return results;
}

async function loadDog(db: D1Database, dogId: string) {
  const row = await db
    .prepare("SELECT id, profile, version FROM dogs WHERE id = ?")
    .bind(dogId)
    .first<{ id: string; profile: string; version: number }>();
  if (!row) throw new HttpError(404, "Hond niet gevonden.");
  return {
    id: row.id,
    profile: JSON.parse(row.profile) as unknown,
    version: row.version,
    members: await loadMembers(db, dogId),
  };
}

export async function createDog(context: RouteContext): Promise<Response> {
  const { request, env } = context;
  const user = await authenticate(request, env.DB);
  const { id, profile } = parse(CreateDogSchema, await readJson(request, 64 * 1024));
  const now = Date.now();

  // De eigenaar wordt alleen toegevoegd als de hond echt is aangemaakt (changes() > 0).
  const [created] = await env.DB.batch([
    env.DB.prepare(
      "INSERT INTO dogs (id, profile, version, created_at, updated_at) VALUES (?, ?, 1, ?, ?) ON CONFLICT(id) DO NOTHING",
    ).bind(id, JSON.stringify(profile), now, now),
    env.DB.prepare(
      "INSERT INTO members (dog_id, user_id, role, joined_at) SELECT ?, ?, 'owner', ? WHERE changes() > 0",
    ).bind(id, user.id, now),
  ]);
  if (!created || created.meta.changes === 0) throw new HttpError(409, "Deze hond bestaat al.");
  return json({ dogId: id, version: 1 }, 201);
}

export async function updateDog(context: RouteContext): Promise<Response> {
  const { request, env } = context;
  const user = await authenticate(request, env.DB);
  const dogId = dogIdFrom(context);
  const { profile } = parse(UpdateDogSchema, await readJson(request, 64 * 1024));

  const row = await env.DB.prepare(
    `UPDATE dogs SET profile = ?, version = version + 1, updated_at = ?
     WHERE id = ? AND EXISTS (SELECT 1 FROM members WHERE dog_id = ? AND user_id = ?)
     RETURNING version`,
  )
    .bind(JSON.stringify(profile), Date.now(), dogId, dogId, user.id)
    .first<{ version: number }>();
  if (!row) throw new HttpError(404, "Hond niet gevonden.");
  return json({ version: row.version });
}

export async function getDog(context: RouteContext): Promise<Response> {
  const { request, env } = context;
  const user = await authenticate(request, env.DB);
  const dogId = dogIdFrom(context);
  await requireMember(env.DB, dogId, user.id);
  return json(await loadDog(env.DB, dogId));
}

function generateInviteCode(): string {
  // Verwerp bytes buiten het grootste veelvoud van het alfabet, zodat elk teken even waarschijnlijk is.
  const limit = 256 - (256 % INVITE_ALPHABET.length);
  let code = "";
  while (code.length < INVITE_LENGTH) {
    for (const byte of crypto.getRandomValues(new Uint8Array(16))) {
      if (byte < limit && code.length < INVITE_LENGTH) code += INVITE_ALPHABET[byte % INVITE_ALPHABET.length];
    }
  }
  return code;
}

/** Haalt streepjes en spaties weg en maakt hoofdletters; `undefined` als het geen geldige code kan zijn. */
export function normalizeInviteCode(input: string): string | undefined {
  const code = input.replace(/[\s-]/g, "").toUpperCase();
  if (code.length !== INVITE_LENGTH) return undefined;
  return [...code].every((char) => INVITE_ALPHABET.includes(char)) ? code : undefined;
}

export async function createInvite(context: RouteContext): Promise<Response> {
  const { request, env, url } = context;
  const user = await authenticate(request, env.DB);
  const dogId = dogIdFrom(context);
  await requireMember(env.DB, dogId, user.id);

  const now = Date.now();
  const expiresAt = now + INVITE_VALID_MS;
  for (let attempt = 0; attempt < 5; attempt++) {
    const code = generateInviteCode();
    const result = await env.DB.prepare(
      `INSERT INTO invites (code, dog_id, created_by, created_at, expires_at, uses, max_uses)
       VALUES (?, ?, ?, ?, ?, 0, ?) ON CONFLICT(code) DO NOTHING`,
    )
      .bind(code, dogId, user.id, now, expiresAt, INVITE_MAX_USES)
      .run();
    if (result.meta.changes > 0) {
      return json({ code, expiresAt, link: `${url.origin}/join/${code}` });
    }
  }
  throw new Error("Geen unieke uitnodigingscode gevonden.");
}

export async function joinWithInvite({ request, env }: RouteContext): Promise<Response> {
  const user = await authenticate(request, env.DB);
  const { code: rawCode } = parse(JoinSchema, await readJson(request, 2 * 1024));
  const code = normalizeInviteCode(rawCode);
  const notFound = new HttpError(404, "Deze uitnodigingscode bestaat niet.");
  if (!code) throw notFound;

  const invite = await env.DB.prepare(
    "SELECT dog_id AS dogId, expires_at AS expiresAt, uses, max_uses AS maxUses FROM invites WHERE code = ?",
  )
    .bind(code)
    .first<{ dogId: string; expiresAt: number; uses: number; maxUses: number }>();
  if (!invite) throw notFound;

  const existing = await env.DB.prepare("SELECT 1 AS found FROM members WHERE dog_id = ? AND user_id = ?")
    .bind(invite.dogId, user.id)
    .first();
  if (!existing) {
    const now = Date.now();
    if (invite.expiresAt <= now) throw new HttpError(410, "Deze uitnodiging is verlopen.");
    const claimed = await env.DB.prepare(
      "UPDATE invites SET uses = uses + 1 WHERE code = ? AND uses < max_uses AND expires_at > ?",
    )
      .bind(code, now)
      .run();
    if (claimed.meta.changes === 0) {
      throw new HttpError(410, "Deze uitnodiging is al het maximale aantal keer gebruikt.");
    }
    await env.DB.prepare(
      "INSERT INTO members (dog_id, user_id, role, joined_at) VALUES (?, ?, 'member', ?) ON CONFLICT DO NOTHING",
    )
      .bind(invite.dogId, user.id, now)
      .run();
  }

  const dog = await loadDog(env.DB, invite.dogId);
  return json({ dogId: dog.id, ...dog });
}

export async function leaveDog(context: RouteContext): Promise<Response> {
  const { request, env } = context;
  const user = await authenticate(request, env.DB);
  const dogId = dogIdFrom(context);
  await requireMember(env.DB, dogId, user.id);

  const noMembers = "NOT EXISTS (SELECT 1 FROM members WHERE dog_id = ?)";
  await env.DB.batch([
    env.DB.prepare("DELETE FROM members WHERE dog_id = ? AND user_id = ?").bind(dogId, user.id),
    // Is er geen eigenaar meer, dan wordt het langst aanwezige lid de nieuwe eigenaar.
    env.DB.prepare(
      `UPDATE members SET role = 'owner'
       WHERE dog_id = ? AND NOT EXISTS (SELECT 1 FROM members WHERE dog_id = ? AND role = 'owner')
         AND user_id = (SELECT user_id FROM members WHERE dog_id = ? ORDER BY joined_at, user_id LIMIT 1)`,
    ).bind(dogId, dogId, dogId),
    // Het laatste lid dat vertrekt ruimt de hond op.
    env.DB.prepare(`DELETE FROM events WHERE dog_id = ? AND ${noMembers}`).bind(dogId, dogId),
    env.DB.prepare(`DELETE FROM invites WHERE dog_id = ? AND ${noMembers}`).bind(dogId, dogId),
    env.DB.prepare(`DELETE FROM dogs WHERE id = ? AND ${noMembers}`).bind(dogId, dogId),
  ]);
  return noContent();
}

export async function removeMember(context: RouteContext): Promise<Response> {
  const { request, env, params } = context;
  const user = await authenticate(request, env.DB);
  const dogId = dogIdFrom(context);
  const role = await requireMember(env.DB, dogId, user.id);
  if (role !== "owner") throw new HttpError(403, "Alleen de eigenaar kan leden verwijderen.");

  const targetId = (params.userId ?? "").toLowerCase();
  if (targetId === user.id) throw new HttpError(400, "Gebruik 'verlaat hond' om jezelf te verwijderen.");
  const result = await env.DB.prepare("DELETE FROM members WHERE dog_id = ? AND user_id = ?")
    .bind(dogId, targetId)
    .run();
  if (result.meta.changes === 0) throw new HttpError(404, "Lid niet gevonden.");
  return noContent();
}
