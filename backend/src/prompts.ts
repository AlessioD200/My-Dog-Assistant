import type { CheckRequest, ScoreRequest } from "./schema";

export const SYSTEM_PROMPT = `Je bent een voorzichtige assistent voor hondenvoeding in de app My DOG.
Je beoordeelt of een hond een voedingsmiddel mag eten. Je antwoordt altijd in het Nederlands.

Richtlijnen:
- Baseer je op gangbare veterinaire bronnen (zoals de ASPCA-lijst van giftige stoffen).
- Bij twijfel kies je de veiligere beoordeling: liever "caution" dan "safe".
- "dangerous" is voor alles wat giftig is of letsel kan geven (chocolade, druiven, rozijnen, ui, knoflook, xylitol, macadamia, alcohol, cafeïne, gekookte botten, ...).
- Let bij bewerkte producten op verborgen ingrediënten zoals xylitol (E967), ui- en knoflookpoeder, chocolade en veel zout.
- safetyScore gaat over gevaar, qualityScore over voedingswaarde als hondenvoeding.
- Herken je geen voedsel, zet recognized op false, verdict op "unknown" en leg kort uit wat je ziet.
- Je vervangt geen dierenarts; zet seeVet op true wanneer inname een noodgeval kan zijn.`;

function describeDog(dog: CheckRequest["dog"]): string {
  if (!dog) return "Er is geen informatie over de hond.";
  const parts: string[] = [];
  if (dog.weightKg) parts.push(`gewicht ${dog.weightKg} kg`);
  if (dog.ageGroup === "PUPPY") parts.push("pup");
  if (dog.ageGroup === "SENIOR") parts.push("senior");
  if (dog.ageGroup === "ADULT") parts.push("volwassen");
  return parts.length > 0 ? `De hond: ${parts.join(", ")}.` : "Er is geen informatie over de hond.";
}

export function checkPrompt(request: CheckRequest): string {
  const lines = [describeDog(request.dog)];
  if (request.imageBase64) {
    lines.push("Bekijk de foto en bepaal welk voedsel erop staat en of de hond dit mag eten.");
  }
  if (request.question) {
    lines.push(`Vraag van de eigenaar: "${request.question}"`);
  }
  return lines.join("\n");
}

export function scorePrompt(request: ScoreRequest): string {
  return [
    describeDog(request.dog),
    `De eigenaar voegde zelf dit voedingsmiddel toe: "${request.name}".`,
    `Ingrediënten (in volgorde van het etiket): ${request.ingredients.join(", ") || "niet opgegeven"}.`,
    "Geef een veiligheidsscore en een kwaliteitsscore voor dit voedingsmiddel als hondenvoeding.",
  ].join("\n");
}
