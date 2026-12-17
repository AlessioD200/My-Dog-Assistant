import { z } from "zod";
import { byteLength } from "./encoding";

const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/** Client-UUID's worden naar kleine letters omgezet, zodat hoofdletters van iOS geen verschil maken. */
export const IdSchema = z
  .string()
  .regex(UUID_PATTERN, "Ongeldige id.")
  .transform((value) => value.toLowerCase());

/** Geeft de genormaliseerde id terug, of `undefined` als het pad geen UUID is. */
export function normalizeId(value: string): string | undefined {
  return UUID_PATTERN.test(value) ? value.toLowerCase() : undefined;
}

const NameSchema = z
  .string()
  .trim()
  .min(1, "Geef een naam van 1 tot 40 tekens.")
  .max(40, "Geef een naam van 1 tot 40 tekens.");

function jsonObject(maxBytes: number, message: string) {
  return z
    .record(z.string(), z.unknown())
    .refine((value) => byteLength(JSON.stringify(value)) <= maxBytes, message);
}

export const CreateUserSchema = z.object({ name: NameSchema });
export const UpdateUserSchema = z.object({ name: NameSchema });

const PushTokenSchema = z
  .string()
  .regex(/^[0-9a-fA-F]{32,200}$/, "Ongeldig pushtoken.")
  .transform((value) => value.toLowerCase());

export const RegisterDeviceSchema = z.object({
  platform: z.literal("ios"),
  pushToken: PushTokenSchema,
  environment: z.enum(["development", "production"]),
});
export const UnregisterDeviceSchema = z.object({ pushToken: PushTokenSchema });

const ProfileSchema = jsonObject(32 * 1024, "Het profiel is te groot (maximaal 32 KB).");

export const CreateDogSchema = z.object({ id: IdSchema, profile: ProfileSchema });
export const UpdateDogSchema = z.object({ profile: ProfileSchema });

export const JoinSchema = z.object({ code: z.string().min(1).max(32) });

export const MAX_EVENTS_PER_REQUEST = 50;

const EventSchema = z.object({
  id: IdSchema,
  kind: z.string().trim().min(1).max(40),
  at: z.number().int().min(0).max(1e14),
  payload: jsonObject(4 * 1024, "De gegevens van een gebeurtenis zijn te groot (maximaal 4 KB)."),
});

export const PostEventsSchema = z.object({
  events: z
    .array(EventSchema)
    .min(1, "Geef minstens één gebeurtenis mee.")
    .max(MAX_EVENTS_PER_REQUEST, `Maximaal ${MAX_EVENTS_PER_REQUEST} gebeurtenissen per verzoek.`),
});

export const ListEventsSchema = z.object({
  after: z.coerce.number().int().min(0).default(0),
  limit: z.coerce.number().int().min(1).default(200),
});

export const MealPayloadSchema = z.object({
  mealType: z.enum(["FOOD", "WATER"]),
  itemLabel: z.string().optional(),
  outcome: z.enum(["EATEN", "PARTIAL", "REFUSED"]),
});

/** Nieuwe clients sturen `activities`; oudere sturen alleen het losse `activity` (met `pee_poop`). */
export const OutsideActivitiesSchema = z
  .array(z.enum(["walk", "pee", "poop", "other"]))
  .min(1)
  .max(4)
  .refine((items) => new Set(items).size === items.length);
export const LegacyOutsideActivitySchema = z.enum(["walk", "pee", "poop", "pee_poop", "other"]);
