package app.mydog.data

import android.content.Context
import app.mydog.AppConfig
import app.mydog.model.AppState
import app.mydog.model.CloudLink
import app.mydog.model.FeedingLog
import app.mydog.model.HouseholdMember
import app.mydog.model.MealEventPayload
import app.mydog.model.OutsideLog
import app.mydog.model.OutsideEventPayload
import app.mydog.model.RemoteEvent
import app.mydog.model.SharedProfile
import java.util.UUID
import app.mydog.model.LiveBanner
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement

/**
 * Delen met familie en vrienden: een eigen account zonder e-mail, een gedeelde hond op de server en
 * een lijst gebeurtenissen die elk toestel ophaalt en toepast. Dezelfde werking als AppStore+Cloud.swift.
 */
class CloudSync(context: Context, private val repository: AppRepository) {
  private val prefs = context.getSharedPreferences("my_dog_sync", Context.MODE_PRIVATE)

  private val _syncing = MutableStateFlow(false)
  val syncing: StateFlow<Boolean> = _syncing.asStateFlow()

  private val _error = MutableStateFlow<String?>(null)
  val error: StateFlow<String?> = _error.asStateFlow()

  private var syncPending = false

  private val _banners = MutableSharedFlow<LiveBanner>(extraBufferCapacity = 4)
  /** Meldingen voor gebeurtenissen van anderen, om in de app te tonen. */
  val banners: SharedFlow<LiveBanner> = _banners.asSharedFlow()

  private fun token(): String? = prefs.getString("token", null)

  private fun saveToken(token: String) = prefs.edit().putString("token", token).apply()

  private fun deleteToken() = prefs.edit().remove("token").apply()

  private suspend fun api(): Pair<SyncApi, CloudLink>? {
    val link = repository.current().cloud ?: return null
    val token = token() ?: return null
    return SyncApi(link.serverUrl, token) to link
  }

  // Starten, uitnodigen en stoppen

  /** Zet de eigen hond online en maakt een account met alleen een naam. */
  suspend fun startSharing(name: String, serverUrl: String = AppConfig.SERVER_URL) {
    val state = repository.current()
    val dog = state.dog ?: throw SyncException("Voeg eerst je hond toe.")
    val base = SyncApi.normalized(serverUrl)
    val (userId, token) = SyncApi(base).createUser(name)
    val api = SyncApi(base, token)
    val dogId = UUID.randomUUID().toString().lowercase()
    val profile = json.encodeToJsonElement(SharedProfile(dog, state.schedule))
    val version = api.createDog(dogId, profile)
    saveToken(token)
    repository.update { s ->
      s.copy(
        cloud = CloudLink(base, userId, name, dogId, "owner"),
        members = listOf(HouseholdMember(userId, name, "owner")),
        profileVersion = version,
        profileDirty = false,
        pendingEvents = emptyList(),
        eventCursor = 0,
        settings = s.settings.copy(userName = name),
      )
    }
  }

  /** Voegt je toe aan de hond van iemand anders. Je eigen gegevens op dit toestel worden vervangen. */
  suspend fun joinHousehold(code: String, name: String, serverUrl: String = AppConfig.SERVER_URL) {
    if (repository.current().cloud != null) {
      throw SyncException("Stop eerst met delen voordat je een andere hond volgt.")
    }
    val base = SyncApi.normalized(serverUrl)
    val (userId, token) = SyncApi(base).createUser(name)
    val dto = SyncApi(base, token).join(code)
    val profile = json.decodeFromJsonElement<SharedProfile>(dto.profile)
    saveToken(token)
    repository.update { s ->
      s.copy(
        dog = profile.dog,
        schedule = profile.schedule,
        logs = emptyList(),
        retries = emptyList(),
        overrides = emptyList(),
        outside = emptyList(),
        pendingEvents = emptyList(),
        eventCursor = 0,
        cloud = CloudLink(base, userId, name, dto.id, "member"),
        members = dto.members,
        profileVersion = dto.version,
        profileDirty = false,
        settings = s.settings.copy(userName = name),
      )
    }
    sync()
  }

  suspend fun createInvite(): InviteDto {
    val (api, link) = api() ?: throw SyncException("Je deelt deze hond nog niet.")
    return api.createInvite(link.dogId)
  }

  suspend fun renameMe(name: String) {
    val (api, _) = api() ?: return
    api.rename(name)
    repository.update { s ->
      s.copy(
        cloud = s.cloud?.copy(userName = name),
        members = s.members.map { if (it.userId == s.cloud?.userId) it.copy(name = name) else it },
        settings = s.settings.copy(userName = name),
      )
    }
  }

  suspend fun removeMember(member: HouseholdMember) {
    val (api, link) = api() ?: return
    api.removeMember(link.dogId, member.userId)
    repository.update { s -> s.copy(members = s.members.filterNot { it.userId == member.userId }) }
  }

  /** Stopt met delen. De hond en alle gegevens blijven op dit toestel staan. */
  suspend fun stopSharing() {
    api()?.let { (api, link) ->
      try {
        api.leave(link.dogId)
      } catch (e: SyncException) {
        if (!e.isUnauthorized) throw e
      }
    }
    deleteToken()
    repository.update { s ->
      s.copy(
        cloud = null,
        members = emptyList(),
        pendingEvents = emptyList(),
        eventCursor = 0,
        profileVersion = 0,
        profileDirty = false,
        lastSyncAt = null,
      )
    }
    _error.value = null
  }

  // Synchroniseren

  suspend fun sync() {
    if (repository.current().cloud == null) return
    if (_syncing.value) {
      syncPending = true
      return
    }
    _syncing.value = true
    try {
      do {
        syncPending = false
        val pair = api()
        if (pair == null) {
          _error.value = "Je account ontbreekt. Stop met delen en begin opnieuw."
          return
        }
        val (api, link) = pair
        try {
          flushEvents(api, link)
          pushProfile(api, link)
          pullProfile(api, link)
          pullEvents(api, link)
          _error.value = null
          repository.update { it.copy(lastSyncAt = System.currentTimeMillis()) }
        } catch (e: SyncException) {
          _error.value = if (e.isUnauthorized) "Je hebt geen toegang meer tot deze hond." else e.message
        } catch (e: Exception) {
          _error.value = e.message ?: "Synchroniseren mislukt."
        }
      } while (syncPending)
    } finally {
      _syncing.value = false
    }
  }

  private suspend fun flushEvents(api: SyncApi, link: CloudLink) {
    while (true) {
      val pending = repository.current().pendingEvents
      if (pending.isEmpty()) return
      val batch = pending.take(50)
      api.postEvents(link.dogId, batch)
      val sent = batch.map { it.id }.toSet()
      repository.update { s -> s.copy(pendingEvents = s.pendingEvents.filterNot { it.id in sent }) }
    }
  }

  private suspend fun pushProfile(api: SyncApi, link: CloudLink) {
    val state = repository.current()
    val dog = state.dog ?: return
    if (!state.profileDirty) return
    val version = api.putProfile(link.dogId, json.encodeToJsonElement(SharedProfile(dog, state.schedule)))
    repository.update { it.copy(profileVersion = version, profileDirty = false) }
  }

  private suspend fun pullProfile(api: SyncApi, link: CloudLink) {
    if (repository.current().profileDirty) return
    val dto = api.dog(link.dogId)
    val profile = runCatching { json.decodeFromJsonElement<SharedProfile>(dto.profile) }.getOrNull()
    repository.update { s ->
      var next = s.copy(members = dto.members)
      if (profile != null && dto.version != s.profileVersion) {
        val oldTimes = s.schedule.associate { it.id to it.hour * 60 + it.minute }
        val ids = profile.schedule.map { it.id }.toSet()
        next =
          next.copy(
            dog = profile.dog,
            schedule = profile.schedule,
            retries = next.retries.filter { it.scheduleItemId in ids },
            overrides =
              next.overrides.filter { override ->
                val item = profile.schedule.firstOrNull { it.id == override.scheduleItemId }
                item != null && oldTimes[item.id] == item.hour * 60 + item.minute
              },
            profileVersion = dto.version,
          )
      }
      next
    }
  }

  /** Toont de nieuwste gebeurtenis van iemand anders, maar alleen als ze vers is (niet bij het ophalen van oude). */
  private suspend fun announce(events: List<RemoteEvent>, link: CloudLink) {
    val state = repository.current()
    val known = state.logs.map { it.id }.toSet() + state.outside.map { it.id }.toSet()
    val recent = System.currentTimeMillis() - 10 * 60_000L
    val latest =
      events
        .filter { it.userId != link.userId && it.id !in known && it.at >= recent }
        .maxByOrNull { it.at } ?: return
    LiveBanner.from(latest, state.dog?.name ?: "je hond")?.let { _banners.emit(it) }
  }

  private suspend fun pullEvents(api: SyncApi, link: CloudLink) {
    var hasMore = true
    while (hasMore) {
      val after = repository.current().eventCursor
      val page = api.events(link.dogId, after)
      announce(page.events, link)
      repository.update { s ->
        var next = s
        for (event in page.events) next = CloudSync.apply(event, next)
        next.copy(eventCursor = maxOf(next.eventCursor, page.cursor))
      }
      hasMore = page.hasMore && page.events.isNotEmpty()
    }
  }

  /** Maakt de JSON voor een gebeurtenis in de wachtrij. */
  fun payloadOf(payload: MealEventPayload): JsonObject =
    json.encodeToJsonElement(payload) as JsonObject

  fun payloadOf(payload: OutsideEventPayload): JsonObject =
    json.encodeToJsonElement(payload) as JsonObject

  companion object {
    private val json = Json {
      ignoreUnknownKeys = true
      encodeDefaults = true
      explicitNulls = false
    }

    /** Past een gebeurtenis van iemand anders toe. Al bekende gebeurtenissen (ook je eigen) worden overgeslagen. */
    fun apply(event: RemoteEvent, state: AppState): AppState =
      when (event.kind) {
        "meal" -> {
          val payload = runCatching { json.decodeFromJsonElement<MealEventPayload>(event.payload) }.getOrNull()
          if (payload == null || state.logs.any { it.id == payload.logId }) {
            state
          } else {
            val log =
              FeedingLog(
                id = payload.logId,
                scheduleItemId = payload.scheduleItemId,
                type = payload.mealType,
                plannedAt = payload.plannedAt,
                recordedAt = event.at,
                outcome = payload.outcome,
                attempt = payload.attempt,
                byName = event.userName,
                byUserId = event.userId,
              )
            val retries =
              state.retries.filterNot {
                it.scheduleItemId == payload.scheduleItemId && it.originalPlannedAt == payload.plannedAt
              } + listOfNotNull(payload.retry)
            val overrides =
              payload.override?.let { new ->
                state.overrides.filterNot { it.scheduleItemId == new.scheduleItemId && it.date == new.date } + new
              } ?: state.overrides
            state.copy(logs = state.logs + log, retries = retries, overrides = overrides)
          }
        }
        "outside" -> {
          val payload = runCatching { json.decodeFromJsonElement<OutsideEventPayload>(event.payload) }.getOrNull()
          if (payload == null || state.outside.any { it.id == payload.logId }) {
            state
          } else {
            state.copy(
              outside =
                state.outside +
                  OutsideLog(
                    payload.logId,
                    event.at,
                    payload.resolved(),
                    event.userName,
                    event.userId,
                    payload.weather,
                  )
            )
          }
        }
        else -> state
      }
  }
}
