package app.mydog.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mydog.domain.MealState
import app.mydog.domain.MealStatus
import app.mydog.domain.clock
import app.mydog.domain.toLocalDateTime
import app.mydog.model.MealType
import app.mydog.model.Outcome
import app.mydog.ui.theme.Muted
import app.mydog.ui.theme.StatusBad
import app.mydog.ui.theme.StatusHealthy
import app.mydog.ui.theme.StatusModerate
import java.time.ZoneId

@Composable
fun MealCard(meal: MealStatus, onRecord: (Outcome) -> Unit, modifier: Modifier = Modifier) {
  val zone = ZoneId.systemDefault()
  val isFood = meal.item.type == MealType.FOOD
  val (statusText, statusColor) =
    when (meal.state) {
      MealState.UPCOMING -> "Gepland" to Muted
      MealState.DUE -> "Nu aan de beurt" to MaterialTheme.colorScheme.secondary
      MealState.DONE -> (if (isFood) "Gegeten" else "Gedronken") to StatusHealthy
      MealState.PARTIAL -> "Deels" to StatusModerate
      MealState.REFUSED -> "Niet gelukt" to StatusBad
      MealState.RETRY_PENDING ->
        "Nieuwe poging om ${meal.retry!!.retryAt.toLocalDateTime(zone).clock()}" to StatusModerate
    }

  Card(
    modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    shape = MaterialTheme.shapes.medium,
  ) {
    Column(Modifier.padding(16.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
          Modifier.size(44.dp).background(statusColor.copy(alpha = 0.15f), CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Text(if (isFood) "🍖" else "💧", fontSize = 20.sp)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
          Text(meal.item.label, style = MaterialTheme.typography.titleMedium)
          val shifted = if (meal.shifted) " · verschoven" else ""
          val by =
            meal.lastLog?.let { log ->
              log.byName?.let { " · $it ${log.recordedAt.toLocalDateTime(zone).clock()}" }
            } ?: ""
          val amount = if (meal.item.amount.isNotBlank()) " · ${meal.item.amount}" else ""
          Text(
            "${meal.scheduledAt.clock()}$amount$shifted$by",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Text(statusText, color = statusColor, style = MaterialTheme.typography.labelLarge)
      }

      val canRecord = meal.state != MealState.DONE
      if (canRecord) {
        Row(
          Modifier.fillMaxWidth().padding(top = 12.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(onClick = { onRecord(Outcome.EATEN) }, modifier = Modifier.weight(1f)) {
            Text(if (isFood) "Gegeten" else "Gedronken")
          }
          if (isFood) {
            OutlinedButton(
              onClick = { onRecord(Outcome.PARTIAL) },
              modifier = Modifier.weight(1f),
            ) {
              Text("Een deel")
            }
          }
          TextButton(onClick = { onRecord(Outcome.REFUSED) }) { Text("Niet", color = StatusBad) }
        }
      }
    }
  }
}
