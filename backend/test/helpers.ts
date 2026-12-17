import { createExecutionContext, waitOnExecutionContext } from "cloudflare:test";
import { env } from "cloudflare:workers";
import { expect } from "vitest";
import worker from "../src/index";
import type { Env } from "../src/env";

export const baseEnv = env as unknown as Env;
export const ORIGIN = "https://my-dog.example.workers.dev";

export interface Result<T = any> {
  status: number;
  body: T;
  response: Response;
}

export interface CallOptions {
  token?: string;
  body?: unknown;
  headers?: Record<string, string>;
  env?: Partial<Env>;
}

/** Roept de worker rechtstreeks aan en wacht op alle `waitUntil`-taken (bv. pushmeldingen). */
export async function call(method: string, path: string, options: CallOptions = {}): Promise<Result> {
  const headers = new Headers(options.headers);
  if (options.token) headers.set("authorization", `Bearer ${options.token}`);
  let body: string | undefined;
  if (options.body !== undefined && method !== "GET") {
    body = typeof options.body === "string" ? options.body : JSON.stringify(options.body);
    headers.set("content-type", "application/json");
  }
  const ctx = createExecutionContext();
  const response = await worker.fetch(
    new Request(`${ORIGIN}${path}`, { method, headers, body }),
    { ...baseEnv, ...options.env },
    ctx,
  );
  await waitOnExecutionContext(ctx);
  const text = await response.text();
  let parsed: unknown = text;
  if (response.headers.get("content-type")?.includes("json")) parsed = JSON.parse(text);
  return { status: response.status, body: parsed, response };
}

export async function createUser(name = "Anna"): Promise<{ userId: string; token: string }> {
  const result = await call("POST", "/v1/users", { body: { name } });
  expect(result.status).toBe(201);
  return result.body;
}

export async function createDog(token: string, name = "Rex"): Promise<string> {
  const id = crypto.randomUUID();
  const result = await call("POST", "/v1/dogs", { token, body: { id, profile: { dog: { name } } } });
  expect(result.status).toBe(201);
  return id;
}

export function mealEvent(overrides: Record<string, unknown> = {}) {
  return {
    id: crypto.randomUUID(),
    kind: "meal",
    at: Date.now(),
    payload: { mealType: "FOOD", itemLabel: "Brokjes", outcome: "EATEN" },
    ...overrides,
  };
}
