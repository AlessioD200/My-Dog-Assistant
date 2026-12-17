import { describe, expect, it } from "vitest";
import { ORIGIN, baseEnv, call, createDog, createUser, mealEvent } from "./helpers";

const db = baseEnv.DB;

describe("accounts", () => {
  it("creates an anonymous user and stores only the token hash", async () => {
    const { status, body } = await call("POST", "/v1/users", { body: { name: "  Anna  " } });
    expect(status).toBe(201);
    expect(body.token).toMatch(/^[A-Za-z0-9_-]{43}$/);
    const row = await db
      .prepare("SELECT name, token_hash FROM users WHERE id = ?")
      .bind(body.userId)
      .first<{ name: string; token_hash: string }>();
    expect(row?.name).toBe("Anna");
    expect(row?.token_hash).toMatch(/^[0-9a-f]{64}$/);
    expect(row?.token_hash).not.toContain(body.token);
  });

  it.each([{}, { name: "   " }, { name: "x".repeat(41) }, { name: 5 }])("rejects name %j", async (body) => {
    const result = await call("POST", "/v1/users", { body });
    expect(result.status).toBe(400);
    expect(typeof result.body.error).toBe("string");
  });

  it("rejects invalid json and oversized bodies", async () => {
    expect((await call("POST", "/v1/users", { body: "{nope" })).status).toBe(400);
    expect((await call("POST", "/v1/users", { body: { name: "A".repeat(5000) } })).status).toBe(413);
  });

  it("requires a valid bearer token on sync endpoints", async () => {
    const { token } = await createUser();
    const wrong = `${token.slice(0, -1)}${token.endsWith("A") ? "B" : "A"}`;
    for (const [method, path] of [
      ["PATCH", "/v1/users/me"],
      ["POST", "/v1/devices"],
      ["POST", "/v1/dogs"],
      ["POST", "/v1/invites/join"],
      ["GET", `/v1/dogs/${crypto.randomUUID()}`],
      ["GET", `/v1/dogs/${crypto.randomUUID()}/events`],
    ] as const) {
      expect((await call(method, path, { body: {} })).status).toBe(401);
      expect((await call(method, path, { body: {}, token: wrong })).status).toBe(401);
      expect(
        (await call(method, path, { body: {}, headers: { authorization: `Basic ${token}` } })).status,
      ).toBe(401);
    }
    const denied = await call("PATCH", "/v1/users/me", { body: { name: "X" } });
    expect(denied.body).toEqual({ error: "Niet ingelogd." });
  });

  it("renames the caller", async () => {
    const { token, userId } = await createUser();
    expect(await call("PATCH", "/v1/users/me", { token, body: { name: "Bea" } })).toMatchObject({
      status: 200,
      body: { ok: true },
    });
    const row = await db
      .prepare("SELECT name FROM users WHERE id = ?")
      .bind(userId)
      .first<{ name: string }>();
    expect(row?.name).toBe("Bea");
    expect((await call("PATCH", "/v1/users/me", { token, body: { name: "" } })).status).toBe(400);
  });

  it("limits sign-ups per IP and fails open without the header", async () => {
    const headers = { "cf-connecting-ip": "203.0.113.7" };
    for (let i = 0; i < 20; i++) {
      expect((await call("POST", "/v1/users", { body: { name: "Gast" }, headers })).status).toBe(201);
    }
    const limited = await call("POST", "/v1/users", { body: { name: "Gast" }, headers });
    expect(limited.status).toBe(429);
    expect(
      (
        await call("POST", "/v1/users", {
          body: { name: "Gast" },
          headers: { "cf-connecting-ip": "203.0.113.8" },
        })
      ).status,
    ).toBe(201);
    expect((await call("POST", "/v1/users", { body: { name: "Gast" } })).status).toBe(201);
  });

  it("keeps the existing endpoints working", async () => {
    expect((await call("GET", "/health")).body).toEqual({ ok: true });
    expect((await call("GET", "/v1/food-check")).status).toBe(404);
    const noKey = await call("POST", "/v1/food-check", { body: { question: "druiven?" } });
    expect(noKey.status).toBe(401);
    expect(noKey.body).toEqual({ error: "Ongeldige app-sleutel." });
    const badBody = await call("POST", "/v1/food-score", {
      body: {},
      headers: { "x-app-token": "geheim" },
      env: { APP_TOKEN: "geheim" },
    });
    expect(badBody.status).toBe(400);
  });
});

describe("devices", () => {
  const pushToken = "ab".repeat(32);

  it("upserts by push token, rebinds to the caller and deletes", async () => {
    const first = await createUser("Een");
    const second = await createUser("Twee");
    const body = { platform: "ios", pushToken: pushToken.toUpperCase(), environment: "development" };
    expect((await call("POST", "/v1/devices", { token: first.token, body })).status).toBe(204);
    expect(
      (
        await call("POST", "/v1/devices", {
          token: second.token,
          body: { ...body, environment: "production" },
        })
      ).status,
    ).toBe(204);

    const row = await db
      .prepare("SELECT user_id, environment FROM devices WHERE push_token = ?")
      .bind(pushToken)
      .first<{ user_id: string; environment: string }>();
    expect(row).toEqual({ user_id: second.userId, environment: "production" });

    // Een ander account kan het token niet verwijderen.
    await call("DELETE", "/v1/devices", { token: first.token, body: { pushToken } });
    expect(
      await db.prepare("SELECT 1 FROM devices WHERE push_token = ?").bind(pushToken).first(),
    ).not.toBeNull();
    expect((await call("DELETE", "/v1/devices", { token: second.token, body: { pushToken } })).status).toBe(
      204,
    );
    expect(await db.prepare("SELECT 1 FROM devices WHERE push_token = ?").bind(pushToken).first()).toBeNull();
  });

  it("validates the payload", async () => {
    const { token } = await createUser();
    for (const body of [
      { platform: "android", pushToken, environment: "production" },
      { platform: "ios", pushToken: "../evil", environment: "production" },
      { platform: "ios", pushToken, environment: "staging" },
    ]) {
      expect((await call("POST", "/v1/devices", { token, body })).status).toBe(400);
    }
  });
});

describe("dogs", () => {
  it("creates a dog, rejects duplicates and returns members", async () => {
    const { token, userId } = await createUser("Anna");
    const id = crypto.randomUUID().toUpperCase();
    const created = await call("POST", "/v1/dogs", {
      token,
      body: { id, profile: { dog: { name: "Rex" } } },
    });
    expect(created.status).toBe(201);
    expect(created.body).toEqual({ dogId: id.toLowerCase(), version: 1 });

    const dup = await call("POST", "/v1/dogs", { token, body: { id, profile: {} } });
    expect(dup.status).toBe(409);
    expect(dup.body.error).toBeTypeOf("string");

    const other = await createUser("Ander");
    expect((await call("POST", "/v1/dogs", { token: other.token, body: { id, profile: {} } })).status).toBe(
      409,
    );

    const got = await call("GET", `/v1/dogs/${id}`, { token });
    expect(got.body).toEqual({
      id: id.toLowerCase(),
      profile: { dog: { name: "Rex" } },
      version: 1,
      members: [{ userId, name: "Anna", role: "owner" }],
    });
  });

  it("validates id and profile", async () => {
    const { token } = await createUser();
    const id = crypto.randomUUID();
    expect(
      (await call("POST", "/v1/dogs", { token, body: { id: "niet-een-uuid", profile: {} } })).status,
    ).toBe(400);
    expect((await call("POST", "/v1/dogs", { token, body: { id, profile: [] } })).status).toBe(400);
    expect((await call("POST", "/v1/dogs", { token, body: { id, profile: "tekst" } })).status).toBe(400);
    const big = await call("POST", "/v1/dogs", {
      token,
      body: { id, profile: { blob: "x".repeat(33 * 1024) } },
    });
    expect(big.status).toBe(400);
    expect(
      (await call("POST", "/v1/dogs", { token, body: { id, profile: { blob: "x".repeat(30 * 1024) } } }))
        .status,
    ).toBe(201);
  });

  it("updates last-write-wins and bumps the version every time", async () => {
    const { token } = await createUser();
    const id = await createDog(token);
    expect(
      (await call("PUT", `/v1/dogs/${id}`, { token, body: { profile: { dog: { name: "A" } } } })).body,
    ).toEqual({ version: 2 });
    expect(
      (await call("PUT", `/v1/dogs/${id}`, { token, body: { profile: { dog: { name: "A" } } } })).body,
    ).toEqual({ version: 3 });
    const got = await call("GET", `/v1/dogs/${id}`, { token });
    expect(got.body).toMatchObject({ version: 3, profile: { dog: { name: "A" } } });
  });

  it("hides dogs from non-members with 404", async () => {
    const owner = await createUser("Eigenaar");
    const stranger = await createUser("Vreemde");
    const id = await createDog(owner.token);
    const missing = crypto.randomUUID();

    for (const [method, path, body] of [
      ["GET", `/v1/dogs/${id}`, undefined],
      ["PUT", `/v1/dogs/${id}`, { profile: {} }],
      ["POST", `/v1/dogs/${id}/invites`, undefined],
      ["POST", `/v1/dogs/${id}/events`, { events: [mealEvent()] }],
      ["GET", `/v1/dogs/${id}/events`, undefined],
      ["DELETE", `/v1/dogs/${id}/members/me`, undefined],
      ["DELETE", `/v1/dogs/${id}/members/${owner.userId}`, undefined],
    ] as const) {
      const real = await call(method, path, { token: stranger.token, body });
      const unknown = await call(method, path.replace(id, missing), { token: stranger.token, body });
      expect([method, path, real.status]).toEqual([method, path, 404]);
      expect(real.body).toEqual(unknown.body);
    }
    // Niets is gewijzigd.
    expect((await call("GET", `/v1/dogs/${id}`, { token: owner.token })).body.version).toBe(1);
  });
});

describe("invites", () => {
  it("creates a code and lets others join, idempotently", async () => {
    const owner = await createUser("Anna");
    const guest = await createUser("Bram");
    const id = await createDog(owner.token);

    const invite = await call("POST", `/v1/dogs/${id}/invites`, { token: owner.token });
    expect(invite.status).toBe(200);
    const { code, expiresAt, link } = invite.body;
    expect(code).toMatch(/^[ABCDEFGHJKMNPQRSTUVWXYZ2-9]{8}$/);
    expect(link).toBe(`${ORIGIN}/join/${code}`);
    expect(expiresAt - Date.now()).toBeGreaterThan(6.9 * 24 * 3600 * 1000);
    expect(expiresAt - Date.now()).toBeLessThanOrEqual(7 * 24 * 3600 * 1000);

    const dashed = `${code.slice(0, 4)}-${code.slice(4)}`.toLowerCase();
    const joined = await call("POST", "/v1/invites/join", { token: guest.token, body: { code: dashed } });
    expect(joined.status).toBe(200);
    expect(joined.body).toMatchObject({ dogId: id, id, version: 1, profile: { dog: { name: "Rex" } } });
    expect(joined.body.members).toEqual([
      { userId: owner.userId, name: "Anna", role: "owner" },
      { userId: guest.userId, name: "Bram", role: "member" },
    ]);

    const again = await call("POST", "/v1/invites/join", { token: guest.token, body: { code } });
    expect(again.status).toBe(200);
    expect(again.body.members).toHaveLength(2);
    const uses = await db
      .prepare("SELECT uses FROM invites WHERE code = ?")
      .bind(code)
      .first<{ uses: number }>();
    expect(uses?.uses).toBe(1);

    expect((await call("GET", `/v1/dogs/${id}`, { token: guest.token })).status).toBe(200);
  });

  it("rejects unknown, expired and used-up codes", async () => {
    const owner = await createUser();
    const guest = await createUser("Gast");
    const id = await createDog(owner.token);
    const { code } = (await call("POST", `/v1/dogs/${id}/invites`, { token: owner.token })).body;
    const join = (value: string) =>
      call("POST", "/v1/invites/join", { token: guest.token, body: { code: value } });

    expect((await join("ABCD-EFGH")).status).toBe(404);
    expect((await join("0O1I-LLLL")).status).toBe(404);
    expect((await join("")).status).toBe(400);

    await db
      .prepare("UPDATE invites SET expires_at = ? WHERE code = ?")
      .bind(Date.now() - 1000, code)
      .run();
    const expired = await join(code);
    expect(expired.status).toBe(410);
    expect(expired.body.error).toBeTypeOf("string");

    const second = (await call("POST", `/v1/dogs/${id}/invites`, { token: owner.token })).body.code;
    await db.prepare("UPDATE invites SET uses = max_uses WHERE code = ?").bind(second).run();
    expect((await join(second)).status).toBe(410);
    expect((await call("GET", `/v1/dogs/${id}`, { token: guest.token })).status).toBe(404);
  });

  it("allows at most 20 joins", async () => {
    const owner = await createUser();
    const id = await createDog(owner.token);
    const { code } = (await call("POST", `/v1/dogs/${id}/invites`, { token: owner.token })).body;
    await db.prepare("UPDATE invites SET uses = 19 WHERE code = ?").bind(code).run();
    const last = await createUser("Laatste");
    const late = await createUser("Te laat");
    expect((await call("POST", "/v1/invites/join", { token: last.token, body: { code } })).status).toBe(200);
    expect((await call("POST", "/v1/invites/join", { token: late.token, body: { code } })).status).toBe(410);
  });
});

describe("events", () => {
  it("is idempotent per (dog, id) and returns events in order", async () => {
    const owner = await createUser("Anna");
    const id = await createDog(owner.token);
    const first = mealEvent();
    const second = mealEvent({ kind: "weight", payload: { kg: 12 } });

    const posted = await call("POST", `/v1/dogs/${id}/events`, {
      token: owner.token,
      body: { events: [first, second, first] },
    });
    expect(posted.status).toBe(200);
    expect(posted.body.accepted).toBe(2);
    expect(posted.body.cursor).toBeGreaterThan(0);

    const repost = await call("POST", `/v1/dogs/${id}/events`, {
      token: owner.token,
      body: { events: [first, second] },
    });
    expect(repost.body).toEqual({ accepted: 0, cursor: posted.body.cursor });

    const list = await call("GET", `/v1/dogs/${id}/events`, { token: owner.token });
    expect(list.body.events).toHaveLength(2);
    expect(list.body.events[0]).toEqual({
      seq: expect.any(Number),
      id: first.id,
      kind: "meal",
      at: first.at,
      payload: first.payload,
      userId: owner.userId,
      userName: "Anna",
    });
    expect(list.body.events[1].kind).toBe("weight");
    expect(list.body).toMatchObject({ cursor: posted.body.cursor, hasMore: false });
  });

  it("paginates with after and limit", async () => {
    const owner = await createUser();
    const id = await createDog(owner.token);
    const events = Array.from({ length: 5 }, (_, i) => mealEvent({ at: 1000 + i }));
    await call("POST", `/v1/dogs/${id}/events`, { token: owner.token, body: { events } });

    const page1 = (await call("GET", `/v1/dogs/${id}/events?limit=2`, { token: owner.token })).body;
    expect(page1.events.map((e: { id: string }) => e.id)).toEqual(events.slice(0, 2).map((e) => e.id));
    expect(page1.hasMore).toBe(true);
    const page2 = (
      await call("GET", `/v1/dogs/${id}/events?after=${page1.cursor}&limit=2`, { token: owner.token })
    ).body;
    expect(page2.events.map((e: { id: string }) => e.id)).toEqual(events.slice(2, 4).map((e) => e.id));
    expect(page2.hasMore).toBe(true);
    const page3 = (
      await call("GET", `/v1/dogs/${id}/events?after=${page2.cursor}&limit=2`, { token: owner.token })
    ).body;
    expect(page3.events).toHaveLength(1);
    expect(page3.hasMore).toBe(false);
    const empty = (await call("GET", `/v1/dogs/${id}/events?after=${page3.cursor}`, { token: owner.token }))
      .body;
    expect(empty).toEqual({ events: [], cursor: page3.cursor, hasMore: false });

    expect((await call("GET", `/v1/dogs/${id}/events?after=abc`, { token: owner.token })).status).toBe(400);
    expect((await call("GET", `/v1/dogs/${id}/events?limit=0`, { token: owner.token })).status).toBe(400);
    expect((await call("GET", `/v1/dogs/${id}/events?limit=9999`, { token: owner.token })).status).toBe(200);
  });

  it("shows members each other's events but not strangers", async () => {
    const owner = await createUser("Anna");
    const guest = await createUser("Bram");
    const stranger = await createUser("Vreemde");
    const id = await createDog(owner.token);
    const { code } = (await call("POST", `/v1/dogs/${id}/invites`, { token: owner.token })).body;
    await call("POST", "/v1/invites/join", { token: guest.token, body: { code } });

    const event = mealEvent();
    await call("POST", `/v1/dogs/${id}/events`, { token: owner.token, body: { events: [event] } });
    const seen = await call("GET", `/v1/dogs/${id}/events`, { token: guest.token });
    expect(seen.body.events.map((e: { userName: string }) => e.userName)).toEqual(["Anna"]);

    expect((await call("GET", `/v1/dogs/${id}/events`, { token: stranger.token })).status).toBe(404);
    // Een vreemde kan hetzelfde event-id niet gebruiken om iets te schrijven.
    expect(
      (await call("POST", `/v1/dogs/${id}/events`, { token: stranger.token, body: { events: [event] } }))
        .status,
    ).toBe(404);
  });

  it("validates batches and payloads", async () => {
    const owner = await createUser();
    const id = await createDog(owner.token);
    const post = (events: unknown[]) =>
      call("POST", `/v1/dogs/${id}/events`, { token: owner.token, body: { events } });

    expect((await post([])).status).toBe(400);
    expect((await post(Array.from({ length: 51 }, () => mealEvent()))).status).toBe(400);
    expect((await post(Array.from({ length: 50 }, () => mealEvent()))).body.accepted).toBe(50);
    expect((await post([mealEvent({ id: "nope" })])).status).toBe(400);
    expect((await post([mealEvent({ at: "nu" })])).status).toBe(400);
    expect((await post([mealEvent({ payload: [] })])).status).toBe(400);
    expect((await post([mealEvent({ payload: { blob: "x".repeat(5000) } })])).status).toBe(400);
    expect((await post([mealEvent({ kind: "" })])).status).toBe(400);
  });

  it("removes events older than 60 days when posting", async () => {
    const owner = await createUser();
    const id = await createDog(owner.token);
    const old = mealEvent();
    await call("POST", `/v1/dogs/${id}/events`, { token: owner.token, body: { events: [old] } });
    await db
      .prepare("UPDATE events SET created_at = ? WHERE id = ?")
      .bind(Date.now() - 61 * 24 * 3600 * 1000, old.id)
      .run();
    await call("POST", `/v1/dogs/${id}/events`, { token: owner.token, body: { events: [mealEvent()] } });
    const list = await call("GET", `/v1/dogs/${id}/events`, { token: owner.token });
    expect(list.body.events).toHaveLength(1);
    expect(list.body.events[0].id).not.toBe(old.id);
  });
});

describe("leaving and removing members", () => {
  it("deletes the dog, events and invites when the last member leaves", async () => {
    const owner = await createUser();
    const guest = await createUser("Gast");
    const id = await createDog(owner.token);
    const { code } = (await call("POST", `/v1/dogs/${id}/invites`, { token: owner.token })).body;
    await call("POST", "/v1/invites/join", { token: guest.token, body: { code } });
    await call("POST", `/v1/dogs/${id}/events`, { token: owner.token, body: { events: [mealEvent()] } });

    expect((await call("DELETE", `/v1/dogs/${id}/members/me`, { token: owner.token })).status).toBe(204);
    expect((await call("GET", `/v1/dogs/${id}`, { token: owner.token })).status).toBe(404);
    const stillThere = await call("GET", `/v1/dogs/${id}`, { token: guest.token });
    expect(stillThere.body.members).toEqual([
      expect.objectContaining({ userId: guest.userId, role: "owner" }),
    ]);

    expect((await call("DELETE", `/v1/dogs/${id}/members/me`, { token: guest.token })).status).toBe(204);
    for (const table of ["dogs", "events", "invites", "members"]) {
      const column = table === "dogs" ? "id" : "dog_id";
      const row = await db.prepare(`SELECT 1 FROM ${table} WHERE ${column} = ?`).bind(id).first();
      expect([table, row]).toEqual([table, null]);
    }
  });

  it("lets only the owner remove other members", async () => {
    const owner = await createUser("Anna");
    const guest = await createUser("Bram");
    const id = await createDog(owner.token);
    const { code } = (await call("POST", `/v1/dogs/${id}/invites`, { token: owner.token })).body;
    await call("POST", "/v1/invites/join", { token: guest.token, body: { code } });

    expect(
      (await call("DELETE", `/v1/dogs/${id}/members/${owner.userId}`, { token: guest.token })).status,
    ).toBe(403);
    expect(
      (await call("DELETE", `/v1/dogs/${id}/members/${owner.userId}`, { token: owner.token })).status,
    ).toBe(400);
    expect(
      (await call("DELETE", `/v1/dogs/${id}/members/${crypto.randomUUID()}`, { token: owner.token })).status,
    ).toBe(404);
    expect(
      (await call("DELETE", `/v1/dogs/${id}/members/${guest.userId}`, { token: owner.token })).status,
    ).toBe(204);
    expect((await call("GET", `/v1/dogs/${id}`, { token: guest.token })).status).toBe(404);
    expect((await call("GET", `/v1/dogs/${id}`, { token: owner.token })).status).toBe(200);
  });
});

describe("join page", () => {
  it("renders the invite without touching the database", async () => {
    const result = await call("GET", "/join/abcd-efgh");
    expect(result.status).toBe(200);
    expect(result.response.headers.get("content-type")).toContain("text/html");
    const html = result.body as string;
    expect(html).toContain("Je bent uitgenodigd voor");
    expect(html).toContain("ABCD-EFGH");
    expect(html).toContain(`mydog://join?code=ABCDEFGH&amp;server=${encodeURIComponent(ORIGIN)}`);
    expect(html).not.toContain("<script");
  });

  it("never echoes unsafe input", async () => {
    const payload = encodeURIComponent(`"><script>alert(1)</script>`);
    const result = await call("GET", `/join/${payload}`);
    expect(result.status).toBe(404);
    expect(result.body).not.toContain("<script>");
    expect(result.body).not.toContain("alert(1)");
  });
});
