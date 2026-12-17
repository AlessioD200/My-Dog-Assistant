import { afterEach, describe, expect, it, vi } from "vitest";
import { escapeHtml, renderJoinPage } from "../src/joinPage";
import { baseEnv, call, createDog, createUser, mealEvent } from "./helpers";

async function apnsEnv() {
  const pair = (await crypto.subtle.generateKey({ name: "ECDSA", namedCurve: "P-256" }, true, [
    "sign",
    "verify",
  ])) as CryptoKeyPair;
  const pkcs8 = new Uint8Array((await crypto.subtle.exportKey("pkcs8", pair.privateKey)) as ArrayBuffer);
  const lines =
    btoa(String.fromCharCode(...pkcs8))
      .match(/.{1,64}/g)
      ?.join("\\n") ?? "";
  return {
    publicKey: pair.publicKey,
    env: {
      APNS_KEY_ID: "KEY123",
      APNS_TEAM_ID: "TEAM456",
      // Zoals in `wrangler secret put`: met letterlijke \n-tekens.
      APNS_PRIVATE_KEY: `-----BEGIN PRIVATE KEY-----\\n${lines}\\n-----END PRIVATE KEY-----`,
      APNS_TOPIC: "app.mydog.ios",
    },
  };
}

function base64urlToBytes(value: string): Uint8Array {
  const padded = value
    .replace(/-/g, "+")
    .replace(/_/g, "/")
    .padEnd(Math.ceil(value.length / 4) * 4, "=");
  return Uint8Array.from(atob(padded), (c) => c.charCodeAt(0));
}

async function register(token: string, pushToken: string, environment: "development" | "production") {
  const result = await call("POST", "/v1/devices", {
    token,
    body: { platform: "ios", pushToken, environment },
  });
  expect(result.status).toBe(204);
}

describe("APNs", () => {
  afterEach(() => vi.restoreAllMocks());

  it("notifies the other members once per new event, capped at 3", async () => {
    const { env, publicKey } = await apnsEnv();
    const author = await createUser("Anna");
    const friend = await createUser("Bram");
    const dogId = await createDog(author.token, "Rex");
    const { code } = (await call("POST", `/v1/dogs/${dogId}/invites`, { token: author.token })).body;
    await call("POST", "/v1/invites/join", { token: friend.token, body: { code } });

    const authorDevice = "a1".repeat(32);
    const sandbox = "b2".repeat(32);
    const production = "c3".repeat(32);
    await register(author.token, authorDevice, "development");
    await register(friend.token, sandbox, "development");
    await register(friend.token, production, "production");

    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockImplementation(async () => new Response(null, { status: 200 }));

    const events = [
      mealEvent({ payload: { mealType: "WATER", itemLabel: "Bak", outcome: "REFUSED" } }),
      { id: crypto.randomUUID(), kind: "outside", at: Date.now(), payload: { activity: "pee_poop" } },
      mealEvent(),
      mealEvent(),
      { id: crypto.randomUUID(), kind: "weight", at: Date.now(), payload: { kg: 1 } },
    ];
    const posted = await call("POST", `/v1/dogs/${dogId}/events`, {
      token: author.token,
      body: { events },
      env,
    });
    expect(posted.body.accepted).toBe(5);

    // 3 meldingen × 2 apparaten van de andere gebruiker, niets naar de auteur.
    expect(fetchSpy).toHaveBeenCalledTimes(6);
    const calls = fetchSpy.mock.calls.map(([url, init]) => ({ url: String(url), init: init as RequestInit }));
    expect(calls.some((c) => c.url.includes(authorDevice))).toBe(false);
    expect(
      calls.filter((c) => c.url.startsWith(`https://api.sandbox.push.apple.com/3/device/${sandbox}`)),
    ).toHaveLength(3);
    expect(
      calls.filter((c) => c.url.startsWith(`https://api.push.apple.com/3/device/${production}`)),
    ).toHaveLength(3);

    const first = calls.find((c) => c.url.includes(sandbox));
    const headers = first?.init.headers as Record<string, string>;
    expect(headers["apns-topic"]).toBe("app.mydog.ios");
    expect(headers["apns-push-type"]).toBe("alert");
    expect(headers["apns-priority"]).toBe("10");
    expect(JSON.parse(first?.init.body as string)).toEqual({
      aps: {
        alert: { title: "Rex", body: "Anna meldt: Rex wilde niet drinken (Bak)" },
        sound: "default",
        "content-available": 1,
        "thread-id": dogId,
      },
      dogId,
    });

    const jwt = headers.authorization?.replace("bearer ", "") ?? "";
    const [header, claims, signature] = jwt.split(".") as [string, string, string];
    expect(JSON.parse(new TextDecoder().decode(base64urlToBytes(header)))).toEqual({
      alg: "ES256",
      kid: "KEY123",
    });
    expect(JSON.parse(new TextDecoder().decode(base64urlToBytes(claims)))).toMatchObject({ iss: "TEAM456" });
    const valid = await crypto.subtle.verify(
      { name: "ECDSA", hash: "SHA-256" },
      publicKey,
      base64urlToBytes(signature),
      new TextEncoder().encode(`${header}.${claims}`),
    );
    expect(valid).toBe(true);

    // Opnieuw versturen mag geen nieuwe meldingen geven.
    fetchSpy.mockClear();
    const repost = await call("POST", `/v1/dogs/${dogId}/events`, {
      token: author.token,
      body: { events },
      env,
    });
    expect(repost.body.accepted).toBe(0);
    expect(fetchSpy).not.toHaveBeenCalled();
  });

  it("accepts dogId and weather, stores them and uses the right dog's name", async () => {
    const { env } = await apnsEnv();
    const author = await createUser("Anna");
    const friend = await createUser("Bram");
    const dogId = crypto.randomUUID();
    const profile = {
      dogs: [
        { id: "AAAA-1111", dog: { name: "Rex" }, schedule: [] },
        { id: "BBBB-2222", dog: { name: "Luna" }, schedule: [] },
      ],
      household: "Thuis",
    };
    const created = await call("POST", "/v1/dogs", { token: author.token, body: { id: dogId, profile } });
    expect(created.status).toBe(201);
    const { code } = (await call("POST", `/v1/dogs/${dogId}/invites`, { token: author.token })).body;
    await call("POST", "/v1/invites/join", { token: friend.token, body: { code } });
    await register(friend.token, "ab".repeat(32), "development");

    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockImplementation(async () => new Response(null, { status: 200 }));
    const weather = { tempC: 14.5, code: 61 };
    const outsideEvent = {
      id: crypto.randomUUID(),
      kind: "outside",
      at: Date.now(),
      payload: { activities: ["walk", "pee"], dogId: "bbbb-2222", weather },
    };
    const posted = await call("POST", `/v1/dogs/${dogId}/events`, {
      token: author.token,
      body: {
        events: [outsideEvent, mealEvent({ payload: { ...mealEvent().payload, dogId: "AAAA-1111" } })],
      },
      env,
    });
    expect(posted.status).toBe(200);
    expect(posted.body.accepted).toBe(2);

    const bodies = fetchSpy.mock.calls.map(
      ([, init]) => JSON.parse((init as RequestInit).body as string).aps.alert,
    );
    expect(bodies).toEqual([
      { title: "Luna", body: "Anna is buiten geweest met Luna (wandeling en klein toilet)" },
      { title: "Rex", body: "Anna meldt: Rex heeft gegeten (Brokjes)" },
    ]);

    const listed = await call("GET", `/v1/dogs/${dogId}/events`, { token: friend.token });
    expect(listed.body.events[0].payload).toEqual(outsideEvent.payload);
  });

  it("removes devices APNs no longer accepts and never fails the request", async () => {
    const { env } = await apnsEnv();
    const author = await createUser("Anna");
    const friend = await createUser("Bram");
    const dogId = await createDog(author.token);
    const { code } = (await call("POST", `/v1/dogs/${dogId}/invites`, { token: author.token })).body;
    await call("POST", "/v1/invites/join", { token: friend.token, body: { code } });
    const gone = "d4".repeat(32);
    const bad = "e5".repeat(32);
    const flaky = "f6".repeat(32);
    for (const token of [gone, bad, flaky]) await register(friend.token, token, "development");

    vi.spyOn(globalThis, "fetch").mockImplementation(async (input) => {
      const url = String(input);
      if (url.includes(gone)) return Response.json({ reason: "Unregistered" }, { status: 410 });
      if (url.includes(bad)) return Response.json({ reason: "BadDeviceToken" }, { status: 400 });
      throw new TypeError("netwerkfout");
    });
    const posted = await call("POST", `/v1/dogs/${dogId}/events`, {
      token: author.token,
      body: { events: [mealEvent()] },
      env,
    });
    expect(posted.status).toBe(200);

    const left = await baseEnv.DB.prepare("SELECT push_token FROM devices WHERE user_id = ?")
      .bind(friend.userId)
      .all<{ push_token: string }>();
    expect(left.results.map((r) => r.push_token)).toEqual([flaky]);
  });

  it("skips push silently without APNs secrets", async () => {
    const author = await createUser("Anna");
    const friend = await createUser("Bram");
    const dogId = await createDog(author.token);
    const { code } = (await call("POST", `/v1/dogs/${dogId}/invites`, { token: author.token })).body;
    await call("POST", "/v1/invites/join", { token: friend.token, body: { code } });
    await register(friend.token, "9a".repeat(32), "development");

    const fetchSpy = vi.spyOn(globalThis, "fetch");
    const posted = await call("POST", `/v1/dogs/${dogId}/events`, {
      token: author.token,
      body: { events: [mealEvent()] },
    });
    expect(posted.body.accepted).toBe(1);
    expect(fetchSpy).not.toHaveBeenCalled();
  });
});

describe("renderJoinPage", () => {
  it("escapes everything it echoes", async () => {
    const html = await renderJoinPage("ABCDEFGH", `https://x.example"><script>alert(1)</script>`).text();
    expect(html).not.toContain("<script>");
    expect(html).toContain("ABCD-EFGH");
    expect(html).not.toContain(`"><script`);
    expect(escapeHtml(`<a href="x" onclick='y'>&`)).toBe(
      "&lt;a href=&quot;x&quot; onclick=&#39;y&#39;&gt;&amp;",
    );
  });
});
