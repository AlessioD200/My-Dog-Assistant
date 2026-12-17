package app.mydog.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStore
import app.mydog.domain.RetryDecision
import app.mydog.domain.RetryPlanner
import app.mydog.domain.toEpochMillis
import app.mydog.domain.toLocalDateTime
import app.mydog.model.AppState
import app.mydog.model.CustomFood
import app.mydog.model.Dog
import app.mydog.model.FeedingLog
import app.mydog.model.FoodIncident
import app.mydog.model.FoodResult
import app.mydog.model.Outcome
import app.mydog.model.ScheduleItem
import app.mydog.model.MealEventPayload
import app.mydog.model.OutsideActivity
import app.mydog.model.OutsideEventPayload
import app.mydog.model.OutsideLog
import app.mydog.model.Settings
import app.mydog.model.WeatherPlace
import app.mydog.model.WeatherSnapshot
import app.mydog.model.SyncEvent
import app.mydog.domain.FeedingAdvisor
import app.mydog.notifications.ReminderScheduler
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

private val Context.appStore: DataStore<AppState> by
  dataStore(
    fileName = "my_dog_state.json",
    serializer = AppStateSerializer,
    corruptionHandler = ReplaceFileCorruptionHandler { AppState() },
  )

/**
 * Eén plek waar alle wijzigingen gebeuren; na elke wijziging worden de meldingen opnieuw gepland.
 */
class AppRepository(private val context: Context) {
  private val store = context.appStore

  val state: Flow<AppState> = store.data

  /** Delen met familie en vrienden. */
  val cloud: CloudSync by lazy { CloudSync(context, this) }

  suspend fun current(): AppState = store.data.first()

  internal suspend fun update(transform: (AppState) -> AppState): AppState {
    val updated = store.updateData { transform(it).pruned() }
    ReminderScheduler.reschedule(context, updated)
    return updated
  }

  /** Start een synchronisatie na een lokale wijziging; mislukt het, dan blijft het in de wachtrij. */
  private suspend fun syncSoon() {
    if (current().cloud != null) {
      try {
        cloud.sync()
      } catch (_: Exception) {}
    }
  }

  suspend fun saveDog(dog: Dog) {
    update { state ->
      val schedule = state.schedule.ifEmpty { AppState.defaultSchedule(dog) }
      state.copy(dog = dog, schedule = schedule, profileDirty = state.profileDirty || state.cloud != null)
    }
    syncSoon()
  }

  /** Zet het dagadvies voor voer als gram per maaltijd in het schema. */
  suspend fun distributePortions() {
    update { state ->
      val dog = state.dog ?: return@update state
      state.copy(
        schedule = FeedingAdvisor.distribute(state.schedule, dog),
        profileDirty = state.profileDirty || state.cloud != null,
      )
    }
    syncSoon()
  }

  suspend fun saveMyName(name: String) {
    val value = name.trim()
    update { it.copy(settings = it.settings.copy(userName = value.ifEmpty { null })) }
  }

  /** Noteert dat de hond buiten is geweest. */
  suspend fun recordOutside(
    activities: List<OutsideActivity>,
    atMillis: Long = System.currentTimeMillis(),
    weather: WeatherSnapshot? = null,
  ) {
    val id = UUID.randomUUID().toString().lowercase()
    val list = activities.distinct().ifEmpty { listOf(OutsideActivity.OTHER) }
    update { state ->
      var next =
        state.copy(
          outside =
            state.outside +
              OutsideLog(id, atMillis, list, state.displayName, state.cloud?.userId, weather)
        )
      if (state.cloud != null) {
        val payload =
          OutsideEventPayload(id, list.map { it.wire }, OutsideActivity.legacyValue(list), weather)
        next = next.copy(pendingEvents = next.pendingEvents + SyncEvent(id, "outside", atMillis, cloud.payloadOf(payload)))
      }
      next
    }
    syncSoon()
  }

  suspend fun saveScheduleItem(item: ScheduleItem) {
    update { state ->
      val exists = state.schedule.any { it.id == item.id }
      val schedule =
        if (exists) state.schedule.map { if (it.id == item.id) item else it }
        else state.schedule + item
      // Een aangepast tijdstip maakt eerdere verschuivingen voor dit item ongeldig.
      state.copy(
        schedule = schedule.sortedBy { it.hour * 60 + it.minute },
        overrides = state.overrides.filterNot { it.scheduleItemId == item.id },
        profileDirty = state.profileDirty || state.cloud != null,
      )
    }
    syncSoon()
  }

  suspend fun deleteScheduleItem(id: String) {
    update { state ->
      state.copy(
        schedule = state.schedule.filterNot { it.id == id },
        retries = state.retries.filterNot { it.scheduleItemId == id },
        overrides = state.overrides.filterNot { it.scheduleItemId == id },
        profileDirty = state.profileDirty || state.cloud != null,
      )
    }
    syncSoon()
  }

  /**
   * Registreert hoe een maaltijd of drinkbeurt verliep, plant zo nodig een nieuwe poging en past
   * het schema aan.
   */
  suspend fun recordOutcome(
    scheduleItemId: String,
    plannedAtMillis: Long,
    outcome: Outcome,
    attempt: Int,
  ): RetryDecision? {
    val zone = ZoneId.systemDefault()
    val now = LocalDateTime.now(zone)
    var decision: RetryDecision? = null
    update { state ->
      val item = state.schedule.firstOrNull { it.id == scheduleItemId } ?: return@update state
      val plannedAt = plannedAtMillis.toLocalDateTime(zone)
      val result = RetryPlanner.plan(state, item, plannedAt, outcome, attempt, now, zone)
      decision = result
      val log =
        FeedingLog(
          id = UUID.randomUUID().toString().lowercase(),
          scheduleItemId = item.id,
          type = item.type,
          plannedAt = plannedAtMillis,
          recordedAt = now.toEpochMillis(zone),
          outcome = outcome,
          attempt = attempt,
          byName = state.displayName,
          byUserId = state.cloud?.userId,
        )
      val otherRetries =
        state.retries.filterNot {
          it.scheduleItemId == item.id && it.originalPlannedAt == plannedAtMillis
        }
      val overrides =
        result.override?.let { new ->
          state.overrides.filterNot {
            it.scheduleItemId == new.scheduleItemId && it.date == new.date
          } + new
        } ?: state.overrides
      val pending =
        if (state.cloud != null) {
          val payload =
            MealEventPayload(
              logId = log.id,
              scheduleItemId = item.id,
              mealType = item.type,
              itemLabel = item.label,
              plannedAt = plannedAtMillis,
              attempt = attempt,
              outcome = outcome,
              retry = result.retry,
              override = result.override,
            )
          state.pendingEvents + SyncEvent(log.id, "meal", log.recordedAt, cloud.payloadOf(payload))
        } else {
          state.pendingEvents
        }
      state.copy(
        logs = state.logs + log,
        retries = otherRetries + listOfNotNull(result.retry),
        overrides = overrides,
        pendingEvents = pending,
      )
    }
    syncSoon()
    return decision
  }

  suspend fun addIncident(result: FoodResult) {
    update { state ->
      state.copy(
        incidents =
          state.incidents +
            FoodIncident(
              UUID.randomUUID().toString(),
              result.name,
              result.verdict,
              System.currentTimeMillis(),
            )
      )
    }
  }

  suspend fun saveCustomFood(
    name: String,
    ingredients: List<String>,
    result: FoodResult,
    id: String? = null,
  ) {
    update { state ->
      val food =
        CustomFood(
          id = id ?: UUID.randomUUID().toString(),
          name = name,
          ingredients = ingredients,
          result = result,
          createdAt = System.currentTimeMillis(),
        )
      state.copy(customFoods = state.customFoods.filterNot { it.id == food.id } + food)
    }
  }

  suspend fun deleteCustomFood(id: String) {
    update { state -> state.copy(customFoods = state.customFoods.filterNot { it.id == id }) }
  }

  suspend fun saveSettings(settings: Settings) {
    update { it.copy(settings = settings) }
  }

  suspend fun saveWeatherPlace(place: WeatherPlace?) {
    update { it.copy(settings = it.settings.copy(weatherPlace = place)) }
  }

  suspend fun rescheduleAll() {
    ReminderScheduler.reschedule(context, current())
  }
}

/** Houdt het bestand klein: oude logs, verlopen pogingen en verschuivingen vallen weg. */
private fun AppState.pruned(): AppState {
  val zone = ZoneId.systemDefault()
  val now = System.currentTimeMillis()
  val keepLogsFrom = now - Duration.ofDays(30).toMillis()
  val today = LocalDateTime.now(zone).toLocalDate()
  return copy(
    logs = logs.filter { it.recordedAt >= keepLogsFrom },
    incidents = incidents.filter { it.at >= keepLogsFrom },
    outside = outside.filter { it.at >= keepLogsFrom },
    retries = retries.filter { it.retryAt >= now - Duration.ofHours(6).toMillis() },
    overrides = overrides.filter { !java.time.LocalDate.parse(it.date).isBefore(today) },
  )
}
