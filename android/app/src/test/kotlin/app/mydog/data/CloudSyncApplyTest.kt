package app.mydog.data

import app.mydog.model.AppState
import app.mydog.model.MealEventPayload
import app.mydog.model.MealType
import app.mydog.model.Outcome
import app.mydog.model.OutsideEventPayload
import app.mydog.model.OutsideActivity
import app.mydog.model.RemoteEvent
import app.mydog.model.Retry
import app.mydog.model.TimeOverride
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToJsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudSyncApplyTest {
  private val json = Json { encodeDefaults = true }

  private fun mealEvent(payload: MealEventPayload, seq: Int = 1) =
    RemoteEvent(seq, "e$seq", "meal", 5_000L, json.encodeToJsonElement(payload) as JsonObject, "u2", "Sam")

  private val payload =
    MealEventPayload("log1", "breakfast", MealType.FOOD, "Ontbijt", 1_000L, 1, Outcome.REFUSED)

  @Test
  fun mealEventAddsLog() {
    val state = CloudSync.apply(mealEvent(payload), AppState())
    val log = state.logs.single()
    assertEquals("log1", log.id)
    assertEquals(Outcome.REFUSED, log.outcome)
    assertEquals(5_000L, log.recordedAt)
    assertEquals("Sam", log.byName)
    assertEquals("u2", log.byUserId)
  }

  @Test
  fun mealEventReplacesRetryAndOverride() {
    val old = Retry("r0", "breakfast", MealType.FOOD, 1_000L, 2_000L, 2)
    val oldOverride = TimeOverride("breakfast", "2026-12-14", 8, 0, "oud")
    val start = AppState(retries = listOf(old), overrides = listOf(oldOverride))
    val retry = Retry("r1", "breakfast", MealType.FOOD, 1_000L, 3_000L, 2)
    val override = TimeOverride("breakfast", "2026-12-14", 9, 30, "later")
    val state = CloudSync.apply(mealEvent(payload.copy(retry = retry, override = override)), start)
    assertEquals(listOf(retry), state.retries)
    assertEquals(listOf(override), state.overrides)
  }

  @Test
  fun mealEventWithoutRetryClearsOldRetry() {
    val old = Retry("r0", "breakfast", MealType.FOOD, 1_000L, 2_000L, 2)
    val state = CloudSync.apply(mealEvent(payload.copy(outcome = Outcome.EATEN)), AppState(retries = listOf(old)))
    assertTrue(state.retries.isEmpty())
  }

  @Test
  fun duplicateEventIsIgnored() {
    val once = CloudSync.apply(mealEvent(payload), AppState())
    val twice = CloudSync.apply(mealEvent(payload, seq = 2), once)
    assertEquals(once, twice)
  }

  @Test
  fun outsideEventAddsLogOnce() {
    val body = OutsideEventPayload("o1", listOf("walk", "pee"), "walk")
    val event = RemoteEvent(3, "e3", "outside", 7_000L, json.encodeToJsonElement(body) as JsonObject, "u2", "Sam")
    val state = CloudSync.apply(event, AppState())
    val log = state.outside.single()
    assertEquals(listOf(OutsideActivity.WALK, OutsideActivity.PEE), log.activities)
    assertEquals("Wandeling en plas", log.summary)
    assertEquals("Sam", log.byName)
    assertEquals(state, CloudSync.apply(event, state))
  }

  @Test
  fun unknownOrBrokenEventsAreIgnored() {
    val unknown = RemoteEvent(4, "e4", "iets", 1L, JsonObject(emptyMap()), "u", "n")
    val broken = RemoteEvent(5, "e5", "meal", 1L, JsonObject(emptyMap()), "u", "n")
    assertEquals(AppState(), CloudSync.apply(unknown, AppState()))
    assertEquals(AppState(), CloudSync.apply(broken, AppState()))
  }
}
