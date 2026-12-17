package app.mydog.domain

import app.mydog.model.AgeGroup
import app.mydog.model.AppState
import app.mydog.model.Dog
import app.mydog.model.FeedingLog
import app.mydog.model.FoodIncident
import app.mydog.model.MealType
import app.mydog.model.Outcome
import app.mydog.model.Verdict
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthAndScoreTest {
  private val zone = ZoneId.of("Europe/Brussels")
  private val day = LocalDate.of(2026, 12, 14)
  private val kb = FoodKnowledgeBase.fromJson(File("src/main/assets/foods.json").readText())
  private val base =
    AppState(dog = Dog("Max", weightKg = 20.0), schedule = AppState.defaultSchedule(AgeGroup.ADULT))

  private fun log(
    item: String,
    type: MealType,
    hour: Int,
    outcome: Outcome,
    attempt: Int = 1,
    date: LocalDate = day,
  ) =
    FeedingLog(
      id = "$item-$hour-$attempt",
      scheduleItemId = item,
      type = type,
      plannedAt = date.atTime(hour, 0).toEpochMillis(zone),
      recordedAt = date.atTime(hour, 0).plusMinutes(attempt * 10L).toEpochMillis(zone),
      outcome = outcome,
      attempt = attempt,
    )

  @Test
  fun noDataIsHealthyWithoutData() {
    val report = HealthEvaluator.evaluate(base, day.atTime(12, 0), zone)
    assertEquals(HealthLevel.HEALTHY, report.level)
    assertFalse(report.hasData)
  }

  @Test
  fun eatingWellIsHealthy() {
    val state =
      base.copy(
        logs =
          listOf(
            log("breakfast", MealType.FOOD, 7, Outcome.EATEN),
            log("water-morning", MealType.WATER, 9, Outcome.EATEN),
          )
      )
    assertEquals(
      HealthLevel.HEALTHY,
      HealthEvaluator.evaluate(state, day.atTime(12, 0), zone).level,
    )
  }

  @Test
  fun refusalsLowerTheStatus() {
    val state =
      base.copy(
        logs =
          listOf(
            log("breakfast", MealType.FOOD, 7, Outcome.REFUSED, date = day.minusDays(1)),
            log("dinner", MealType.FOOD, 18, Outcome.EATEN, date = day.minusDays(1)),
            log("breakfast", MealType.FOOD, 7, Outcome.REFUSED),
          )
      )
    val report = HealthEvaluator.evaluate(state, day.atTime(9, 0), zone)
    assertEquals(HealthLevel.MODERATE, report.level)
    assertTrue(report.tips.any { it.title == "Eetlust stimuleren" })
  }

  @Test
  fun aDayWithoutFoodIsBad() {
    val state =
      base.copy(
        logs =
          listOf(
            log("breakfast", MealType.FOOD, 7, Outcome.EATEN, date = day.minusDays(1)),
            log("dinner", MealType.FOOD, 18, Outcome.REFUSED, date = day.minusDays(1)),
            log("breakfast", MealType.FOOD, 7, Outcome.REFUSED),
          )
      )
    assertEquals(HealthLevel.BAD, HealthEvaluator.evaluate(state, day.atTime(9, 0), zone).level)
  }

  @Test
  fun dangerousIncidentLowersStatus() {
    val state =
      base.copy(
        logs = listOf(log("breakfast", MealType.FOOD, 7, Outcome.EATEN)),
        incidents =
          listOf(
            FoodIncident("i", "Chocolade", Verdict.DANGEROUS, day.atTime(8, 0).toEpochMillis(zone))
          ),
      )
    val report = HealthEvaluator.evaluate(state, day.atTime(9, 0), zone)
    assertEquals(HealthLevel.MODERATE, report.level)
    assertTrue(
      report.tips.first().title.startsWith("Mogelijk giftig") ||
        report.tips.any { it.kind == TipKind.WARNING }
    )
  }

  @Test
  fun ingredientScoreFlagsDangerousIngredient() {
    val result =
      IngredientScorer.score(
        "Zelfgemaakte koekjes",
        listOf("havermout", "pindakaas", "xylitol"),
        kb,
      )
    assertEquals(Verdict.DANGEROUS, result.verdict)
    assertTrue(result.safetyScore <= 10)
  }

  @Test
  fun ingredientScoreRewardsMeatFirst() {
    val result =
      IngredientScorer.score("Kipmaaltijd", listOf("kip", "rijst", "wortel", "erwten"), kb)
    assertEquals(Verdict.SAFE, result.verdict)
    assertTrue("kwaliteit ${result.qualityScore}", result.qualityScore >= 70)
  }

  @Test
  fun unsaltedIsNotSalt() {
    val result = IngredientScorer.score("Pindakaas", listOf("ongezouten pinda's"), kb)
    assertTrue(
      result.reasons.none { it.contains("zout", ignoreCase = true) && it.startsWith("Let op") }
    )
  }
}
