package app.mydog.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mydog.domain.Tip
import app.mydog.domain.TipKind
import app.mydog.ui.theme.StatusBad
import app.mydog.ui.theme.StatusHealthy
import app.mydog.ui.theme.StatusModerate

@Composable
fun TipCard(tip: Tip, modifier: Modifier = Modifier) {
  val (icon, color) =
    when (tip.kind) {
      TipKind.GOOD -> "✅" to StatusHealthy
      TipKind.ADVICE -> "💡" to StatusModerate
      TipKind.WARNING -> "⚠️" to StatusBad
    }
  Card(
    modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.10f)),
    shape = MaterialTheme.shapes.medium,
  ) {
    Row(Modifier.padding(16.dp)) {
      Text(icon, fontSize = 20.sp, modifier = Modifier.padding(end = 12.dp))
      Column {
        Text(tip.title, style = MaterialTheme.typography.titleMedium)
        Text(tip.text, style = MaterialTheme.typography.bodyMedium)
      }
    }
  }
}
