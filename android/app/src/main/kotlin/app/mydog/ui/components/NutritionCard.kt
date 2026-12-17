package app.mydog.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.mydog.domain.DailyNeed
import app.mydog.domain.FeedingAssessment
import app.mydog.domain.FeedingAdvisor
import app.mydog.domain.FeedingVerdict
import app.mydog.model.AgeGroup
import app.mydog.model.Dog
import app.mydog.ui.theme.Ink
import app.mydog.ui.theme.Muted
import app.mydog.ui.theme.StatusBad
import app.mydog.ui.theme.StatusHealthy
import app.mydog.ui.theme.StatusModerate

private fun FeedingVerdict?.accent(): Color =
  when (this) {
    FeedingVerdict.GOOD -> StatusHealthy
    FeedingVerdict.TOO_LITTLE -> StatusModerate
    FeedingVerdict.TOO_MUCH -> StatusBad
    null -> Muted
  }

private fun AgeGroup.shortLabel(): String =
  when (this) {
    AgeGroup.PUPPY -> "pup"
    AgeGroup.ADULT -> "volwassen"
    AgeGroup.SENIOR -> "senior"
  }

private fun Double.plain(): String = if (this % 1.0 == 0.0) toLong().toString() else toString()

/** Hoeveel voer past bij leeftijd en gewicht, en past het schema daarbij? */
@Composable
fun NutritionCard(
  dog: Dog,
  assessment: FeedingAssessment,
  onDistribute: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val color = assessment.verdict.accent()
  val need = assessment.need
  Card(
    modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    shape = MaterialTheme.shapes.large,
  ) {
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Voeding", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        assessment.verdict?.let { verdict ->
          Text(
            verdict.label,
            color = color,
            style = MaterialTheme.typography.labelLarge,
            modifier =
              Modifier.background(color.copy(alpha = 0.15f), RoundedCornerShape(50))
                .padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }

      Text(
        buildAnnotatedString {
          append("${dog.name} (${dog.weightKg.plain()} kg, ${dog.ageGroup.shortLabel()}) heeft ongeveer ")
          withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("${need.kcal} kcal") }
          append(" nodig, dat is ")
          withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("± ${need.grams} g") }
          append(" voer per dag.")
        },
        style = MaterialTheme.typography.bodyMedium,
      )

      val planned = assessment.plannedGrams
      val ratio = assessment.plannedRatio
      if (planned != null && ratio != null) {
        Gauge(ratio, color)
        Row {
          Text(
            "Schema: $planned g per dag",
            style = MaterialTheme.typography.bodySmall,
            color = Muted,
            modifier = Modifier.weight(1f),
          )
          Text(
            "Vandaag gegeten: ${assessment.eatenTodayGrams} g",
            style = MaterialTheme.typography.bodySmall,
            color = Muted,
          )
        }
        Text(advice(assessment, planned), style = MaterialTheme.typography.bodySmall, color = Ink)
        if (assessment.verdict != FeedingVerdict.GOOD) {
          OutlinedButton(onDistribute) { Text("Porties automatisch aanpassen") }
        }
      } else {
        Text(
          "Er staan nog geen hoeveelheden in het schema. Stel per maaltijd het aantal gram in om te zien of het klopt.",
          style = MaterialTheme.typography.bodySmall,
          color = Muted,
        )
        OutlinedButton(onDistribute) { Text("Porties automatisch instellen") }
      }
      Text(
        "Richtlijn bij ${(dog.foodKcalPer100g ?: FeedingAdvisor.DEFAULT_KCAL_PER_100G).toInt()} kcal per 100 g voer. " +
          "Activiteit, ras en conditie tellen ook mee; snacks tel je erbij. Twijfel je, vraag je dierenarts.",
        style = MaterialTheme.typography.labelSmall,
        color = Muted,
      )
    }
  }
}

private fun advice(assessment: FeedingAssessment, planned: Int): String {
  val need = assessment.need
  return when (assessment.verdict) {
    FeedingVerdict.TOO_LITTLE ->
      "Dit is minder dan nodig: ${need.grams - planned} g per dag te weinig. Op termijn kan je hond afvallen."
    FeedingVerdict.TOO_MUCH ->
      "Dit is ${planned - need.grams} g per dag meer dan nodig. Op termijn kan je hond aankomen."
    else -> "Dit zit binnen de richtlijn (${need.gramsLow} tot ${need.gramsHigh} g)."
  }
}

/** Balk met het schema ten opzichte van het advies; het groene vak is het goede bereik. */
@Composable
private fun Gauge(ratio: Double, color: Color) {
  val track = Ink.copy(alpha = 0.08f)
  val band = StatusHealthy.copy(alpha = 0.25f)
  val surface = MaterialTheme.colorScheme.surfaceContainer
  Canvas(
    Modifier.fillMaxWidth().height(16.dp).semantics {
      contentDescription = "Schema is ${(ratio * 100).toInt()} procent van het advies"
    }
  ) {
    val scale = 1.6f
    val low = ((1 - FeedingAdvisor.TOLERANCE) / scale).toFloat()
    val high = ((1 + FeedingAdvisor.TOLERANCE) / scale).toFloat()
    val round = CornerRadius(size.height / 2)
    drawRoundRect(track, size = size, cornerRadius = round)
    drawRoundRect(
      band,
      topLeft = Offset(size.width * low, 0f),
      size = Size(size.width * (high - low), size.height),
      cornerRadius = round,
    )
    val diameter = 16.dp.toPx()
    val x = (size.width * ratio.toFloat() / scale - diameter / 2).coerceIn(0f, size.width - diameter)
    val center = Offset(x + diameter / 2, size.height / 2)
    drawCircle(surface, radius = diameter / 2, center = center)
    drawCircle(color, radius = diameter / 2 - 2.dp.toPx(), center = center)
  }
}

@Preview(showBackground = true)
@Composable
private fun NutritionCardPreview() {
  NutritionCard(
    dog = Dog(name = "Fenna", weightKg = 12.5),
    assessment =
      FeedingAssessment(
        need = DailyNeed(kcal = 600, grams = 171, gramsLow = 145, gramsHigh = 197),
        plannedGrams = 120,
        plannedRatio = 0.7,
        verdict = FeedingVerdict.TOO_LITTLE,
        eatenTodayGrams = 60,
      ),
    onDistribute = {},
    modifier = Modifier.padding(16.dp),
  )
}
