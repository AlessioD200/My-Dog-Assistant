package app.mydog.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.mydog.model.FoodResult
import app.mydog.model.ResultSource
import app.mydog.model.Verdict
import app.mydog.ui.theme.StatusBad
import app.mydog.ui.theme.color
import app.mydog.ui.theme.label
import app.mydog.ui.theme.scoreColor

/** Toont of een hond iets mag eten, met veiligheids- en kwaliteitsscore. */
@Composable
fun VerdictCard(
  result: FoodResult,
  modifier: Modifier = Modifier,
  onDogAteIt: (() -> Unit)? = null,
) {
  val accent = result.verdict.color()
  Card(
    modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    shape = MaterialTheme.shapes.large,
  ) {
    Column(Modifier.padding(20.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
          Text(result.name, style = MaterialTheme.typography.headlineMedium)
          Spacer(Modifier.height(6.dp))
          Text(
            result.verdict.label(),
            color = Color.White,
            style = MaterialTheme.typography.labelLarge,
            modifier =
              Modifier.background(accent, RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 5.dp),
          )
        }
      }
      Spacer(Modifier.height(16.dp))
      Row(
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        ScoreRing(
          result.safetyScore,
          scoreColor(result.safetyScore),
          size = 82.dp,
          stroke = 8.dp,
          caption = "veilig",
        )
        ScoreRing(
          result.qualityScore,
          scoreColor(result.qualityScore),
          size = 82.dp,
          stroke = 8.dp,
          caption = "kwaliteit",
        )
        Text(
          result.summary,
          style = MaterialTheme.typography.bodyLarge,
          modifier = Modifier.weight(1f),
        )
      }
      Spacer(Modifier.height(16.dp))
      result.reasons.forEach { reason ->
        Row(Modifier.padding(vertical = 3.dp)) {
          Text("•  ", color = accent)
          Text(reason, style = MaterialTheme.typography.bodyMedium)
        }
      }
      Spacer(Modifier.height(12.dp))
      Text("Portie", style = MaterialTheme.typography.titleMedium)
      Text(result.portionAdvice, style = MaterialTheme.typography.bodyMedium)
      if (result.seeVet) {
        Spacer(Modifier.height(12.dp))
        Text(
          "Heeft je hond dit gegeten? Bel meteen je dierenarts.",
          color = StatusBad,
          style = MaterialTheme.typography.titleMedium,
        )
      }
      Spacer(Modifier.height(12.dp))
      Text(
        if (result.source == ResultSource.AI)
          "Beoordeeld door AI (Claude). Twijfel je? Vraag je dierenarts."
        else "Uit de ingebouwde lijst van My DOG.",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (
        onDogAteIt != null && result.verdict != Verdict.SAFE && result.verdict != Verdict.UNKNOWN
      ) {
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = onDogAteIt, modifier = Modifier.fillMaxWidth()) {
          Text("Mijn hond heeft dit gegeten")
        }
      }
    }
  }
}
