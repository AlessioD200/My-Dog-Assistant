package app.mydog.domain

import app.mydog.model.AgeGroup
import app.mydog.model.AppState
import app.mydog.model.MealType
import app.mydog.model.Outcome
import app.mydog.model.Retry
import app.mydog.model.ScheduleItem
import app.mydog.model.TimeOverride
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID

/** Wat de app doet nadat de eigenaar een uitkomst invulde. */
data class RetryDecision(
  val retry: Retry?,
  val override: TimeOverride?,
  val message: String,
  val exhausted: Boolean,
)

/**
 * Rekent uit wanneer een geweigerde maaltijd of drinkbeurt opnieuw aangeboden wordt, en schuift de
 * volgende maaltijd op als die anders te dicht op de nieuwe poging zou vallen.
 */
object RetryPlanner {
  /** De geplande maaltijd plus maximaal drie nieuwe pogingen. */
  const val MAX_ATTEMPTS = 4

  /** Minimale tijd tussen een nieuwe poging en de volgende maaltijd. */
  private const val FOOD_MIN_GAP_MINUTES = 120L

  /** Hoeveel de volgende maaltijd maximaal mag opschuiven. */
  private const val FOOD_MAX_SHIFT_MINUTES = 180L

  /** Een drinkpoging vlak voor het volgende watermoment heeft geen zin. */
  private const val WATER_MIN_GAP_MINUTES = 15L

  /** Vroegste en laatste uur waarop we een maaltijd willen plannen. */
  private const val LATEST_HOUR = 22

  fun delaysMinutes(type: MealType, ageGroup: AgeGroup): List<Long> =
    when (type) {
      MealType.WATER -> listOf(15, 30, 60)
      MealType.FOOD ->
        when (ageGroup) {
          AgeGroup.PUPPY -> listOf(20, 45, 90)
          AgeGroup.ADULT -> listOf(30, 60, 120)
          AgeGroup.SENIOR -> listOf(30, 60, 90)
        }
    }

  fun plan(
    state: AppState,
    item: ScheduleItem,
    plannedAt: LocalDateTime,
    outcome: Outcome,
    attempt: Int,
    now: LocalDateTime,
    zone: ZoneId,
  ): RetryDecision {
    if (outcome == Outcome.EATEN) {
      val text = if (item.type == MealType.FOOD) "Top, smakelijk!" else "Top, goed gedronken!"
      return RetryDecision(null, null, text, exhausted = false)
    }

    if (attempt >= MAX_ATTEMPTS) {
      val text =
        if (item.type == MealType.FOOD) {
          "Geen nieuwe poging meer voor deze maaltijd. Bied de volgende maaltijd gewoon aan. " +
            "Eet je hond langer dan een dag niets, bel dan je dierenarts."
        } else {
          "Geen nieuwe poging meer. Zorg dat er altijd vers water klaarstaat en houd je hond in de gaten."
        }
      return RetryDecision(null, null, text, exhausted = true)
    }

    val ageGroup = state.dog?.ageGroup ?: AgeGroup.ADULT
    val delays = delaysMinutes(item.type, ageGroup)
    val baseDelay = delays[(attempt - 1).coerceIn(0, delays.lastIndex)]
    val delay =
      if (outcome == Outcome.PARTIAL && item.type == MealType.FOOD) baseDelay + 15 else baseDelay
    val retryAt = now.plusMinutes(delay).roundUpToMinutes()

    val next =
      SchedulePlanner.nextOfType(
        state,
        item.type,
        after = now,
        zone = zone,
        excludeItemId = item.id,
        excludeDate = plannedAt.toLocalDate(),
      )

    var override: TimeOverride? = null
    var extra = ""

    if (next != null && item.type == MealType.FOOD) {
      val earliestNext = retryAt.plusMinutes(FOOD_MIN_GAP_MINUTES)
      if (earliestNext.isAfter(next.at)) {
        val shifted = earliestNext.roundUpToMinutes()
        val shift = Duration.between(next.at, shifted).toMinutes()
        val sameDay = shifted.toLocalDate() == next.at.toLocalDate()
        if (shift <= FOOD_MAX_SHIFT_MINUTES && sameDay && shifted.hour <= LATEST_HOUR) {
          override =
            TimeOverride(
              scheduleItemId = next.item.id,
              date = next.at.toLocalDate().iso(),
              hour = shifted.hour,
              minute = shifted.minute,
              reason = "Opgeschoven na een geweigerde maaltijd",
            )
          extra = " ${next.item.label} schuift op van ${next.at.clock()} naar ${shifted.clock()}."
        } else {
          val text =
            "Geen extra poging: ${next.item.label} om ${next.at.clock()} komt snel genoeg. " +
              "Bied dan gewoon de volgende maaltijd aan."
          return RetryDecision(null, null, text, exhausted = false)
        }
      }
    }

    if (next != null && item.type == MealType.WATER) {
      if (!retryAt.isBefore(next.at.minusMinutes(WATER_MIN_GAP_MINUTES))) {
        val text =
          "Het volgende watermoment om ${next.at.clock()} komt snel. Zorg tot dan voor vers water."
        return RetryDecision(null, null, text, exhausted = false)
      }
    }

    val retry =
      Retry(
        id = UUID.randomUUID().toString(),
        scheduleItemId = item.id,
        type = item.type,
        originalPlannedAt = plannedAt.toEpochMillis(zone),
        retryAt = retryAt.toEpochMillis(zone),
        attempt = attempt + 1,
      )
    val minutes = Duration.between(now, retryAt).toMinutes()
    val text = "Nieuwe poging om ${retryAt.clock()} (over $minutes min).$extra"
    return RetryDecision(retry, override, text, exhausted = false)
  }
}
