package app.mydog.domain

import app.mydog.model.AgeGroup
import app.mydog.model.AppState
import app.mydog.model.MealType
import app.mydog.model.Outcome
import app.mydog.model.Verdict
import java.math.BigDecimal
import java.math.MathContext
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

enum class HealthLevel(val label: String) {
  HEALTHY("Gezond"),
  MODERATE("Gematigd"),
  UNHEALTHY("Ongezond"),
  BAD("Slecht"),
}

enum class TipKind {
  GOOD,
  ADVICE,
  WARNING,
}

data class Tip(val title: String, val text: String, val kind: TipKind)

data class HealthReport(
  val level: HealthLevel,
  val score: Int,
  val headline: String,
  val tips: List<Tip>,
  val hasData: Boolean,
)

/**
 * Leidt een status af uit de laatste 48 uur aan maaltijden, drinkbeurten en voedselincidenten. Dit
 * is een hulpmiddel voor de eigenaar, geen diagnose.
 */
object HealthEvaluator {
  private const val WINDOW_HOURS = 48L
  private const val INCIDENT_WINDOW_HOURS = 72L

  fun evaluate(state: AppState, now: LocalDateTime, zone: ZoneId): HealthReport {
    val nowMillis = now.toEpochMillis(zone)
    val windowStart = nowMillis - Duration.ofHours(WINDOW_HOURS).toMillis()
    val recent = state.logs.filter { it.recordedAt in windowStart..nowMillis }
    val incidents =
      state.incidents.filter {
        it.at >= nowMillis - Duration.ofHours(INCIDENT_WINDOW_HOURS).toMillis()
      }

    if (recent.isEmpty() && incidents.isEmpty()) {
      return HealthReport(
        level = HealthLevel.HEALTHY,
        score = 100,
        headline = "Nog geen gegevens. Vul na elke maaltijd in hoe het ging.",
        tips = generalTips(state, now.toLocalDate(), zone),
        hasData = false,
      )
    }

    var score = 100
    val tips = mutableListOf<Tip>()

    // Per maaltijd telt de laatste poging.
    val finals =
      recent
        .groupBy { it.scheduleItemId to it.plannedAt.toLocalDateTime(zone).toLocalDate() }
        .map { (_, logs) -> logs.maxBy { it.attempt } }

    val foodRefused = finals.count { it.type == MealType.FOOD && it.outcome == Outcome.REFUSED }
    val foodPartial = finals.count { it.type == MealType.FOOD && it.outcome == Outcome.PARTIAL }
    val foodLate = finals.count {
      it.type == MealType.FOOD && it.outcome == Outcome.EATEN && it.attempt > 1
    }
    val waterRefused = finals.count { it.type == MealType.WATER && it.outcome == Outcome.REFUSED }
    val waterPartial = finals.count { it.type == MealType.WATER && it.outcome == Outcome.PARTIAL }

    score -= foodRefused * 18 + foodPartial * 8 + foodLate * 4 + waterRefused * 8 + waterPartial * 3

    if (foodRefused + foodPartial + foodLate > 0) {
      tips +=
        Tip(
          "Eetlust stimuleren",
          "Zet het eten 15 tot 20 minuten neer en neem het daarna weg. Geef tussendoor geen snacks, " +
            "dan heeft je hond meer honger bij de volgende poging. Een beetje lauw water over de brokken helpt soms.",
          TipKind.ADVICE,
        )
    }
    if (foodPartial > 0) {
      tips +=
        Tip(
          "Kleinere porties",
          "Je hond eet regelmatig maar een deel. Controleer of de portie past bij het gewicht en de activiteit.",
          TipKind.ADVICE,
        )
    }
    if (waterRefused + waterPartial > 0) {
      tips +=
        Tip(
          "Drinken aanmoedigen",
          "Ververs het water, maak de bak schoon of probeer een andere bak. Wat water door het voer mengen helpt ook.",
          TipKind.ADVICE,
        )
    }

    incidents.forEach { incident ->
      when (incident.verdict) {
        Verdict.DANGEROUS -> {
          score -= 35
          tips +=
            Tip(
              "Mogelijk giftig: ${incident.foodName}",
              "Je gaf aan dat je hond ${incident.foodName.lowercase()} at. Bel je dierenarts, ook als je nog niets merkt.",
              TipKind.WARNING,
            )
        }
        Verdict.CAUTION -> {
          score -= 10
          tips +=
            Tip(
              "Let op na ${incident.foodName}",
              "Houd je hond de komende uren in de gaten voor braken, diarree of lusteloosheid.",
              TipKind.ADVICE,
            )
        }
        else -> Unit
      }
    }

    // Hoe lang heeft de hond al niets gegeten?
    val hasFoodSchedule = state.schedule.any { it.type == MealType.FOOD && it.enabled }
    val lastAte =
      state.logs
        .filter { it.type == MealType.FOOD && it.outcome != Outcome.REFUSED }
        .maxOfOrNull { it.recordedAt }
    val trackingSince = state.logs.minOfOrNull { it.recordedAt }
    val puppy = state.dog?.ageGroup == AgeGroup.PUPPY
    val alarmHours = if (puppy) 12L else 24L
    var forceBad = false

    if (hasFoodSchedule && trackingSince != null) {
      val reference = lastAte ?: trackingSince
      val hoursWithoutFood = Duration.ofMillis(nowMillis - reference).toHours()
      if (hoursWithoutFood >= alarmHours && (lastAte != null || foodRefused > 0)) {
        forceBad = true
        tips +=
          Tip(
            "Al $hoursWithoutFood uur niet gegeten",
            if (puppy) {
              "Een pup die een halve dag niet eet, moet naar de dierenarts. Bel vandaag nog."
            } else {
              "Eet je hond langer dan een dag niet, neem dan contact op met je dierenarts."
            },
            TipKind.WARNING,
          )
      } else if (hoursWithoutFood >= alarmHours * 2 / 3 && lastAte != null) {
        score -= 15
      }
    }

    score = score.coerceIn(0, 100)
    val level =
      when {
        forceBad -> HealthLevel.BAD
        score >= 80 -> HealthLevel.HEALTHY
        score >= 60 -> HealthLevel.MODERATE
        score >= 40 -> HealthLevel.UNHEALTHY
        else -> HealthLevel.BAD
      }
    if (forceBad) score = minOf(score, 35)

    if (level == HealthLevel.BAD && tips.none { it.title.startsWith("Al ") }) {
      tips +=
        Tip(
          "Contacteer je dierenarts",
          "Zie je braken, diarree, lusteloosheid of weigert je hond blijvend eten of water? Bel je dierenarts.",
          TipKind.WARNING,
        )
    }
    if (level == HealthLevel.HEALTHY) {
      tips.add(
        0,
        Tip(
          "Goed bezig",
          "Je hond eet en drinkt volgens schema. Houd dit ritme vast.",
          TipKind.GOOD,
        ),
      )
    }

    val headline =
      when (level) {
        HealthLevel.HEALTHY -> "Alles ziet er goed uit."
        HealthLevel.MODERATE -> "Kleine aandachtspunten, houd het in de gaten."
        HealthLevel.UNHEALTHY -> "Je hond eet of drinkt minder dan normaal."
        HealthLevel.BAD -> "Je hond heeft nu extra zorg nodig."
      }

    return HealthReport(
      level,
      score,
      headline,
      (tips + generalTips(state, now.toLocalDate(), zone)).distinctBy { it.title },
      hasData = true,
    )
  }

  private fun kg(value: Double): String =
    BigDecimal(value).round(MathContext(6)).stripTrailingZeros().toPlainString() + " kg"

  private fun nutritionTips(state: AppState, today: LocalDate, zone: ZoneId): List<Tip> {
    val dog = state.dog ?: return emptyList()
    val assessment = FeedingAdvisor.assess(state, today, zone) ?: return emptyList()
    val tips = mutableListOf<Tip>()
    val need = assessment.need
    when (assessment.verdict) {
      FeedingVerdict.TOO_LITTLE ->
        tips +=
          Tip(
            "Schema geeft te weinig voer",
            "Er staat ${assessment.plannedGrams ?: 0} g per dag gepland, terwijl ${dog.name} bij ${kg(dog.weightKg)} en deze leeftijd ongeveer ${need.grams} g nodig heeft. Pas de porties aan in het tabblad Schema.",
            TipKind.ADVICE,
          )
      FeedingVerdict.TOO_MUCH ->
        tips +=
          Tip(
            "Schema geeft te veel voer",
            "Er staat ${assessment.plannedGrams ?: 0} g per dag gepland, terwijl ${dog.name} ongeveer ${need.grams} g nodig heeft. Te veel eten geeft overgewicht; verlaag de porties of tel snacks mee.",
            TipKind.WARNING,
          )
      else -> Unit
    }
    FeedingAdvisor.recentIntakeRatio(state, today, zone)?.let { ratio ->
      if (ratio < 0.8) {
        tips +=
          Tip(
            "De laatste dagen te weinig gegeten",
            "Gisteren en eergisteren at ${dog.name} gemiddeld ${(ratio * 100).toInt()}% van wat nodig is. Houd het in de gaten en bel je dierenarts als dit aanhoudt.",
            TipKind.WARNING,
          )
      } else if (ratio > 1.2) {
        tips +=
          Tip(
            "De laatste dagen te veel gegeten",
            "Gisteren en eergisteren kreeg ${dog.name} gemiddeld ${(ratio * 100).toInt()}% van wat nodig is. Verlaag de porties of tel snacks mee.",
            TipKind.ADVICE,
          )
      }
    }
    val info = BreedCatalog.find(dog.breed)
    val status = info?.weightStatus(dog.weightKg)
    if (info != null && status != null && dog.ageGroup != AgeGroup.PUPPY) {
      when (status) {
        WeightStatus.BELOW ->
          tips +=
            Tip(
              "Gewicht onder het gemiddelde voor het ras",
              "${info.name}s wegen meestal ${info.weightRangeText}. Laat je dierenarts de conditie van ${dog.name} beoordelen.",
              TipKind.ADVICE,
            )
        WeightStatus.ABOVE ->
          tips +=
            Tip(
              "Gewicht boven het gemiddelde voor het ras",
              "${info.name}s wegen meestal ${info.weightRangeText}. Vraag je dierenarts of ${dog.name} wat moet afvallen; dat kan bij grote honden ook gewoon een zwaar gebouwde hond zijn.",
              TipKind.ADVICE,
            )
        WeightStatus.NORMAL -> Unit
      }
    }
    return tips
  }

  private fun generalTips(state: AppState, today: LocalDate, zone: ZoneId): List<Tip> {
    val dog = state.dog ?: return emptyList()
    val waterMl = (dog.weightKg * 50).toInt()
    val tips = nutritionTips(state, today, zone).toMutableList()
    tips +=
      Tip(
        "Water",
        "${dog.name} heeft ongeveer $waterMl ml water per dag nodig. Zorg dat er altijd vers water staat.",
        TipKind.GOOD,
      )
    when (dog.ageGroup) {
      AgeGroup.PUPPY ->
        tips +=
          Tip(
            "Pup",
            "Pups eten best drie tot vier kleine maaltijden per dag op vaste tijden.",
            TipKind.GOOD,
          )
      AgeGroup.SENIOR ->
        tips +=
          Tip(
            "Senior",
            "Oudere honden eten soms minder. Lauw voer ruikt sterker en maakt het aantrekkelijker.",
            TipKind.GOOD,
          )
      AgeGroup.ADULT -> Unit
    }
    return tips
  }
}
