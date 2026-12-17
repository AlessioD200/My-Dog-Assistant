package app.mydog.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mydog.model.LiveBanner
import app.mydog.ui.theme.Apricot
import app.mydog.ui.theme.Forest
import app.mydog.ui.theme.Ink
import app.mydog.ui.theme.Muted
import app.mydog.ui.theme.StatusHealthy
import app.mydog.ui.theme.StatusModerate

/** Een melding die bovenaan verschijnt met een springend icoontje en lopende pootjes. */
@Composable
fun LiveBannerView(banner: LiveBanner, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
  val (tint, icon) =
    when (banner.style) {
      LiveBanner.Style.OUTSIDE -> StatusHealthy to "🚶"
      LiveBanner.Style.FOOD -> Apricot to "🍖"
      LiveBanner.Style.WATER -> Forest to "💧"
      LiveBanner.Style.REFUSED -> StatusModerate to "⚠️"
    }
  val bounce = rememberInfiniteTransition(label = "bounce")
  val lift by
    bounce.animateFloat(
      0f,
      -6f,
      infiniteRepeatable(tween(450), RepeatMode.Reverse),
      label = "lift",
    )
  val shape = RoundedCornerShape(22.dp)
  Row(
    modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp)
      .shadow(12.dp, shape)
      .background(MaterialTheme.colorScheme.surface, shape)
      .border(1.5.dp, tint.copy(alpha = 0.35f), shape)
      .clickable(onClick = onDismiss)
      .padding(14.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      Modifier.size(42.dp).background(tint, CircleShape).padding(top = 0.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(icon, fontSize = 20.sp, modifier = Modifier.padding(bottom = (-lift).dp / 2))
    }
    Column(Modifier.weight(1f).padding(start = 12.dp)) {
      Text(banner.title, fontWeight = FontWeight.SemiBold, color = Ink, style = MaterialTheme.typography.bodyMedium)
      banner.detail?.let { Text(it, color = Muted, style = MaterialTheme.typography.bodySmall) }
      if (banner.style == LiveBanner.Style.OUTSIDE) PawTrail(tint)
    }
  }
}

/** Vijf pootafdrukken die één voor één oplichten, alsof de hond voorbijloopt. */
@Composable
private fun PawTrail(tint: androidx.compose.ui.graphics.Color) {
  val transition = rememberInfiniteTransition(label = "paws")
  val t by
    transition.animateFloat(0f, 2.2f, infiniteRepeatable(tween(1600), RepeatMode.Restart), label = "t")
  Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    repeat(5) { index ->
      val phase = t - index * 0.22f
      val alpha = if (phase < 0f) 0f else (1f - kotlin.math.abs(phase - 0.5f) * 1.6f).coerceIn(0f, 1f)
      Text(
        "🐾",
        fontSize = 11.sp,
        modifier = Modifier.alpha(alpha).scale(1f).padding(top = if (index % 2 == 0) 0.dp else 3.dp),
      )
    }
  }
}
