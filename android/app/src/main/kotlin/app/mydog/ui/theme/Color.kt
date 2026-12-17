package app.mydog.ui.theme

import androidx.compose.ui.graphics.Color
import app.mydog.domain.HealthLevel
import app.mydog.model.Verdict

val Forest = Color(0xFF2F5D50)
val ForestLight = Color(0xFFDCEBE4)
val Apricot = Color(0xFFF2994A)
val ApricotLight = Color(0xFFFDE8D5)
val Cream = Color(0xFFFBF5EE)
val Ink = Color(0xFF1F2A26)
val Muted = Color(0xFF6B7772)
val CardWhite = Color(0xFFFFFFFF)

val StatusHealthy = Color(0xFF2E9E6B)
val StatusModerate = Color(0xFFE0A526)
val StatusUnhealthy = Color(0xFFE07A2E)
val StatusBad = Color(0xFFD64545)

fun HealthLevel.color(): Color =
  when (this) {
    HealthLevel.HEALTHY -> StatusHealthy
    HealthLevel.MODERATE -> StatusModerate
    HealthLevel.UNHEALTHY -> StatusUnhealthy
    HealthLevel.BAD -> StatusBad
  }

fun Verdict.color(): Color =
  when (this) {
    Verdict.SAFE -> StatusHealthy
    Verdict.CAUTION -> StatusModerate
    Verdict.DANGEROUS -> StatusBad
    Verdict.UNKNOWN -> Muted
  }

fun Verdict.label(): String =
  when (this) {
    Verdict.SAFE -> "Mag"
    Verdict.CAUTION -> "Met mate"
    Verdict.DANGEROUS -> "Niet geven"
    Verdict.UNKNOWN -> "Onbekend"
  }

/** Kleur voor een score van 0 tot 100. */
fun scoreColor(score: Int): Color =
  when {
    score >= 80 -> StatusHealthy
    score >= 60 -> StatusModerate
    score >= 40 -> StatusUnhealthy
    else -> StatusBad
  }
