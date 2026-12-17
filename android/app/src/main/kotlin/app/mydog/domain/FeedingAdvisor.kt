package app.mydog.domain

import app.mydog.model.AgeGroup
import app.mydog.model.AppState
import app.mydog.model.Dog
import app.mydog.model.MealType
import app.mydog.model.Outcome
import app.mydog.model.ScheduleItem
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.pow
import kotlin.math.roundToInt

enum class FeedingVerdict(val label: String) {
  TOO_LITTLE("Te weinig"),
  GOOD("Goed"),
  TOO_MUCH("Te veel"),
}

data class DailyNeed(val kcal: Int, val grams: Int, val gramsLow: Int, val gramsHigh: Int)

data class FeedingAssessment(
  val need: DailyNeed,
  /** Wat er in het schema staat, in gram per dag (null als er geen hoeveelheden zijn ingesteld). */
  val plannedGrams: Int?,
  val plannedRatio: Double?,
  val verdict: FeedingVerdict?,
  /** Wat vandaag al gegeten is, in gram. */
  val eatenTodayGrams: Int,
)

/**
 * Rekent uit hoeveel voer een hond per dag nodig heeft en of het schema daarbij past. Basis:
 * rustenergie (70 × kg^0,75) maal een factor voor leeftijd en sterilisatie. Een richtlijn, geen
 * voorschrift. Dezelfde regels als FeedingAdvisor.swift in de iOS-app.
 */
object FeedingAdvisor {
  const val DEFAULT_KCAL_PER_100G = 350.0
  /** Binnen 15% van het advies noemen we goed. */
  const val TOLERANCE = 0.15

  fun energyFactor(dog: Dog): Double {
    val neutered = dog.neutered ?: true
    return when (dog.ageGroup) {
      AgeGroup.PUPPY -> 2.0
      AgeGroup.ADULT -> if (neutered) 1.6 else 1.8
      AgeGroup.SENIOR -> if (neutered) 1.4 else 1.6
    }
  }

  fun dailyNeed(dog: Dog): DailyNeed {
    val rer = 70 * dog.weightKg.coerceAtLeast(0.5).pow(0.75)
    val kcal = rer * energyFactor(dog)
    val density = (dog.foodKcalPer100g ?: DEFAULT_KCAL_PER_100G).coerceAtLeast(30.0) / 100
    val grams = kcal / density
    return DailyNeed(
      kcal = kcal.roundToInt(),
      grams = grams.roundToInt(),
      gramsLow = (grams * (1 - TOLERANCE)).roundToInt(),
      gramsHigh = (grams * (1 + TOLERANCE)).roundToInt(),
    )
  }

  /** Gram per maaltijd, afgerond op 5. */
  fun portionGrams(dog: Dog, meals: Int): Int {
    val each = dailyNeed(dog).grams.toDouble() / meals.coerceAtLeast(1)
    return (each / 5).roundToInt() * 5
  }

  fun assess(state: AppState, today: LocalDate, zone: ZoneId): FeedingAssessment? {
    val dog = state.dog ?: return null
    val need = dailyNeed(dog)
    val planned =
      state.schedule
        .filter { it.enabled && it.type == MealType.FOOD }
        .mapNotNull { it.grams }
        .takeIf { it.isNotEmpty() }
        ?.sum()
    val ratio = planned?.let { it.toDouble() / need.grams.coerceAtLeast(1) }
    val verdict =
      ratio?.let {
        when {
          it < 1 - TOLERANCE -> FeedingVerdict.TOO_LITTLE
          it > 1 + TOLERANCE -> FeedingVerdict.TOO_MUCH
          else -> FeedingVerdict.GOOD
        }
      }
    return FeedingAssessment(need, planned, ratio, verdict, eatenGrams(state, today, zone))
  }

  /** Wat er op één dag gegeten is: een hele maaltijd telt voor 100%, een deel voor 50%. */
  fun eatenGrams(state: AppState, day: LocalDate, zone: ZoneId): Int {
    var total = 0.0
    for (item in state.schedule) {
      if (item.type != MealType.FOOD) continue
      val grams = item.grams ?: continue
      val last = SchedulePlanner.logsFor(state, item, day, zone).lastOrNull() ?: continue
      when (last.outcome) {
        Outcome.EATEN -> total += grams
        Outcome.PARTIAL -> total += grams / 2.0
        Outcome.REFUSED -> {}
      }
    }
    return total.roundToInt()
  }

  /** Verdeelt het dagadvies over de eetmomenten (afgerond op 5 g). */
  fun distribute(schedule: List<ScheduleItem>, dog: Dog): List<ScheduleItem> {
    val count = schedule.count { it.enabled && it.type == MealType.FOOD }
    if (count == 0) return schedule
    val portion = portionGrams(dog, count)
    return schedule.map {
      if (it.enabled && it.type == MealType.FOOD) it.copy(grams = portion, amount = "$portion g")
      else it
    }
  }

  /** Gemiddelde van de laatste volledige dagen (gisteren en eergisteren) tegenover het advies. */
  fun recentIntakeRatio(state: AppState, today: LocalDate, zone: ZoneId): Double? {
    val dog = state.dog ?: return null
    if (state.schedule.none { it.type == MealType.FOOD && it.grams != null }) return null
    val need = dailyNeed(dog).grams.toDouble()
    val days =
      (1L..2L).map { today.minusDays(it) }.filter { day ->
        state.logs.any { it.type == MealType.FOOD && it.plannedAt.toLocalDateTime(zone).toLocalDate() == day }
      }
    if (days.isEmpty()) return null
    return days.map { eatenGrams(state, it, zone).toDouble() }.average() / need
  }
}
