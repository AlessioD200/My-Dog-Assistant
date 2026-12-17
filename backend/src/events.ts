import { notifyMembers } from "./apns";
import { authenticate, requireMember } from "./auth";
import { HttpError, json, parse, readJson } from "./http";
import type { RouteContext } from "./router";
import { ListEventsSchema, PostEventsSchema, normalizeId } from "./syncSchema";

const EVENT_RETENTION_MS = 60 * 24 * 60 * 60 * 1000;
const MAX_LIST_LIMIT = 500;

function dogIdFrom({ params }: RouteContext): string {
  const id = normalizeId(params.id ?? "");
  if (!id) throw new HttpError(404, "Hond niet gevonden.");
  return id;
}

export async function postEvents(context: RouteContext): Promise<Response> {
  const { request, env, ctx } = context;
  const user = await authenticate(request, env.DB);
  const dogId = dogIdFrom(context);
  await requireMember(env.DB, dogId, user.id);
  const { events } = parse(PostEventsSchema, await readJson(request, 256 * 1024));

  const now = Date.now();
  const insert = env.DB.prepare(
    `INSERT INTO events (dog_id, id, kind, at, payload, user_id, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)
     ON CONFLICT(dog_id, id) DO NOTHING`,
  );
  const results = await env.DB.batch([
    ...events.map((event) =>
      insert.bind(dogId, event.id, event.kind, event.at, JSON.stringify(event.payload), user.id, now),
    ),
    env.DB.prepare("SELECT COALESCE(MAX(seq), 0) AS cursor FROM events WHERE dog_id = ?").bind(dogId),
  ]);

  // Alleen echt nieuwe gebeurtenissen tellen mee en geven een melding; dubbele posts worden genegeerd.
  const fresh = events.filter((_, i) => (results[i]?.meta.changes ?? 0) > 0);
  const cursor = (results[events.length]?.results[0] as { cursor: number } | undefined)?.cursor ?? 0;

  if (fresh.length > 0) {
    ctx.waitUntil(
      notifyMembers(env, {
        dogId,
        authorId: user.id,
        authorName: user.name,
        events: fresh.map(({ kind, payload }) => ({ kind, payload })),
      }),
    );
  }
  ctx.waitUntil(
    env.DB.prepare("DELETE FROM events WHERE dog_id = ? AND created_at < ?")
      .bind(dogId, now - EVENT_RETENTION_MS)
      .run()
      .catch((err: unknown) => console.warn("Oude gebeurtenissen opruimen mislukt:", err)),
  );

  return json({ accepted: fresh.length, cursor });
}

export async function listEvents(context: RouteContext): Promise<Response> {
  const { request, env, url } = context;
  const user = await authenticate(request, env.DB);
  const dogId = dogIdFrom(context);
  await requireMember(env.DB, dogId, user.id);

  const query = parse(ListEventsSchema, {
    ...(url.searchParams.has("after") && { after: url.searchParams.get("after") }),
    ...(url.searchParams.has("limit") && { limit: url.searchParams.get("limit") }),
  });
  const limit = Math.min(query.limit, MAX_LIST_LIMIT);

  const { results } = await env.DB.prepare(
    `SELECT e.seq AS seq, e.id AS id, e.kind AS kind, e.at AS at, e.payload AS payload,
            e.user_id AS userId, u.name AS userName
     FROM events e JOIN users u ON u.id = e.user_id
     WHERE e.dog_id = ? AND e.seq > ? ORDER BY e.seq LIMIT ?`,
  )
    .bind(dogId, query.after, limit + 1)
    .all<{
      seq: number;
      id: string;
      kind: string;
      at: number;
      payload: string;
      userId: string;
      userName: string;
    }>();

  const hasMore = results.length > limit;
  const page = results
    .slice(0, limit)
    .map((row) => ({ ...row, payload: JSON.parse(row.payload) as unknown }));
  return json({ events: page, cursor: page.at(-1)?.seq ?? query.after, hasMore });
}
