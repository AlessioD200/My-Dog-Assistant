import { describe, expect, it } from "vitest";
import { composeNotification, dogNameFromProfile } from "../src/apns";

const outside = (payload: Record<string, unknown>) => ({ kind: "outside", payload });
const meal = (mealType: string, outcome: string, itemLabel = "Brokjes") => ({
  kind: "meal",
  payload: { mealType, outcome, itemLabel, extra: 1 },
});

describe("composeNotification", () => {
  it.each([
    ["walk", "Anna is buiten geweest met Rex (wandeling)"],
    ["pee", "Anna is buiten geweest met Rex (klein toilet)"],
    ["poop", "Anna is buiten geweest met Rex (groot toilet)"],
    ["pee_poop", "Anna is buiten geweest met Rex (klein en groot toilet)"],
    ["other", "Anna is buiten geweest met Rex"],
  ])("outside legacy activity %s", (activity, body) => {
    expect(composeNotification(outside({ activity }), "Anna", "Rex")).toEqual({ title: "Rex", body });
  });

  it.each([
    [["walk"], "Anna is buiten geweest met Rex (wandeling)"],
    [["pee", "poop"], "Anna is buiten geweest met Rex (klein en groot toilet)"],
    [["poop", "walk", "pee"], "Anna is buiten geweest met Rex (wandeling, klein en groot toilet)"],
    [["pee", "walk"], "Anna is buiten geweest met Rex (wandeling en klein toilet)"],
    [["walk", "poop"], "Anna is buiten geweest met Rex (wandeling en groot toilet)"],
    [["pee"], "Anna is buiten geweest met Rex (klein toilet)"],
    [["poop"], "Anna is buiten geweest met Rex (groot toilet)"],
    [["other"], "Anna is buiten geweest met Rex"],
    [["other", "walk"], "Anna is buiten geweest met Rex (wandeling)"],
  ])("outside activities %j", (activities, body) => {
    const payload = { logId: "x", activities, activity: "other" };
    expect(composeNotification(outside(payload), "Anna", "Rex")).toEqual({ title: "Rex", body });
  });

  it("ignores weather and dogId in the text", () => {
    const payload = { activities: ["walk"], dogId: "x", weather: { tempC: 12.5, code: 3 } };
    expect(composeNotification(outside(payload), "Anna", "Rex")?.body).toBe(
      "Anna is buiten geweest met Rex (wandeling)",
    );
  });

  it("falls back to the legacy activity when activities is invalid", () => {
    const payload = { activities: ["walk", "walk"], activity: "poop" };
    expect(composeNotification(outside(payload), "Anna", "Rex")?.body).toBe(
      "Anna is buiten geweest met Rex (groot toilet)",
    );
  });

  it.each([
    ["FOOD", "EATEN", "Anna meldt: Rex heeft gegeten (Brokjes)"],
    ["FOOD", "PARTIAL", "Anna meldt: Rex at maar een deel (Brokjes)"],
    ["FOOD", "REFUSED", "Anna meldt: Rex wilde niet eten (Brokjes)"],
    ["WATER", "EATEN", "Anna meldt: Rex heeft gedronken (Brokjes)"],
    ["WATER", "PARTIAL", "Anna meldt: Rex dronk maar een beetje (Brokjes)"],
    ["WATER", "REFUSED", "Anna meldt: Rex wilde niet drinken (Brokjes)"],
  ])("meal %s %s", (mealType, outcome, body) => {
    expect(composeNotification(meal(mealType, outcome), "Anna", "Rex")).toEqual({ title: "Rex", body });
  });

  it("falls back to 'je hond' and skips empty labels", () => {
    expect(composeNotification(meal("FOOD", "EATEN", " "), "Anna")).toEqual({
      title: "je hond",
      body: "Anna meldt: je hond heeft gegeten",
    });
  });

  it("ignores unknown kinds and invalid payloads", () => {
    expect(composeNotification({ kind: "weight", payload: {} }, "Anna", "Rex")).toBeNull();
    expect(composeNotification(outside({ activity: "fly" }), "Anna", "Rex")).toBeNull();
    expect(composeNotification(outside({ activities: [] }), "Anna", "Rex")).toBeNull();
    expect(composeNotification(meal("SNACK", "EATEN"), "Anna", "Rex")).toBeNull();
  });
});

describe("dogNameFromProfile", () => {
  const household = {
    dogs: [
      { id: "AAAA-1", dog: { name: " Rex " }, schedule: [] },
      { id: "bbbb-2", dog: { name: "Luna" }, schedule: [] },
    ],
  };

  it("looks up the dog by id, case-insensitively", () => {
    expect(dogNameFromProfile(household, "aaaa-1")).toBe("Rex");
    expect(dogNameFromProfile(household, "BBBB-2")).toBe("Luna");
  });

  it("falls back to the first dog for a missing or unknown id", () => {
    expect(dogNameFromProfile(household)).toBe("Rex");
    expect(dogNameFromProfile(household, "zzz")).toBe("Rex");
    expect(dogNameFromProfile(household, 42)).toBe("Rex");
  });

  it("reads the legacy profile.dog.name", () => {
    expect(dogNameFromProfile({ dog: { name: " Rex " } })).toBe("Rex");
    expect(dogNameFromProfile({ dog: { name: "Rex" } }, "x")).toBe("Rex");
  });

  it("falls back to 'je hond'", () => {
    expect(dogNameFromProfile({ dog: {} })).toBe("je hond");
    expect(dogNameFromProfile({ dogs: [] })).toBe("je hond");
    expect(dogNameFromProfile(null)).toBe("je hond");
  });
});
