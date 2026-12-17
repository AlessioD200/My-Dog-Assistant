# My DOG-server

Een kleine [Cloudflare Worker](https://developers.cloudflare.com/workers/) met twee taken:

1. **AI**: vragen en foto's van de apps doorgeven aan Claude (`claude-opus-5-5`) en een gestructureerd antwoord terugsturen. De Anthropic API-sleutel blijft op de server en zit dus nooit in de app.
2. **Delen met huisgenoten**: meerdere mensen (gezin, vrienden) delen één hond. Iedereen ziet wie de hond heeft gevoed, water gaf of mee naar buiten ging, en de anderen krijgen daar optioneel een pushmelding van.

## Eindpunten (AI)

Deze verzoeken hebben de header `X-App-Token` nodig.

| Methode | Pad              | Body                                            |
| ------- | ---------------- | ----------------------------------------------- |
| `GET`   | `/health`        | –                                               |
| `POST`  | `/v1/food-check` | `{ question?, imageBase64?, mediaType?, dog? }` |
| `POST`  | `/v1/food-score` | `{ name, ingredients: string[], dog? }`         |

Het antwoord bevat `recognized`, `foodName`, `verdict` (`safe`, `caution`, `dangerous`, `unknown`), `safetyScore`, `qualityScore`, `summary`, `reasons`, `portionAdvice`, `detectedIngredients` en `seeVet`.

## Installeren

Voer de commando's één voor één uit en plak geen opmerkingen (`# ...`) mee, want zsh geeft die door als argumenten.

```bash
cd backend
npm install
npx wrangler login
npx wrangler secret put ANTHROPIC_API_KEY
npx wrangler secret put APP_TOKEN
npx wrangler d1 create my-dog
npx wrangler d1 migrations apply my-dog --remote
npm run deploy
```

- `ANTHROPIC_API_KEY`: je sleutel van console.anthropic.com.
- `APP_TOKEN`: zelf gekozen lange willekeurige tekst.
- `d1 create`: zet het `database_id` uit de uitvoer in `wrangler.jsonc` (laat `"binding": "DB"` staan), vóór de migratie en de deploy.

Wrangler toont daarna de URL (bv. `https://my-dog-backend.<jouw-naam>.workers.dev`). Vul die URL en dezelfde `APP_TOKEN` in de app in bij **Profiel > AI-server**.

Lokaal testen: zet beide waarden in een bestand `.dev.vars` (staat in `.gitignore`) en start `npm run dev`.

## Delen met huisgenoten

De server onthoudt per hond het profiel, wie er lid van is en een logboek van gebeurtenissen (maaltijden, water, buiten geweest). Gebeurtenissen worden na 60 dagen opgeruimd. Als het laatste lid een hond verlaat, verdwijnt de hond met alles wat erbij hoort.

Er is geen inlog met e-mail of wachtwoord. De app maakt zelf een anoniem account (`POST /v1/users`) en krijgt een sleutel terug. Die sleutel gaat als `Authorization: Bearer <sleutel>` mee; de server bewaart alleen de SHA-256-hash. Een nieuwe huisgenoot krijgt een uitnodigingscode van 8 tekens (getoond als `XXXX-XXXX`, 7 dagen geldig, maximaal 20 keer te gebruiken) of een link `https://<jouw-server>/join/<code>` die de app opent.

### De database maken

De gegevens staan in [Cloudflare D1](https://developers.cloudflare.com/d1/):

```bash
npx wrangler d1 create my-dog
```

Zet het `database_id` uit de uitvoer in `wrangler.jsonc` (bij `d1_databases`, nu nog een placeholder) en maak de tabellen aan:

```bash
npx wrangler d1 migrations apply my-dog --remote
```

Voor lokaal testen met `npm run dev` gebruik je `npx wrangler d1 migrations apply my-dog --local`. Nieuwe wijzigingen aan de tabellen komen als nieuw bestand in `migrations/`.

### Pushmeldingen (optioneel)

Zonder pushmeldingen werkt delen gewoon: de app haalt de nieuwe gebeurtenissen op zodra je hem opent. Voor meldingen via Apple Push Notification service (APNs) heb je nodig:

- een betaald Apple Developer-account en de capability **Push Notifications** in het Xcode-project;
- een APNs-sleutel (`.p8`-bestand) uit het Apple Developer-portaal.

```bash
npx wrangler secret put APNS_KEY_ID        # key-id van de .p8-sleutel
npx wrangler secret put APNS_TEAM_ID       # je Team ID
npx wrangler secret put APNS_PRIVATE_KEY   # de volledige tekst van het .p8-bestand
npx wrangler secret put APNS_TOPIC         # bundle-id van de app: app.mydog.ios
```

Staan deze vier niet allemaal ingesteld, dan slaat de server meldingen stilzwijgend over. Een mislukte melding laat het opslaan van een gebeurtenis nooit mislukken; apparaten die Apple niet meer kent worden automatisch verwijderd.

### Eindpunten (delen)

Alles is JSON; fouten komen als `{ "error": "<Nederlandse melding>" }`. Alle `/v1`-eindpunten hieronder behalve `POST /v1/users` hebben `Authorization: Bearer <sleutel>` nodig. Wie geen lid van een hond is, krijgt overal `404`.

| Methode  | Pad                            | Body / query                                        | Antwoord                                                                          |
| -------- | ------------------------------ | --------------------------------------------------- | --------------------------------------------------------------------------------- |
| `POST`   | `/v1/users`                    | `{ name }` (zonder sleutel)                         | `201 { userId, token }`                                                           |
| `PATCH`  | `/v1/users/me`                 | `{ name }`                                          | `{ ok: true }`                                                                    |
| `POST`   | `/v1/devices`                  | `{ platform: "ios", pushToken, environment }`       | `204`                                                                             |
| `DELETE` | `/v1/devices`                  | `{ pushToken }`                                     | `204`                                                                             |
| `POST`   | `/v1/dogs`                     | `{ id, profile }`                                   | `201 { dogId, version }`                                                          |
| `PUT`    | `/v1/dogs/:id`                 | `{ profile }`                                       | `{ version }`                                                                     |
| `GET`    | `/v1/dogs/:id`                 | –                                                   | `{ id, profile, version, members }`                                               |
| `POST`   | `/v1/dogs/:id/invites`         | –                                                   | `{ code, expiresAt, link }`                                                       |
| `POST`   | `/v1/invites/join`             | `{ code }`                                          | `{ dogId, id, profile, version, members }`                                        |
| `DELETE` | `/v1/dogs/:id/members/me`      | –                                                   | `204`                                                                             |
| `DELETE` | `/v1/dogs/:id/members/:userId` | – (alleen eigenaar)                                 | `204`                                                                             |
| `POST`   | `/v1/dogs/:id/events`          | `{ events: [{ id, kind, at, payload }] }` (max. 50) | `{ accepted, cursor }`                                                            |
| `GET`    | `/v1/dogs/:id/events`          | `?after=<seq>&limit=<max 500>`                      | `{ events: [{ seq, id, kind, at, payload, userId, userName }], cursor, hasMore }` |
| `GET`    | `/join/:code`                  | – (geen sleutel nodig)                              | HTML-pagina met een knop die de app opent                                         |

Het profiel is voor de server ondoorzichtige JSON (maximaal 32 KB). De apps delen een huishouden met meerdere honden: `{ "dogs": [{ "id", "dog": { "name", … }, "schedule": [...] }], "household"?: "…" }`. Het oude formaat `{ "dog": { "name", … }, "schedule": [...] }` wordt nog steeds geaccepteerd.

Gebeurtenissen met `kind` `meal` (`mealType`, `itemLabel`, `outcome`) en `outside` (`activities`: 1–4 unieke waarden uit `walk`, `pee`, `poop`, `other`, plus optioneel `logId`; oudere apps sturen alleen `activity`) geven een pushmelding aan de andere leden; andere soorten worden alleen opgeslagen. Beide mogen een `dogId` bevatten (het `id` van één hond in `profile.dogs`) en `outside` mag een `weather`-object bevatten (`{ tempC: number, code: number }`). De payload wordt ongewijzigd opgeslagen; `weather` telt niet mee in de pushtekst.

De pushmelding gebruikt de naam van de hond met `payload.dogId` (hoofdletterongevoelig) in `profile.dogs[].id`; zonder (bekende) `dogId` is dat de eerste hond, daarna het oude `profile.dog.name` en anders "je hond". Bij `outside` staat er een suffix in vaste volgorde wandeling, dan toilet: plas heet "klein toilet", poep "groot toilet" en beide samen "klein en groot toilet", bv. ` (wandeling)`, ` (klein toilet)`, ` (wandeling en groot toilet)` of ` (wandeling, klein en groot toilet)`. `other` geeft geen suffix en het oude `activity: "pee_poop"` telt als plas + poep.

Aanmelden van nieuwe accounts is beperkt tot 20 per uur per IP-adres (alleen een hash van het adres wordt bewaard).

### Testen

```bash
npm test
```

De tests draaien in een lokale Workers-runtime (Miniflare) met een tijdelijke D1-database; de migraties uit `migrations/` worden daarbij automatisch toegepast.

## Goed om te weten

- De app-sleutel houdt toevallige bezoekers tegen, maar wie de app uit elkaar haalt kan hem vinden. Voor een publieke release is een echte login of App Attest / Play Integrity beter.
- De server zet `fallbacks: "default"`: als Claude Opus 5.5 een verzoek weigert, probeert de API het automatisch met een ander model.
- Kosten: één vraag of foto kost meestal minder dan een cent.
