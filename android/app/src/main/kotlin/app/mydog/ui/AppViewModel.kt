package app.mydog.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.mydog.AppConfig
import app.mydog.MyDogApp
import app.mydog.data.InviteDto
import app.mydog.data.SyncException
import app.mydog.model.HouseholdMember
import app.mydog.model.JoinInvite
import app.mydog.model.OutsideActivity
import app.mydog.domain.FeedingAdvisor
import app.mydog.domain.FeedingAssessment
import app.mydog.domain.FoodEntry
import app.mydog.domain.HealthEvaluator
import app.mydog.domain.MealState
import app.mydog.model.MealType
import app.mydog.ui.components.DogMood
import app.mydog.domain.HealthReport
import app.mydog.domain.IngredientScorer
import app.mydog.domain.MealStatus
import app.mydog.domain.SchedulePlanner
import app.mydog.domain.toEpochMillis
import app.mydog.model.AppState
import app.mydog.model.CustomFood
import app.mydog.model.Dog
import app.mydog.model.FoodResult
import app.mydog.model.Outcome
import app.mydog.model.ScheduleItem
import app.mydog.model.CurrentWeather
import app.mydog.model.Settings
import app.mydog.model.WeatherPlace
import app.mydog.network.FoodCheckException
import app.mydog.network.WeatherApi
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Alles wat het startscherm toont. */
data class TodayUi(
  val meals: List<MealStatus>,
  val health: HealthReport,
  val feeding: FeedingAssessment?,
  val mood: DogMood,
)

sealed interface CheckUi {
  data object Idle : CheckUi

  data object Loading : CheckUi

  data class Result(val result: FoodResult, val question: String) : CheckUi

  data class Error(val message: String) : CheckUi

  /** Niets gevonden, maar dit lijkt erop ("Bedoelde je banaan?"). */
  data class Suggestion(val original: String, val entries: List<FoodEntry>) : CheckUi
}

/** Hoe de hond zich voelt: slapen 's nachts, honger bij etenstijd, blij na eten of buiten. */
private fun moodFor(state: AppState, meals: List<MealStatus>, now: LocalDateTime): DogMood {
  if (now.hour >= 22 || now.hour < 7) return DogMood.SLEEPING
  if (meals.any { it.item.type == MealType.FOOD && it.state == MealState.DUE }) return DogMood.HUNGRY
  val nowMillis = System.currentTimeMillis()
  val recentMeal =
    state.logs.any { it.outcome == Outcome.EATEN && nowMillis - it.recordedAt < 45 * 60_000L }
  val recentOutside = state.outside.any { nowMillis - it.at < 30 * 60_000L }
  return if (recentMeal || recentOutside) DogMood.HAPPY else DogMood.IDLE
}

class AppViewModel(application: Application) : AndroidViewModel(application) {
  private val app = application as MyDogApp
  private val repository = app.repository
  val knowledgeBase
    get() = app.knowledgeBase
  private val zone: ZoneId
    get() = ZoneId.systemDefault()

  /** Tikt elke 30 seconden zodat statussen als "nu aan de beurt" vanzelf bijwerken. */
  private val clock = flow {
    while (true) {
      emit(LocalDateTime.now())
      delay(30_000)
    }
  }

  val state: StateFlow<AppState?> =
    repository.state.stateIn(viewModelScope, SharingStarted.Eagerly, null)

  val today: StateFlow<TodayUi?> =
    combine(repository.state, clock) { state, now ->
        val meals = SchedulePlanner.dayPlan(state, now.toLocalDate(), now, zone)
        TodayUi(
          meals = meals,
          health = HealthEvaluator.evaluate(state, now, zone),
          feeding = FeedingAdvisor.assess(state, now.toLocalDate(), zone),
          mood = moodFor(state, meals, now),
        )
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

  /** Het weer voor de gekozen plaats; wordt elke 15 minuten ververst zolang iemand meekijkt. */
  @OptIn(ExperimentalCoroutinesApi::class)
  val weather: StateFlow<CurrentWeather?> =
    repository.state
      .map { it.settings.weatherPlace }
      .distinctUntilChanged()
      .flatMapLatest { place ->
        if (place == null) {
          flowOf(null)
        } else {
          flow {
            emit(null)
            while (true) {
              val fresh = runCatching { app.weatherApi.current(place) }.getOrNull()
              if (fresh != null) emit(fresh)
              delay(if (fresh != null) WeatherApi.CACHE_MILLIS else 60_000L)
            }
          }
        }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

  fun saveWeatherPlace(place: WeatherPlace?) = viewModelScope.launch { repository.saveWeatherPlace(place) }

  private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
  val messages: SharedFlow<String> = _messages

  private val _check = MutableStateFlow<CheckUi>(CheckUi.Idle)
  val check: StateFlow<CheckUi> = _check.asStateFlow()

  /** Zijn de AI-functies beschikbaar (aan en de app-sleutel ingevuld)? */
  val aiAvailable: StateFlow<Boolean> =
    repository.state
      .map { AppConfig.AI_ENABLED && it.settings.appToken.isNotBlank() }
      .stateIn(viewModelScope, SharingStarted.Eagerly, false)

  // Delen met familie en vrienden
  val syncing: StateFlow<Boolean> = repository.cloud.syncing
  val syncError: StateFlow<String?> = repository.cloud.error
  val banners: SharedFlow<app.mydog.model.LiveBanner> = repository.cloud.banners

  private val _pendingJoin = MutableStateFlow<JoinInvite?>(null)
  /** Een uitnodiging die via een link binnenkwam en nog afgehandeld moet worden. */
  val pendingJoin: StateFlow<JoinInvite?> = _pendingJoin.asStateFlow()

  fun setPendingJoin(invite: JoinInvite?) {
    _pendingJoin.value = invite
  }

  init {
    viewModelScope.launch { repository.rescheduleAll() }
  }

  fun recordOutside(activities: List<OutsideActivity>, atMillis: Long = System.currentTimeMillis()) =
    viewModelScope.launch {
      // Het weer hoort alleen bij een moment van nu, niet bij een tijd ver in het verleden.
      val snapshot = weather.value?.takeIf { System.currentTimeMillis() - atMillis < 30 * 60_000L }?.snapshot
      repository.recordOutside(activities, atMillis, snapshot)
      _messages.emit("Genoteerd: ${state.value?.dog?.name ?: "je hond"} is buiten geweest.")
    }

  fun saveMyName(name: String) = viewModelScope.launch { repository.saveMyName(name) }

  /** Zet het dagadvies voor voer als gram per maaltijd in het schema. */
  fun distributePortions() = viewModelScope.launch { repository.distributePortions() }

  /** Haalt de nieuwste gegevens op en stuurt wat nog in de wachtrij staat. */
  fun sync() = viewModelScope.launch { repository.cloud.sync() }

  /** Elke aanroep van de volgende functies geeft bij [onResult] een foutmelding of null als het lukte. */
  fun startSharing(name: String, onResult: (String?) -> Unit) = launchCloud(onResult) {
    repository.cloud.startSharing(name.trim())
    _messages.emit("Delen staat aan.")
  }

  fun joinHousehold(code: String, name: String, serverUrl: String?, onResult: (String?) -> Unit) =
    launchCloud(onResult) {
      repository.cloud.joinHousehold(code, name.trim(), serverUrl ?: AppConfig.SERVER_URL)
      _pendingJoin.value = null
      _messages.emit("Je volgt nu ${state.value?.dog?.name ?: "de hond"}.")
    }

  fun createInvite(onResult: (InviteDto?, String?) -> Unit) {
    viewModelScope.launch {
      try {
        onResult(repository.cloud.createInvite(), null)
      } catch (e: SyncException) {
        onResult(null, e.message)
      }
    }
  }

  fun renameMe(name: String, onResult: (String?) -> Unit) = launchCloud(onResult) {
    repository.cloud.renameMe(name.trim())
  }

  fun removeMember(member: HouseholdMember, onResult: (String?) -> Unit) = launchCloud(onResult) {
    repository.cloud.removeMember(member)
  }

  fun stopSharing(onResult: (String?) -> Unit) = launchCloud(onResult) {
    val name = state.value?.dog?.name ?: "je hond"
    repository.cloud.stopSharing()
    _messages.emit("Je deelt $name niet meer.")
  }

  private fun launchCloud(onResult: (String?) -> Unit, block: suspend () -> Unit) {
    viewModelScope.launch {
      try {
        block()
        onResult(null)
      } catch (e: SyncException) {
        onResult(e.message ?: "Er ging iets mis.")
      }
    }
  }

  fun saveDog(dog: Dog) = viewModelScope.launch { repository.saveDog(dog) }

  fun record(meal: MealStatus, outcome: Outcome) = viewModelScope.launch {
    val plannedAt = meal.retry?.originalPlannedAt ?: meal.scheduledAt.toEpochMillis(zone)
    val decision = repository.recordOutcome(meal.item.id, plannedAt, outcome, meal.nextAttempt)
    decision?.let { _messages.emit(it.message) }
  }

  fun saveScheduleItem(item: ScheduleItem) = viewModelScope.launch {
    repository.saveScheduleItem(item)
  }

  fun deleteScheduleItem(id: String) = viewModelScope.launch { repository.deleteScheduleItem(id) }

  fun saveSettings(settings: Settings) = viewModelScope.launch {
    repository.saveSettings(settings)
    _messages.emit("Instellingen bewaard.")
  }

  fun rescheduleNotifications() = viewModelScope.launch { repository.rescheduleAll() }

  /** Eerst de lokale kennisbank; pas als die niets vindt, vragen we het aan de AI. */
  fun askQuestion(question: String) {
    if (question.isBlank()) return
    viewModelScope.launch {
      val local = app.knowledgeBase.lookup(question)
      if (local != null) {
        _check.value = CheckUi.Result(local, question)
        return@launch
      }
      val close = app.knowledgeBase.suggestions(question)
      if (close.isNotEmpty()) {
        _check.value = CheckUi.Suggestion(question, close)
        return@launch
      }
      askAi(question)
    }
  }

  /** Vraagt het aan de AI (alleen als die beschikbaar is). */
  fun askAi(question: String) {
    viewModelScope.launch {
      runAi(question) { settings, dog -> app.api.check(settings, dog, question, null) }
    }
  }

  /** Toont het voorgestelde voedingsmiddel direct, zonder AI. */
  fun showSuggestion(entry: FoodEntry) {
    _check.value = CheckUi.Result(entry.toResult(), entry.displayName)
  }

  fun checkPhoto(jpegBase64: String) {
    viewModelScope.launch {
      runAi("Foto") { settings, dog -> app.api.check(settings, dog, null, jpegBase64) }
    }
  }

  fun clearCheck() {
    _check.value = CheckUi.Idle
  }

  private suspend fun runAi(label: String, call: suspend (Settings, Dog?) -> FoodResult) {
    val current = repository.current()
    if (!aiAvailable.value) {
      _check.value =
        CheckUi.Error(
          "Dit voedingsmiddel staat nog niet in de lijst. Controleer de spelling of bekijk de hele lijst."
        )
      return
    }
    _check.value = CheckUi.Loading
    _check.value =
      try {
        CheckUi.Result(call(current.settings, current.dog), label)
      } catch (e: FoodCheckException) {
        CheckUi.Error(e.message ?: "Er ging iets mis.")
      }
  }

  fun reportEaten(result: FoodResult) = viewModelScope.launch {
    repository.addIncident(result)
    _messages.emit("Genoteerd. De status van je hond is bijgewerkt.")
  }

  /** Scoort lokaal en bewaart meteen; [useAi] vraagt daarna een tweede mening aan de server. */
  fun saveCustomFood(
    name: String,
    ingredients: List<String>,
    useAi: Boolean,
    existing: CustomFood? = null,
  ) = viewModelScope.launch {
    val id = existing?.id ?: UUID.randomUUID().toString()
    val local = IngredientScorer.score(name, ingredients, app.knowledgeBase)
    repository.saveCustomFood(name, ingredients, local, id)
    if (!useAi) return@launch
    val current = repository.current()
    try {
      val ai = app.api.score(current.settings, current.dog, name, ingredients)
      // De AI mag een score nooit veiliger maken dan de lokale controle op giftige ingrediënten.
      val merged =
        if (local.verdict.severity > ai.verdict.severity) {
          ai.copy(verdict = local.verdict, safetyScore = minOf(ai.safetyScore, local.safetyScore))
        } else {
          ai
        }
      repository.saveCustomFood(name, ingredients, merged, id)
      _messages.emit("AI-analyse toegevoegd.")
    } catch (e: FoodCheckException) {
      _messages.emit(e.message ?: "AI-analyse mislukt.")
    }
  }

  fun deleteCustomFood(id: String) = viewModelScope.launch { repository.deleteCustomFood(id) }
}
