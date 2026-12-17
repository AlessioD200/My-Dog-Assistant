import type { z } from "zod";

export function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json; charset=utf-8" },
  });
}

export function error(message: string, status: number): Response {
  return json({ error: message }, status);
}

export function noContent(): Response {
  return new Response(null, { status: 204 });
}

/** Fout met een Nederlandse melding die direct als antwoord naar de app gaat. */
export class HttpError extends Error {
  constructor(
    readonly status: number,
    message: string,
  ) {
    super(message);
  }
}

/** Leest een JSON-body en weigert alles groter dan `maxBytes`, ook zonder Content-Length. */
export async function readJson(request: Request, maxBytes = 16 * 1024): Promise<unknown> {
  const tooLarge = new HttpError(413, "Het verzoek is te groot.");
  const declared = Number(request.headers.get("content-length"));
  if (Number.isFinite(declared) && declared > maxBytes) throw tooLarge;

  const reader = request.body?.getReader();
  if (!reader) throw new HttpError(400, "Ongeldige JSON.");
  const chunks: Uint8Array[] = [];
  let received = 0;
  for (;;) {
    const { done, value } = await reader.read();
    if (done) break;
    received += value.length;
    if (received > maxBytes) {
      await reader.cancel();
      throw tooLarge;
    }
    chunks.push(value);
  }

  const bytes = new Uint8Array(received);
  let offset = 0;
  for (const chunk of chunks) {
    bytes.set(chunk, offset);
    offset += chunk.length;
  }
  try {
    return JSON.parse(new TextDecoder().decode(bytes));
  } catch {
    throw new HttpError(400, "Ongeldige JSON.");
  }
}

/** Valideert met zod en geeft bij een fout een Nederlandse melding terug. */
export function parse<T extends z.ZodType>(schema: T, data: unknown): z.output<T> {
  const result = schema.safeParse(data, {
    error: (issue) => {
      const path = issue.path ?? [];
      return path.length > 0 ? `Ongeldige waarde voor "${path.join(".")}".` : "Ongeldig verzoek.";
    },
  });
  if (!result.success) throw new HttpError(400, result.error.issues[0]?.message ?? "Ongeldig verzoek.");
  return result.data;
}

/** Vergelijkt twee strings in constante tijd, zodat de app-sleutel niet te raden valt via timing. */
export function safeEqual(a: string, b: string): boolean {
  const encoder = new TextEncoder();
  const left = encoder.encode(a);
  const right = encoder.encode(b);
  let diff = left.length ^ right.length;
  for (let i = 0; i < Math.max(left.length, right.length); i++) {
    diff |= (left[i] ?? 0) ^ (right[i] ?? 0);
  }
  return diff === 0;
}
