# My DOG

Native app voor iOS (SwiftUI) en Android (Kotlin + Jetpack Compose) die je helpt je hond op tijd te laten eten en drinken, en die vertelt of een voedingsmiddel veilig is.

## Functies

- **Schema met meldingen**: vaste momenten voor eten en water. Elke melding heeft knoppen (_Gegeten_, _Een deel_, _Niet_), zodat je kunt antwoorden zonder de app te openen.
- **Niet gegeten? Automatisch een nieuwe poging**: de app rekent een nieuw tijdstip uit, plant er een melding voor en schuift de volgende maaltijd op als die te dichtbij zou komen (zie [Regels](#regels-voor-nieuwe-pogingen)).
- **Mag mijn hond dit?**: typ een vraag of neem een foto. Bekende voeding (270 items in [`shared/foods.json`](shared/foods.json)) wordt offline herkend; al het andere en elke foto gaan via de AI-server naar Claude.
- **Status van je hond**: _Gezond_, _Gematigd_, _Ongezond_ of _Slecht_, met een score en tips, op basis van de laatste 48 uur aan maaltijden, drinkbeurten en "mijn hond heeft dit gegeten"-meldingen.
- **Delen met familie en vrienden**: iedereen ziet live wie de hond eten of water gaf en wie met hem buiten is geweest, en krijgt een melding zoals _"Wendy is buiten geweest met Fluffie"_. Geen e-mail of wachtwoord: alleen een naam en een uitnodigingslink of -code (zie [Delen met familie](#delen-met-familie)).
- **Buiten geweest**: één knop op het Vandaag-scherm. Vink wandeling, plas en poep aan, ook samen, en geef eventueel een eerder tijdstip op. Je naam staat erbij (ook als je niets deelt: zet hem in Profiel).
- **Voeding op maat**: uit gewicht, leeftijd, sterilisatie en het voer (kcal per 100 g) rekent de app uit hoeveel gram je hond per dag nodig heeft en zegt of het schema _te weinig_, _goed_ of _te veel_ geeft. Ook de laatste dagen aan gegeten voer tellen mee. Eén tik verdeelt het advies over de maaltijden.
- **Alle rassen**: ruim 380 rassen en kruisingen om uit te kiezen en in te zoeken (zonder internet), met gewicht, levensduur, karakter, beweging en aandachtspunten. De app waarschuwt als het gewicht ruim afwijkt van wat voor het ras gebruikelijk is.
- **Weetje van de dag**: elke dag een ander weetje, af en toe over het ras van je hond.
- **Typfouten**: typ je "banaat", dan vraagt de app "Bedoelde je banaan?". De hele lijst (270 voedingsmiddelen) is ook te doorzoeken en te filteren.
- **Geanimeerde hond**: op het Vandaag-scherm kwispelt de hond als hij blij is, kijkt hij treurig als het etenstijd is, en slaapt hij 's nachts. Tik erop voor een "Woef!".
- **Eigen voeding**: voeg voer, snacks of recepten toe met ingrediënten en krijg een **veiligheidsscore** en een **kwaliteitsscore** (voedingswaarde), lokaal berekend en optioneel aangevuld door de AI.

## Mappen

| Map        | Inhoud                                                                             |
| ---------- | ---------------------------------------------------------------------------------- |
| `android/` | Android-app, Kotlin 2.5, Jetpack Compose (BOM 2026.12.00), AGP 9.5.3, Gradle 9.9.4 |
| `ios/`     | iOS-app, SwiftUI, iOS 18+, open `MyDog.xcodeproj` in Xcode                         |
| `backend/` | Cloudflare Worker: AI-beoordeling van vragen en foto's, plus de deel-functie (D1)   |
| `shared/`  | `foods.json` (voeding), `breeds.json` (rassen), `facts.json` (weetjes)             |
| `scripts/` | `sync-shared.sh` kopieert de bestanden uit `shared/` naar beide apps               |

## Aan de slag

### Android

1. Open de map `android/` in Android Studio (nieuwste versie), of bouw vanaf de terminal met een JDK 17 of nieuwer (`JAVA_HOME` en `ANDROID_HOME` zetten, daarna `./gradlew assembleDebug`).
2. Kies een toestel of emulator en druk op **Run**.
3. Unit tests van de kernlogica: `./gradlew test`.

### iOS (Mac nodig)

1. Open `ios/MyDog.xcodeproj` in Xcode (nieuwste versie). Alle bestanden in `ios/MyDog` worden automatisch meegenomen.
2. Kies je eigen team bij _Signing & Capabilities_ en druk op **Run**.

`ios/project.yml` is er nog voor wie liever met XcodeGen werkt, maar is niet nodig.

### Server (voor AI en delen met familie)

Zie [`backend/README.md`](backend/README.md). De server voor delen met familie draait al en het adres staat in de app. De AI-functies (foto's en voeding die niet in de lijst staat) zijn voorlopig verborgen: zet `AppConfig.aiEnabled` op `true` om het veld **Profiel > AI-server** (app-sleutel) en de fotoknoppen weer te tonen.

## Delen met familie

1. Zet de server op (inclusief de D1-database, zie `backend/README.md`).
2. Eigenaar: **Profiel > Delen met familie starten**, vul je naam in en deel de uitnodiging (link of code van 8 tekens). Het serveradres zit al in de app (`AppConfig.serverURL` in `ios/MyDog/App/AppConfig.swift`).
3. Familie of vrienden: kiezen bij het opstarten **Hond van iemand anders** (of in Profiel), de link openen of de code plakken, en een naam invullen.

Elk toestel bewaart alles ook lokaal en synchroniseert zodra het kan (elke 20 seconden terwijl de app open staat, bij elke wijziging en bij pull-to-refresh). Een nieuwe poging of verschoven maaltijd die iemand veroorzaakt, komt zo ook bij de anderen terecht. De app ondersteunt nu één hond per toestel.

**Pushmeldingen** ("Wendy is buiten geweest...") gaan via Apple Push (APNs) en hebben een betaald Apple Developer-account nodig. De push-rechten staan in `ios/MyDog.entitlements` (voor Debug en Release) en de APNs-sleutel staat als geheim op de server (zie `backend/README.md`). Een APNs-sleutel kan "Sandbox", "Production" of beide zijn: voor builds die je vanuit Xcode op je toestel zet heb je een sleutel met **Sandbox & Production** nodig, TestFlight en de App Store gebruiken Production. De app herkent zelf welke van de twee bij het toestel hoort. Het .p8-bestand staat niet in git (`*.p8` in `.gitignore`); bewaar het veilig buiten het project, Apple laat je het maar één keer downloaden.

De uitnodigingslink opent My DOG via het `mydog://`-adres (iOS: `ios/Info.plist`, Android: `AndroidManifest.xml`, dat ook de https-link naar de server opvangt). **Pushmeldingen komen alleen op iOS aan**; de Android-app synchroniseert elke 20 seconden zolang hij open staat en bij pull-to-refresh. Voor een server zonder https tijdens het testen staat lokaal netwerkverkeer toe (`NSAllowsLocalNetworking`).

## Wat je zelf moet regelen

- **Anthropic API-sleutel** voor de AI-server (via [console.anthropic.com](https://console.anthropic.com)). Elke foto of vraag kost een kleine hoeveelheid tegoed.
- **Cloudflare-account** (gratis) om de AI-server te hosten.
- **Apple Developer-account** om de iOS-app op je iPhone of in de App Store te zetten (gratis voor je eigen toestel, € 99 per jaar voor de App Store).
- **Google Play Console** (eenmalig $ 25) als je de Android-app wilt publiceren.

Voor het schema zijn **geen pushserver** en geen APNs-certificaat nodig: die meldingen zijn lokale meldingen die het toestel zelf plant. Alleen de meldingen van familieleden (delen) gebruiken APNs, en zijn optioneel.

## Regels voor nieuwe pogingen

Dezelfde regels zitten in `RetryPlanner.kt` en `RetryPlanner.swift`.

| Situatie                 | Wachttijd voor de nieuwe poging       |
| ------------------------ | ------------------------------------- |
| Eten, volwassen hond     | 30 min, daarna 60 min, daarna 120 min |
| Eten, pup                | 20 min, daarna 45 min, daarna 90 min  |
| Eten, senior             | 30 min, daarna 60 min, daarna 90 min  |
| Eten, maar maar een deel | dezelfde tijden + 15 min              |
| Water                    | 15 min, daarna 30 min, daarna 60 min  |

- Na drie mislukte nieuwe pogingen stopt de app en raadt aan de volgende maaltijd gewoon aan te bieden.
- Tussen een nieuwe poging en de volgende maaltijd zit minstens 2 uur. Komt de volgende maaltijd te vroeg, dan schuift die (alleen die dag) op, met maximaal 3 uur en nooit na 22:00.
- Kan de volgende maaltijd niet genoeg opschuiven, dan is er geen extra poging en bied je gewoon de volgende maaltijd aan.
- Een drinkpoging vlak (15 min) voor het volgende watermoment wordt overgeslagen.

## Gezondheidsstatus

Score van 100, waarvan afgetrokken wordt (laatste 48 uur, per maaltijd telt de laatste poging):

- geweigerde maaltijd −18, deels gegeten −8, pas bij een nieuwe poging gegeten −4
- geweigerd water −8, deels gedronken −3
- "heeft dit gegeten" (laatste 72 uur): gevaarlijk −35, met mate −10
- 16 uur of langer niet gegeten −15; 24 uur (pup: 12 uur) of langer: altijd _Slecht_

80+ is _Gezond_, 60–79 _Gematigd_, 40–59 _Ongezond_, onder 40 _Slecht_. Dit is een hulpmiddel en geen diagnose; bij twijfel altijd de dierenarts bellen.
