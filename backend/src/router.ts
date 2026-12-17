import type { Env } from "./env";
import { error } from "./http";

export interface RouteContext {
  request: Request;
  env: Env;
  ctx: ExecutionContext;
  url: URL;
  params: Record<string, string>;
}

export type Handler = (context: RouteContext) => Promise<Response> | Response;

export interface Route {
  method: string;
  pattern: string;
  handler: Handler;
}

export function route(method: string, pattern: string, handler: Handler): Route {
  return { method, pattern, handler };
}

function segmentsOf(path: string): string[] {
  return path.split("/").filter(Boolean);
}

function match(pattern: string[], path: string[]): Record<string, string> | undefined {
  if (pattern.length !== path.length) return undefined;
  const params: Record<string, string> = {};
  for (const [i, part] of pattern.entries()) {
    const actual = path[i] ?? "";
    if (part.startsWith(":")) {
      try {
        params[part.slice(1)] = decodeURIComponent(actual);
      } catch {
        return undefined;
      }
    } else if (part !== actual) {
      return undefined;
    }
  }
  return params;
}

/** Zoekt de eerste route die op methode en pad past; de volgorde van `routes` bepaalt de voorrang. */
export function createRouter(routes: Route[]) {
  const compiled = routes.map((r) => ({ ...r, segments: segmentsOf(r.pattern) }));
  return async (request: Request, env: Env, ctx: ExecutionContext): Promise<Response> => {
    const url = new URL(request.url);
    const path = segmentsOf(url.pathname);
    for (const r of compiled) {
      if (r.method !== request.method) continue;
      const params = match(r.segments, path);
      if (params) return r.handler({ request, env, ctx, url, params });
    }
    return error("Niet gevonden.", 404);
  };
}
