package app.mydog.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Ronde score-indicator (0-100) met een zachte animatie. */
@Composable
fun ScoreRing(
  score: Int,
  color: Color,
  modifier: Modifier = Modifier,
  size: Dp = 96.dp,
  stroke: Dp = 10.dp,
  caption: String? = null,
  trackColor: Color = color.copy(alpha = 0.18f),
  textColor: Color = MaterialTheme.colorScheme.onSurface,
) {
  val progress by animateFloatAsState(score.coerceIn(0, 100) / 100f, tween(900), label = "score")
  Box(modifier.size(size), contentAlignment = Alignment.Center) {
    Canvas(Modifier.size(size)) {
      val style = Stroke(width = stroke.toPx(), cap = StrokeCap.Round)
      drawArc(trackColor, startAngle = -90f, sweepAngle = 360f, useCenter = false, style = style)
      drawArc(
        color,
        startAngle = -90f,
        sweepAngle = 360f * progress,
        useCenter = false,
        style = style,
      )
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        "$score",
        color = textColor,
        fontSize = (size.value / 3.4f).sp,
        fontWeight = FontWeight.Bold,
      )
      if (caption != null) {
        Text(
          caption,
          color = textColor.copy(alpha = 0.7f),
          style = MaterialTheme.typography.labelMedium,
        )
      }
    }
  }
}
