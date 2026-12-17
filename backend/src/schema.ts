import { z } from "zod";

/** Antwoord dat Claude teruggeeft over één voedingsmiddel. Wordt 1-op-1 doorgestuurd naar de apps. */
export const FoodAssessmentSchema = z.object({
  recognized: z
    .boolean()
    .describe("false als er geen voedsel op de foto staat of de vraag niet over voeding gaat"),
  foodName: z.string().describe("Korte Nederlandse naam van het voedingsmiddel"),
  verdict: z.enum(["safe", "caution", "dangerous", "unknown"]),
  safetyScore: z.number().int().min(0).max(100).describe("0 = levensgevaarlijk, 100 = volledig veilig"),
  qualityScore: z
    .number()
    .int()
    .min(0)
    .max(100)
    .describe("Voedingswaarde en geschiktheid als hondenvoeding, 0 = geen waarde, 100 = uitstekend"),
  summary: z.string().describe("Eén zin in het Nederlands"),
  reasons: z.array(z.string()).describe("Twee tot vier korte redenen in het Nederlands"),
  portionAdvice: z.string().describe("Concreet portie-advies in het Nederlands"),
  detectedIngredients: z.array(z.string()),
  seeVet: z.boolean().describe("true als de eigenaar meteen een dierenarts moet contacteren bij inname"),
});

export type FoodAssessment = z.infer<typeof FoodAssessmentSchema>;

const DogSchema = z
  .object({
    weightKg: z.number().positive().max(150).optional(),
    ageGroup: z.enum(["PUPPY", "ADULT", "SENIOR"]).optional(),
  })
  .optional();

/** Verzoek om een vraag of foto te beoordelen. */
export const CheckRequestSchema = z
  .object({
    question: z.string().trim().max(500).optional(),
    imageBase64: z.string().max(7_000_000).optional(),
    mediaType: z.enum(["image/jpeg", "image/png", "image/webp", "image/heic"]).optional(),
    dog: DogSchema,
  })
  .refine((body) => Boolean(body.question) || Boolean(body.imageBase64), {
    message: "Geef een vraag of een foto mee.",
  });

export type CheckRequest = z.infer<typeof CheckRequestSchema>;

/** Verzoek om een zelf toegevoegd voedingsmiddel (met ingrediënten) te scoren. */
export const ScoreRequestSchema = z.object({
  name: z.string().trim().min(1).max(120),
  ingredients: z.array(z.string().trim().min(1).max(120)).max(80),
  dog: DogSchema,
});

export type ScoreRequest = z.infer<typeof ScoreRequestSchema>;
