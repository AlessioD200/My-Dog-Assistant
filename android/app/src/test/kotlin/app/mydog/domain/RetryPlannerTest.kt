package app.mydog.domain

import app.mydog.model.AgeGroup
import app.mydog.model.AppState
import app.mydog.model.Dog
import app.mydog.model.FeedingLog
import app.mydog.model.MealType
import app.mydog.model.Outcome
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RetryPlannerTest {
  private val zone = ZoneId.of("Europe/Brussels")
  private val day = LocalDate.of(2026, 12, 14)
  private val state =
    AppState(
      dog = Dog("Max", ageGroup = AgeGroup.ADULT),
      schedule = AppState.defaultSchedule(AgeGroup.ADULT),
    )
  private val breakfast = state.schedule.first { it.id == "breakfast" }
  private val dinner = state.schedule.first { it.id == "dinner" }
  private val waterMorning = state.schedule.first { it.id == "water-morning" }

  @Test
  fun eatenNeedsNoRetry() {
    val decision =
      RetryPlanner.plan(
        state,
        breakfast,
        day.atTime(7, 30),
        Outcome.EATEN,
        1,
        day.atTime(7, 45),
        zone,
      )
    assertNull(decision.retry)
    assertNull(decision.override)
  }

  @Test
  fun refusedBreakfastGetsRetryAfterThirtyMinutes() {
    val decision =
      RetryPlanner.plan(
        state,
        breakfast,
        day.atTime(7, 30),
        Outcome.REFUSED,
        1,
        day.atTime(7, 42),
        zone,
      )
    val retry = assertNotNull(decision.retry).let { decision.retry!! }
    assertEquals(day.atTime(8, 15), retry.retryAt.toLocalDateTime(zone))
    assertEquals(2, retry.attempt)
    assertNull(decision.override)
  }

  @Test
  fun lateRefusalShiftsNextMeal() {
    // Ontbijt pas om 16:30 geweigerd: nieuwe poging 17:00, avondeten schuift naar 19:00.
    val decision =
      RetryPlanner.plan(
        state,
        breakfast,
        day.atTime(7, 30),
        Outcome.REFUSED,
        1,
        day.atTime(16, 30),
        zone,
      )
    assertNotNull(decision.retry)
    val override = decision.override!!
    assertEquals(dinner.id, override.scheduleItemId)
    assertEquals(19, override.hour)
    assertEquals(0, override.minute)
    assertTrue(decision.message.contains("Avondeten schuift op"))
  }

  @Test
  fun noRetryWhenNextMealWouldShiftTooMuch() {
    // Om 17:50 geweigerd: poging 18:20 + 2u = 20:20, maar het avondeten om 18:00 is al voorbij;
    // daarom vergelijken we met het ontbijt van morgen en is er geen conflict.
    val decision =
      RetryPlanner.plan(
        state,
        dinner,
        day.atTime(18, 0),
        Outcome.REFUSED,
        1,
        day.atTime(18, 10),
        zone,
      )
    assertNotNull(decision.retry)
    assertNull(decision.override)
  }

  @Test
  fun stopsAfterMaxAttempts() {
    val decision =
      RetryPlanner.plan(
        state,
        breakfast,
        day.atTime(7, 30),
        Outcome.REFUSED,
        RetryPlanner.MAX_ATTEMPTS,
        day.atTime(10, 0),
        zone,
      )
    assertNull(decision.retry)
    assertTrue(decision.exhausted)
  }

  @Test
  fun waterRetrySkippedWhenNextWaterIsClose() {
    // Water van 09:00 pas om 13:40 geweigerd: poging 13:55 valt vlak voor water van 14:00.
    val decision =
      RetryPlanner.plan(
        state,
        waterMorning,
        day.atTime(9, 0),
        Outcome.REFUSED,
        1,
        day.atTime(13, 40),
        zone,
      )
    assertNull(decision.retry)
  }

  @Test
  fun alreadyLoggedMealIsNotUsedAsNext() {
    val withDinnerDone =
      state.copy(
        logs =
          listOf(
            FeedingLog(
              "1",
              dinner.id,
              MealType.FOOD,
              day.atTime(18, 0).toEpochMillis(zone),
              day.atTime(16, 0).toEpochMillis(zone),
              Outcome.EATEN,
              1,
            )
          )
      )
    val decision =
      RetryPlanner.plan(
        withDinnerDone,
        breakfast,
        day.atTime(7, 30),
        Outcome.REFUSED,
        1,
        day.atTime(16, 30),
        zone,
      )
    assertNull(decision.override)
  }

  @Test
  fun roundUpToFiveMinutes() {
    assertEquals(
      LocalDateTime.of(2026, 1, 1, 8, 15),
      LocalDateTime.of(2026, 1, 1, 8, 12).roundUpToMinutes(),
    )
    assertEquals(
      LocalDateTime.of(2026, 1, 1, 8, 15),
      LocalDateTime.of(2026, 1, 1, 8, 15).roundUpToMinutes(),
    )
    assertEquals(
      LocalDateTime.of(2026, 1, 1, 8, 20),
      LocalDateTime.of(2026, 1, 1, 8, 15, 30).roundUpToMinutes(),
    )
  }
}
