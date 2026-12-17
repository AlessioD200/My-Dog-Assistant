import Anthropic from "@anthropic-ai/sdk";
import { AssessmentError, assessFood } from "./claude";
import { createDog, createInvite, getDog, joinWithInvite, leaveDog, removeMember, updateDog } from "./dogs";
import type { Env } from "./env";
import { listEvents, postEvents } from "./events";
import { HttpError, error, json, safeEqual } from "./http";
import { joinPage } from "./joinPage";
import { checkPrompt, scorePrompt } from "./prompts";
import { createRouter, route, type RouteContext } from "./router";
import { CheckRequestSchema, ScoreRequestSchema } from "./schema";
import { createUser, registerDevice, unregisterDevice, updateMe } from "./users";

export type { Env } from "./env";

/** De AI-eindpunten blijven beveiligd met de gedeelde app-sleutel. */
async function readAiBody({ request, env }: RouteContext): Promise<unknown> {
  const token = request.headers.get("x-app-token") ?? "";
  if (!env.APP_TOKEN || !safeEqual(token, env.APP_TOKEN)) {
    throw new HttpError(401, "Ongeldige app-sleutel.");
  }
  try {
    return await request.json();
  } catch {
    throw new HttpError(400, "Ongeldige JSON.");
  }
}

async function foodCheck(context: RouteContext): Promise<Response> {
  const body = await readAiBody(context);
  const parsed = CheckRequestSchema.safeParse(body);
  if (!parsed.success) return error(parsed.error.issues[0]?.message ?? "Ongeldig verzoek.", 400);
  const { imageBase64, mediaType } = parsed.data;
  const image = imageBase64 ? { base64: imageBase64, mediaType: mediaType ?? "image/jpeg" } : undefined;
  return json(await assessFood(context.env.ANTHROPIC_API_KEY, checkPrompt(parsed.data), image));
}

async function foodScore(context: RouteContext): Promise<Response> {
  const body = await readAiBody(context);
  const parsed = ScoreRequestSchema.safeParse(body);
  if (!parsed.success) return error(parsed.error.issues[0]?.message ?? "Ongeldig verzoek.", 400);
  return json(await assessFood(context.env.ANTHROPIC_API_KEY, scorePrompt(parsed.data)));
}

const router = createRouter([
  route("GET", "/health", () => json({ ok: true })),
  route("GET", "/join/:code", joinPage),

  route("POST", "/v1/food-check", foodCheck),
  route("POST", "/v1/food-score", foodScore),

  route("POST", "/v1/users", createUser),
  route("PATCH", "/v1/users/me", updateMe),
  route("POST", "/v1/devices", registerDevice),
  route("DELETE", "/v1/devices", unregisterDevice),

  route("POST", "/v1/dogs", createDog),
  route("PUT", "/v1/dogs/:id", updateDog),
  route("GET", "/v1/dogs/:id", getDog),
  route("POST", "/v1/dogs/:id/invites", createInvite),
  route("POST", "/v1/invites/join", joinWithInvite),
  route("DELETE", "/v1/dogs/:id/members/me", leaveDog),
  route("DELETE", "/v1/dogs/:id/members/:userId", removeMember),
  route("POST", "/v1/dogs/:id/events", postEvents),
  route("GET", "/v1/dogs/:id/events", listEvents),
]);

export default {
  async fetch(request: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
    try {
      return await router(request, env, ctx);
    } catch (err) {
      if (err instanceof HttpError) return error(err.message, err.status);
      if (err instanceof AssessmentError) return error(err.message, 422);
      if (err instanceof Anthropic.RateLimitError)
        return error("Even te veel vragen. Probeer zo opnieuw.", 429);
      if (err instanceof Anthropic.AuthenticationError)
        return error("De server is niet goed ingesteld.", 500);
      if (err instanceof Anthropic.APIConnectionError) return error("AI-dienst niet bereikbaar.", 503);
      if (err instanceof Anthropic.APIError) return error("De AI-dienst gaf een fout.", 502);
      console.error(err);
      return error("Er ging iets mis.", 500);
    }
  },
} satisfies ExportedHandler<Env>;
