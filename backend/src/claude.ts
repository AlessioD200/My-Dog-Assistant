import Anthropic from "@anthropic-ai/sdk";
import { zodOutputFormat } from "@anthropic-ai/sdk/helpers/zod";
import type { BetaContentBlockParam } from "@anthropic-ai/sdk/resources/beta/messages/messages";
import { SYSTEM_PROMPT } from "./prompts";
import { FoodAssessmentSchema, type FoodAssessment } from "./schema";

const MODEL = "claude-opus-5-5";

export class AssessmentError extends Error {}

export interface ImageInput {
  base64: string;
  mediaType: "image/jpeg" | "image/png" | "image/webp" | "image/heic";
}

/** Vraagt Claude om een gestructureerde beoordeling van een voedingsmiddel. */
export async function assessFood(
  apiKey: string,
  prompt: string,
  image?: ImageInput,
): Promise<FoodAssessment> {
  const client = new Anthropic({ apiKey });

  const content: BetaContentBlockParam[] = [];
  if (image) {
    // HEIC wordt niet ondersteund door de API; de apps sturen JPEG, dit is een vangnet.
    const mediaType = image.mediaType === "image/heic" ? "image/jpeg" : image.mediaType;
    content.push({ type: "image", source: { type: "base64", media_type: mediaType, data: image.base64 } });
  }
  content.push({ type: "text", text: prompt });

  const response = await client.beta.messages.parse({
    model: MODEL,
    max_tokens: 4000,
    betas: ["server-side-fallback-2026-07-01"],
    fallbacks: "default",
    system: SYSTEM_PROMPT,
    output_config: { effort: "low", format: zodOutputFormat(FoodAssessmentSchema) },
    messages: [{ role: "user", content }],
  });

  if (response.stop_reason === "refusal") {
    throw new AssessmentError("Deze vraag kon niet beoordeeld worden.");
  }
  if (!response.parsed_output) {
    throw new AssessmentError("Het antwoord van de AI was onvolledig. Probeer opnieuw.");
  }
  return response.parsed_output;
}
