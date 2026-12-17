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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.mydog.domain.HealthReport
import app.mydog.ui.theme.color

/** Grote kaart bovenaan met de status ("Gezond", "Gematigd", ...) en de score. */
@Composable
fun StatusCard(dogName: String, report: HealthReport, modifier: Modifier = Modifier) {
  val accent = report.level.color()
  Row(
    modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(28.dp))
      .background(Brush.linearGradient(listOf(accent, accent.copy(alpha = 0.78f))))
      .padding(20.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(18.dp),
  ) {
    Column(Modifier.weight(1f)) {
      Text(
        "Status van $dogName",
        color = Color.White.copy(alpha = 0.85f),
        style = MaterialTheme.typography.labelLarge,
      )
      Spacer(Modifier.height(4.dp))
      Text(report.level.label, color = Color.White, style = MaterialTheme.typography.displaySmall)
      Spacer(Modifier.height(6.dp))
      Text(
        report.headline,
        color = Color.White.copy(alpha = 0.92f),
        style = MaterialTheme.typography.bodyMedium,
      )
    }
    ScoreRing(
      score = report.score,
      color = Color.White,
      trackColor = Color.White.copy(alpha = 0.25f),
      textColor = Color.White,
      caption = "score",
    )
  }
}
