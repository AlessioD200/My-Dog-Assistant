import { normalizeInviteCode } from "./dogs";
import type { RouteContext } from "./router";

export function escapeHtml(value: string): string {
  return value
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

const STYLE = `
  :root { color-scheme: light; }
  * { box-sizing: border-box; }
  body { margin: 0; min-height: 100vh; display: flex; align-items: center; justify-content: center;
    padding: 24px; background: #FBF5EE; color: #2b2b2b;
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Helvetica, Arial, sans-serif; }
  .card { width: 100%; max-width: 420px; background: #fff; border-radius: 24px; padding: 36px 28px;
    text-align: center; box-shadow: 0 8px 32px rgba(47, 93, 80, 0.14); }
  .paw { font-size: 48px; line-height: 1; margin-bottom: 12px; }
  h1 { margin: 0 0 8px; font-size: 22px; color: #2F5D50; }
  .code { display: inline-block; margin: 12px 0 24px; padding: 10px 18px; border-radius: 12px;
    background: #FBF5EE; color: #2F5D50; font: 700 28px ui-monospace, Menlo, Consolas, monospace;
    letter-spacing: 0.12em; }
  .button { display: block; padding: 16px 20px; border-radius: 14px; background: #2F5D50; color: #fff;
    font-size: 17px; font-weight: 600; text-decoration: none; }
  .hint { margin: 24px 0 0; font-size: 14px; line-height: 1.5; color: #5f6b66; }
`;

function page(title: string, body: string, status = 200): Response {
  const html = `<!doctype html>
<html lang="nl">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="robots" content="noindex">
<title>${escapeHtml(title)}</title>
<style>${STYLE}</style>
</head>
<body>
<main class="card">
<div class="paw" aria-hidden="true">🐾</div>
${body}
</main>
</body>
</html>
`;
  return new Response(html, {
    status,
    headers: {
      "content-type": "text/html; charset=utf-8",
      "cache-control": "no-store",
      "referrer-policy": "no-referrer",
      "content-security-policy":
        "default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'",
    },
  });
}

/** Toont een code als XXXX-XXXX. */
export function formatInviteCode(code: string): string {
  return `${code.slice(0, 4)}-${code.slice(4)}`;
}

/** Uitnodigingspagina: bevat alleen de code en de link naar de app, nooit gegevens van de hond. */
export function renderJoinPage(code: string, origin: string): Response {
  const shown = escapeHtml(formatInviteCode(code));
  const deepLink = `mydog://join?code=${encodeURIComponent(code)}&server=${encodeURIComponent(origin)}`;
  return page(
    "Uitnodiging voor My DOG",
    `<h1>Je bent uitgenodigd voor</h1>
<div class="code">${shown}</div>
<a class="button" href="${escapeHtml(deepLink)}">Open in My DOG</a>
<p class="hint">Werkt de knop niet? Open de app My DOG, kies <strong>Hond toevoegen</strong> en plak of typ deze code: <strong>${shown}</strong>.</p>`,
  );
}

export function joinPage({ params, url }: RouteContext): Response {
  const code = normalizeInviteCode(params.code ?? "");
  if (!code) {
    return page(
      "Ongeldige uitnodiging",
      `<h1>Deze uitnodiging klopt niet</h1>
<p class="hint">Controleer de link of vraag om een nieuwe uitnodiging.</p>`,
      404,
    );
  }
  return renderJoinPage(code, url.origin);
}
