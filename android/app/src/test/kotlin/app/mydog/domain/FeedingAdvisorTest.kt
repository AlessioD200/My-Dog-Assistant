package app.mydog.domain

import app.mydog.model.AgeGroup
import app.mydog.model.AppState
import app.mydog.model.Dog
import app.mydog.model.MealType
import app.mydog.model.ScheduleItem
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FeedingAdvisorTest {
  private val zone = ZoneId.of("Europe/Brussels")
  private val day = LocalDate.of(2026, 12, 14)
  private val dog = Dog("Max", weightKg = 28.0, ageGroup = AgeGroup.ADULT, neutered = true, foodKcalPer100g = 350.0)

  private fun stateWith(vararg grams: Int?) =
    AppState(
      dog = dog,
      schedule =
        grams.mapIndexed { i, g -> ScheduleItem("meal$i", MealType.FOOD, 7 + i * 5, 0, "Maaltijd $i", grams = g) },
    )

  @Test
  fun dailyNeedForNeuteredAdult() {
    val need = FeedingAdvisor.dailyNeed(dog)
    assertEquals(1363, need.kcal)
    assertEquals(390, need.grams)
    assertEquals(331, need.gramsLow)
    assertEquals(448, need.gramsHigh)
  }

  @Test
  fun intactDogsAndPuppiesNeedMore() {
    assertEquals(1.6, FeedingAdvisor.energyFactor(dog), 0.0)
    assertEquals(1.8, FeedingAdvisor.energyFactor(dog.copy(neutered = false)), 0.0)
    assertEquals(2.0, FeedingAdvisor.energyFactor(dog.copy(ageGroup = AgeGroup.PUPPY)), 0.0)
    assertEquals(1.4, FeedingAdvisor.energyFactor(dog.copy(ageGroup = AgeGroup.SENIOR)), 0.0)
    // Onbekend = gesteriliseerd
    assertEquals(1.6, FeedingAdvisor.energyFactor(dog.copy(neutered = null)), 0.0)
  }

  @Test
  fun verdictFollowsTolerance() {
    assertEquals(FeedingVerdict.GOOD, FeedingAdvisor.assess(stateWith(195, 195), day, zone)?.verdict)
    assertEquals(FeedingVerdict.TOO_LITTLE, FeedingAdvisor.assess(stateWith(150, 150), day, zone)?.verdict)
    assertEquals(FeedingVerdict.TOO_MUCH, FeedingAdvisor.assess(stateWith(250, 250), day, zone)?.verdict)
    // Net binnen en net buiten 15%
    assertEquals(FeedingVerdict.GOOD, FeedingAdvisor.assess(stateWith(332), day, zone)?.verdict)
    assertEquals(FeedingVerdict.TOO_LITTLE, FeedingAdvisor.assess(stateWith(330), day, zone)?.verdict)
  }

  @Test
  fun noGramsMeansNoVerdict() {
    val assessment = FeedingAdvisor.assess(stateWith(null, null), day, zone)
    assertNull(assessment?.verdict)
    assertNull(assessment?.plannedGrams)
    assertNull(FeedingAdvisor.assess(AppState(), day, zone))
  }

  @Test
  fun distributeSplitsOverEnabledFoodItems() {
    val schedule =
      listOf(
        ScheduleItem("a", MealType.FOOD, 7, 0, "Ontbijt"),
        ScheduleItem("b", MealType.FOOD, 18, 0, "Avond"),
        ScheduleItem("c", MealType.FOOD, 12, 0, "Uit", enabled = false),
        ScheduleItem("w", MealType.WATER, 9, 0, "Water"),
      )
    val result = FeedingAdvisor.distribute(schedule, dog)
    assertEquals(195, result[0].grams)
    assertEquals("195 g", result[0].amount)
    assertEquals(195, result[1].grams)
    assertNull(result[2].grams)
    assertNull(result[3].grams)
  }
}
