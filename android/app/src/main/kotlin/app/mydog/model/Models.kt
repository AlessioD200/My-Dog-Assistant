package app.mydog.model

import app.mydog.domain.FeedingAdvisor
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class MealType {
  FOOD,
  WATER,
}

@Serializable
enum class AgeGroup {
  PUPPY,
  ADULT,
  SENIOR,
}

@Serializable
data class Dog(
  val name: String,
  val breed: String = "",
  val weightKg: Double = 10.0,
  val ageGroup: AgeGroup = AgeGroup.ADULT,
  /** Gesteriliseerd of gecastreerd (null = ja). Zulke honden hebben minder energie nodig. */
  val neutered: Boolean? = null,
  /** Energie van het voer in kcal per 100 g (null = droogvoer, 350). */
  val foodKcalPer100g: Double? = null,
)

/** Een vast moment in het dagschema, zoals "Ontbijt 07:30". */
@Serializable
data class ScheduleItem(
  val id: String,
  val type: MealType,
  val hour: Int,
  val minute: Int,
  val label: String,
  val amount: String = "",
  val enabled: Boolean = true,
  /** Gewicht van de portie in gram, voor het voedingsadvies (alleen bij eten). */
  val grams: Int? = null,
)

@Serializable
enum class Outcome {
  EATEN,
  PARTIAL,
  REFUSED,
}

/** Wat er gebeurde bij één poging (de geplande maaltijd of een nieuwe poging). */
@Serializable
data class FeedingLog(
  val id: String,
  val scheduleItemId: String,
  val type: MealType,
  /** Het oorspronkelijk geplande moment van deze maaltijd (epoch millis). */
  val plannedAt: Long,
  val recordedAt: Long,
  val outcome: Outcome,
  /** 1 = de geplande maaltijd, 2 = eerste nieuwe poging, enz. */
  val attempt: Int,
  /** Wie dit invulde, als de hond met anderen gedeeld wordt. */
  val byName: String? = null,
  val byUserId: String? = null,
)

/** Een automatisch berekende nieuwe poging na een geweigerde maaltijd. */
@Serializable
data class Retry(
  val id: String,
  val scheduleItemId: String,
  val type: MealType,
  val originalPlannedAt: Long,
  val retryAt: Long,
  val attempt: Int,
)

/** Een eenmalige verschuiving van een schema-item op één dag (ISO-datum). */
@Serializable
data class TimeOverride(
  val scheduleItemId: String,
  val date: String,
  val hour: Int,
  val minute: Int,
  val reason: String,
)

@Serializable
enum class Verdict {
  @SerialName("safe") SAFE,
  @SerialName("caution") CAUTION,
  @SerialName("dangerous") DANGEROUS,
  @SerialName("unknown") UNKNOWN;

  /** Hoe hoger, hoe gevaarlijker. Handig om de "slechtste" beoordeling te kiezen. */
  val severity: Int
    get() =
      when (this) {
        SAFE -> 0
        UNKNOWN -> 1
        CAUTION -> 2
        DANGEROUS -> 3
      }
}

@Serializable
enum class ResultSource {
  LOCAL,
  AI,
}

@Serializable
data class FoodResult(
  val name: String,
  val verdict: Verdict,
  val safetyScore: Int,
  val qualityScore: Int,
  val summary: String,
  val reasons: List<String>,
  val portionAdvice: String,
  val seeVet: Boolean = false,
  val source: ResultSource = ResultSource.LOCAL,
)

@Serializable
data class CustomFood(
  val id: String,
  val name: String,
  val ingredients: List<String>,
  val result: FoodResult,
  val createdAt: Long,
)

/** De eigenaar gaf aan dat de hond iets at dat niet (helemaal) veilig is. */
@Serializable
data class FoodIncident(
  val id: String,
  val foodName: String,
  val verdict: Verdict,
  val at: Long,
)

@Serializable
data class Settings(
  val backendUrl: String = "",
  val appToken: String = "",
  /** Jouw naam op dit toestel, ook als je niets deelt. */
  val userName: String? = null,
  /** De plaats waarvoor het weer getoond wordt. */
  val weatherPlace: WeatherPlace? = null,
)

@Serializable
data class AppState(
  val dog: Dog? = null,
  val schedule: List<ScheduleItem> = emptyList(),
  val logs: List<FeedingLog> = emptyList(),
  val retries: List<Retry> = emptyList(),
  val overrides: List<TimeOverride> = emptyList(),
  val customFoods: List<CustomFood> = emptyList(),
  val incidents: List<FoodIncident> = emptyList(),
  val outside: List<OutsideLog> = emptyList(),
  val settings: Settings = Settings(),
  // Delen met familie en vrienden
  val cloud: CloudLink? = null,
  val members: List<HouseholdMember> = emptyList(),
  val pendingEvents: List<SyncEvent> = emptyList(),
  val eventCursor: Int = 0,
  val profileVersion: Int = 0,
  val profileDirty: Boolean = false,
  val lastSyncAt: Long? = null,
) {
  /** Wie je bent: de naam in de gedeelde groep, anders de naam die je zelf invulde. */
  val displayName: String?
    get() = cloud?.userName?.takeIf { it.isNotBlank() } ?: settings.userName?.takeIf { it.isNotBlank() }

  companion object {
    fun defaultSchedule(ageGroup: AgeGroup): List<ScheduleItem> =
      defaultSchedule(Dog(name = "", ageGroup = ageGroup))

    /** Een redelijk startschema; pups krijgen drie maaltijden per dag. */
    fun defaultSchedule(dog: Dog): List<ScheduleItem> {
      val portion =
        FeedingAdvisor.portionGrams(dog, if (dog.ageGroup == AgeGroup.PUPPY) 3 else 2)
      val meals =
        if (dog.ageGroup == AgeGroup.PUPPY) {
          listOf(
            ScheduleItem("breakfast", MealType.FOOD, 7, 30, "Ontbijt", grams = portion),
            ScheduleItem("lunch", MealType.FOOD, 12, 30, "Middagmaal", grams = portion),
            ScheduleItem("dinner", MealType.FOOD, 17, 30, "Avondeten", grams = portion),
          )
        } else {
          listOf(
            ScheduleItem("breakfast", MealType.FOOD, 7, 30, "Ontbijt", grams = portion),
            ScheduleItem("dinner", MealType.FOOD, 18, 0, "Avondeten", grams = portion),
          )
        }
      val water =
        listOf(
          ScheduleItem("water-morning", MealType.WATER, 9, 0, "Water verversen"),
          ScheduleItem("water-afternoon", MealType.WATER, 14, 0, "Water"),
          ScheduleItem("water-evening", MealType.WATER, 20, 30, "Water"),
        )
      return (meals + water).sortedBy { it.hour * 60 + it.minute }
    }
  }
}
