package app.mydog.domain

import app.mydog.model.AppState
import app.mydog.model.FeedingLog
import app.mydog.model.MealType
import app.mydog.model.Outcome
import app.mydog.model.Retry
import app.mydog.model.ScheduleItem
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Een moment waarop de eigenaar een melding moet krijgen. */
data class Occurrence(val item: ScheduleItem, val at: LocalDateTime, val retry: Retry? = null) {
  val attempt: Int
    get() = retry?.attempt ?: 1
}

enum class MealState {
  /** Nog niet aan de beurt. */
  UPCOMING,
  /** Tijd verstreken, nog niets ingevuld. */
  DUE,
  DONE,
  PARTIAL,
  REFUSED,
  /** Geweigerd, er staat een nieuwe poging gepland. */
  RETRY_PENDING,
}

data class MealStatus(
  val item: ScheduleItem,
  val scheduledAt: LocalDateTime,
  val state: MealState,
  val lastLog: FeedingLog?,
  val retry: Retry?,
  val shifted: Boolean,
) {
  /** Het volgende pogingnummer als de eigenaar nu iets invult. */
  val nextAttempt: Int
    get() = (lastLog?.attempt ?: 0) + 1
}

object SchedulePlanner {

  fun timeFor(state: AppState, item: ScheduleItem, date: LocalDate): LocalDateTime {
    val override =
      state.overrides.firstOrNull { it.scheduleItemId == item.id && it.date == date.iso() }
    return if (override != null) {
      date.atTime(override.hour, override.minute)
    } else {
      date.atTime(item.hour, item.minute)
    }
  }

  fun isShifted(state: AppState, item: ScheduleItem, date: LocalDate): Boolean =
    state.overrides.any { it.scheduleItemId == item.id && it.date == date.iso() }

  fun logsFor(
    state: AppState,
    item: ScheduleItem,
    date: LocalDate,
    zone: ZoneId,
  ): List<FeedingLog> =
    state.logs
      .filter {
        it.scheduleItemId == item.id && it.plannedAt.toLocalDateTime(zone).toLocalDate() == date
      }
      .sortedBy { it.attempt }

  /** Alle maaltijd- en watermomenten van één dag, met hun status. */
  fun dayPlan(
    state: AppState,
    date: LocalDate,
    now: LocalDateTime,
    zone: ZoneId,
  ): List<MealStatus> =
    state.schedule
      .filter { it.enabled }
      .map { item ->
        val at = timeFor(state, item, date)
        val last = logsFor(state, item, date, zone).lastOrNull()
        val retry =
          state.retries.firstOrNull {
            it.scheduleItemId == item.id &&
              it.originalPlannedAt.toLocalDateTime(zone).toLocalDate() == date
          }
        val mealState =
          when {
            last == null && now.isBefore(at) -> MealState.UPCOMING
            last == null -> MealState.DUE
            last.outcome == Outcome.EATEN -> MealState.DONE
            retry != null -> MealState.RETRY_PENDING
            last.outcome == Outcome.PARTIAL -> MealState.PARTIAL
            else -> MealState.REFUSED
          }
        MealStatus(item, at, mealState, last, retry, isShifted(state, item, date))
      }
      .sortedBy { it.scheduledAt }

  /**
   * Alle momenten vanaf [from] waarvoor een melding nodig is: geplande items die nog niet zijn
   * ingevuld en openstaande nieuwe pogingen.
   */
  fun upcoming(state: AppState, from: LocalDateTime, days: Int, zone: ZoneId): List<Occurrence> {
    val planned =
      (0 until days).flatMap { offset ->
        val date = from.toLocalDate().plusDays(offset.toLong())
        state.schedule
          .filter { it.enabled }
          .filter { logsFor(state, it, date, zone).isEmpty() }
          .map { Occurrence(it, timeFor(state, it, date)) }
      }
    val retries =
      state.retries.mapNotNull { retry ->
        val item =
          state.schedule.firstOrNull { it.id == retry.scheduleItemId } ?: return@mapNotNull null
        Occurrence(item, retry.retryAt.toLocalDateTime(zone), retry)
      }
    return (planned + retries).filter { it.at.isAfter(from) }.sortedBy { it.at }
  }

  /**
   * Het eerstvolgende geplande moment van hetzelfde type, behalve het item dat net geweigerd werd.
   */
  fun nextOfType(
    state: AppState,
    type: MealType,
    after: LocalDateTime,
    zone: ZoneId,
    excludeItemId: String,
    excludeDate: LocalDate,
  ): Occurrence? =
    upcoming(state, after, days = 2, zone = zone).firstOrNull {
      it.retry == null &&
        it.item.type == type &&
        !(it.item.id == excludeItemId && it.at.toLocalDate() == excludeDate)
    }
}
