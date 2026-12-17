package app.mydog.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.mydog.ui.theme.Apricot
import app.mydog.ui.theme.Forest
import app.mydog.ui.theme.ForestLight
import app.mydog.ui.theme.Muted
import app.mydog.ui.theme.StatusBad
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Hoe de getekende hond zich gedraagt. */
enum class DogMood {
  /** Rustig zitten, af en toe kwispelen en knipperen. */
  IDLE,
  /** Heel blij: snel kwispelen, tong uit, hartjes. */
  HAPPY,
  /** Wacht op eten: scheve kop, treurige ogen, lege bak. */
  HUNGRY,
  /** Slaapt met "Zzz". */
  SLEEPING,
}

private val Fur = Color(0.91f, 0.66f, 0.34f)
private val FurDark = Color(0.69f, 0.45f, 0.20f)
private val DogCream = Color(0.99f, 0.93f, 0.82f)
private val DogInk = Color(0.16f, 0.12f, 0.10f)
private val DogTongue = Color(0.95f, 0.45f, 0.50f)

private const val DESIGN_WIDTH = 200f
private const val DESIGN_HEIGHT = 180f
private const val BARK_SECONDS = 1.1
private const val FRAME_INTERVAL_NANOS = 1_000_000_000L / 30

private fun DogMood.description(): String =
  when (this) {
    DogMood.IDLE -> "Je hond zit rustig."
    DogMood.HAPPY -> "Je hond is blij en kwispelt."
    DogMood.HUNGRY -> "Je hond wacht op eten."
    DogMood.SLEEPING -> "Je hond slaapt."
  }

/** Een getekende, geanimeerde hond (alleen vormen, geen afbeeldingen). Tik erop voor een "Woef!". */
@Composable
fun AnimatedDog(mood: DogMood, modifier: Modifier = Modifier) {
  val textMeasurer = rememberTextMeasurer()
  val haptics = LocalHapticFeedback.current
  var time by remember { mutableDoubleStateOf(0.0) }
  var barkStart by remember { mutableDoubleStateOf(-1.0) }

  LaunchedEffect(Unit) {
    var origin = 0L
    var last = 0L
    while (true) {
      withFrameNanos { now ->
        if (origin == 0L) origin = now
        if (now - last >= FRAME_INTERVAL_NANOS) {
          last = now
          time = (now - origin) / 1_000_000_000.0
        }
      }
    }
  }

  Canvas(
    modifier =
      modifier
        .aspectRatio(DESIGN_WIDTH / DESIGN_HEIGHT)
        .semantics { contentDescription = mood.description() }
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClickLabel = "Tik voor een woef",
        ) {
          barkStart = time
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
  ) {
    val t = time
    val progress = if (barkStart >= 0) (t - barkStart) / BARK_SECONDS else 2.0
    val bark = if (progress in 0.0..1.0) progress else null
    val s = min(size.width / DESIGN_WIDTH, size.height / DESIGN_HEIGHT)
    translate((size.width - DESIGN_WIDTH * s) / 2, (size.height - DESIGN_HEIGHT * s) / 2) {
      scale(s, s, pivot = Offset.Zero) { drawDog(mood, t, bark, textMeasurer) }
    }
  }
}

private fun DrawScope.ellipse(cx: Float, cy: Float, w: Float, h: Float, color: Color) {
  drawOval(color, Offset(cx - w / 2, cy - h / 2), Size(w, h))
}

private fun DrawScope.capsule(cx: Float, cy: Float, w: Float, h: Float, color: Color) {
  drawRoundRect(color, Offset(cx - w / 2, cy - h / 2), Size(w, h), CornerRadius(min(w, h) / 2))
}

private fun DrawScope.drawDog(mood: DogMood, t: Double, bark: Double?, measurer: TextMeasurer) {
  val sleeping = mood == DogMood.SLEEPING
  val barking = bark != null
  val effective = if (barking) DogMood.HAPPY else mood

  // Kwispelen: snelheid en uitslag hangen af van de stemming.
  val wagSpeed: Double
  val wagAmount: Double
  when (effective) {
    DogMood.HAPPY -> { wagSpeed = 13.0; wagAmount = 32.0 }
    DogMood.IDLE -> { wagSpeed = 3.2; wagAmount = 8 + 12 * max(0.0, sin(t * 0.7)) }
    DogMood.HUNGRY -> { wagSpeed = 2.2; wagAmount = 7.0 }
    DogMood.SLEEPING -> { wagSpeed = 0.0; wagAmount = 0.0 }
  }
  val tailAngle = (sin(t * wagSpeed) * wagAmount).toFloat()

  // Ademhaling en huppeltje.
  val breathe = (sin(t * (if (sleeping) 1.6 else 2.4)) * (if (sleeping) 0.022 else 0.012)).toFloat()
  val hop = if (effective == DogMood.HAPPY) (-abs(sin(t * 6.5)) * 5).toFloat() else 0f
  val barkHop = bark?.let { (-sin(it * PI * 3) * 8).toFloat() } ?: 0f

  // Hoofd: scheef bij honger, naar beneden bij slapen.
  val headTilt =
    when (mood) {
      DogMood.HUNGRY -> (sin(t * 0.9) * 5 + 7).toFloat()
      DogMood.SLEEPING -> -9f
      else -> (sin(t * 0.6) * 2).toFloat()
    }
  val headDrop = if (sleeping) 20f else if (mood == DogMood.HUNGRY) 4f else 0f

  // Knipperen: elke ~4 seconden even dicht.
  val blink = (t % 4.2 < 0.14) && !sleeping
  val eyesClosed = sleeping || blink
  val happyEyes = effective == DogMood.HAPPY && !blink

  val earSway =
    if (effective == DogMood.HAPPY) (sin(t * wagSpeed + 1) * 6).toFloat() else (sin(t * 1.1) * 1.5).toFloat()
  val earDroop = if (mood == DogMood.HUNGRY) 10f else if (sleeping) 14f else 0f

  // Schaduw op de grond
  ellipse(100f, 168f, 112f, 14f, Color.Black.copy(alpha = 0.10f))

  if (mood == DogMood.HUNGRY && !barking) drawBowl()

  translate(top = hop + barkHop) {
    // Staart (achter het lijf, kwispelt vanaf de basis)
    rotate(40f + tailAngle, pivot = Offset(142f, 141f)) { capsule(142f, 112f, 15f, 58f, FurDark) }

    // Lijf
    scale(1 + breathe * 0.4f, 1 + breathe, pivot = Offset(100f, 170f)) {
      ellipse(100f, 128f, 90f, 84f, Fur)
    }
    ellipse(100f, 136f, 46f, 54f, DogCream)

    // Voorpoten
    drawPaw(80f, 156f)
    drawPaw(120f, 156f)

    translate(top = headDrop) {
      rotate(headTilt, pivot = Offset(100f, DESIGN_HEIGHT * 0.66f)) {
        drawHead(eyesClosed, happyEyes, earSway, earDroop, effective, t, bark)
      }
    }
  }

  if (sleeping) drawSleepingZs(t, measurer)
  if (effective == DogMood.HAPPY) drawHearts(t)
  if (bark != null) drawBubble(bark, measurer)
}

private fun DrawScope.drawPaw(cx: Float, cy: Float) {
  drawRoundRect(Fur, Offset(cx - 11f, cy - 20f), Size(22f, 40f), CornerRadius(10f))
  ellipse(cx, cy + 15f, 26f, 13f, DogCream)
}

private fun DrawScope.drawHead(
  eyesClosed: Boolean,
  happyEyes: Boolean,
  earSway: Float,
  earDroop: Float,
  mood: DogMood,
  t: Double,
  bark: Double?,
) {
  // Oren, zwaaien licht mee
  rotate(18f + earSway + earDroop, pivot = Offset(55f, 34f)) { ellipse(55f, 62f, 30f, 56f, FurDark) }
  rotate(-18f - earSway - earDroop, pivot = Offset(145f, 34f)) { ellipse(145f, 62f, 30f, 56f, FurDark) }

  ellipse(100f, 78f, 96f, 84f, Fur)

  // Bles en snuit
  capsule(100f, 54f, 18f, 40f, DogCream)
  ellipse(100f, 98f, 52f, 38f, DogCream)

  // Ogen
  drawEye(78f, 76f, eyesClosed, happyEyes, mood == DogMood.HUNGRY)
  drawEye(122f, 76f, eyesClosed, happyEyes, mood == DogMood.HUNGRY)

  // Wenkbrauwen bij honger (schuin omhoog: smekend)
  if (mood == DogMood.HUNGRY) {
    rotate(-18f, pivot = Offset(77f, 63f)) { capsule(77f, 63f, 14f, 4f, FurDark) }
    rotate(18f, pivot = Offset(123f, 63f)) { capsule(123f, 63f, 14f, 4f, FurDark) }
  }

  // Neus
  drawRoundRect(DogInk, Offset(91.5f, 83f), Size(17f, 12f), CornerRadius(6f))

  drawMouth(mood, t, bark)
}

private fun DrawScope.drawEye(x: Float, y: Float, closed: Boolean, happy: Boolean, sad: Boolean) {
  when {
    closed -> capsule(x, y, 13f, 3f, DogInk)
    happy ->
      // "^"-ogen
      drawArc(
        color = DogInk,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(x - 6.5f, y + 3f - 6.5f),
        size = Size(13f, 13f),
        style = Stroke(width = 3.2f, cap = StrokeCap.Round),
      )
    else -> {
      ellipse(x, y, 12f, if (sad) 15f else 13f, DogInk)
      drawCircle(Color.White, radius = 2.25f, center = Offset(x + 2f, y - 3f))
    }
  }
}

private fun DrawScope.drawMouth(mood: DogMood, t: Double, bark: Double?) {
  val open = if (bark != null) 14f else if (mood == DogMood.HAPPY) (7 + 3 * sin(t * 9)).toFloat() else 0f
  val line = Stroke(width = 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)

  // Streepje onder de neus en lachje
  drawLine(DogInk, Offset(100f, 95f), Offset(100f, 102f), strokeWidth = 2.2f, cap = StrokeCap.Round)

  when (mood) {
    DogMood.SLEEPING ->
      drawPath(
        Path().apply {
          moveTo(90f, 104f)
          quadraticTo(100f, 108f, 110f, 104f)
        },
        DogInk,
        style = line,
      )
    DogMood.HUNGRY ->
      drawPath(
        Path().apply {
          moveTo(91f, 108f)
          quadraticTo(100f, 102f, 109f, 108f)
        },
        DogInk,
        style = line,
      )
    else -> {
      drawPath(
        Path().apply {
          moveTo(89f, 102f)
          quadraticTo(94f, 110f, 100f, 102f)
          quadraticTo(106f, 110f, 111f, 102f)
        },
        DogInk,
        style = line,
      )
      if (open > 0) capsule(100f, 106f + open / 2, 15f, open, DogTongue)
    }
  }
}

private fun DrawScope.drawBowl() {
  // Schaal 0,82 rond het midden van het canvas, daarna 66 naar links.
  translate(-66f, 4f) {
    scale(0.82f, 0.82f, pivot = Offset(100f, 90f)) {
      ellipse(100f, 174f, 66f, 12f, DogInk.copy(alpha = 0.16f))
      val body =
        Path().apply {
          addRoundRect(
            RoundRect(
              left = 69f,
              top = 150f,
              right = 131f,
              bottom = 174f,
              topLeftCornerRadius = CornerRadius.Zero,
              topRightCornerRadius = CornerRadius.Zero,
              bottomRightCornerRadius = CornerRadius(22f),
              bottomLeftCornerRadius = CornerRadius(22f),
            )
          )
        }
      drawPath(body, Forest)
      capsule(100f, 150f, 66f, 7f, Forest.copy(alpha = 0.7f))
    }
  }
}

private fun DrawScope.drawSleepingZs(t: Double, measurer: TextMeasurer) {
  for (index in 0 until 3) {
    val phase = (t * 0.45 + index / 3.0) % 1.0
    val layout =
      measurer.measure(
        "z",
        TextStyle(fontSize = (16f + index * 5f).toSp(), fontWeight = FontWeight.Bold),
      )
    val x = 150f + (phase * 20).toFloat() + sin(phase * 6).toFloat() * 3
    val y = 52f - (phase * 44).toFloat()
    drawText(
      layout,
      color = Muted.copy(alpha = (1 - phase).toFloat()),
      topLeft = Offset(x - layout.size.width / 2f, y - layout.size.height / 2f),
    )
  }
}

private fun DrawScope.drawHearts(t: Double) {
  for (index in 0 until 3) {
    val phase = (t * 0.7 + index / 3.0) % 1.0
    val size = 12f + (index % 2) * 4f
    val cx = 18f + index * 11f + sin(phase * 7 + index).toFloat() * 5
    val cy = 56f - (phase * 46).toFloat()
    val w = size * 1.1f
    val h = size
    val heart =
      Path().apply {
        moveTo(0.5f, 0.95f)
        cubicTo(-0.1f, 0.55f, 0.1f, -0.1f, 0.5f, 0.25f)
        cubicTo(0.9f, -0.1f, 1.1f, 0.55f, 0.5f, 0.95f)
        close()
      }
    withTransform({
      translate(cx - w / 2, cy - h / 2)
      scale(w, h, pivot = Offset.Zero)
    }) {
      drawPath(heart, StatusBad.copy(alpha = (1 - phase).toFloat()))
    }
  }
}

private fun DrawScope.drawBubble(progress: Double, measurer: TextMeasurer) {
  val layout =
    measurer.measure(
      "Woef!",
      TextStyle(fontSize = 15f.toSp(), fontWeight = FontWeight.Black),
    )
  val w = layout.size.width + 20f
  val h = layout.size.height + 10f
  val alpha = (if (progress > 0.8) (1 - progress) * 5 else 1.0).toFloat().coerceIn(0f, 1f)
  val bubbleScale = (0.6 + min(progress * 6, 1.0) * 0.4).toFloat()
  val center = Offset(158f, 36f)
  scale(bubbleScale, bubbleScale, pivot = center) {
    val topLeft = Offset(center.x - w / 2, center.y - h / 2)
    drawRoundRect(
      Color.Black.copy(alpha = 0.12f * alpha),
      topLeft + Offset(0f, 2f),
      Size(w, h),
      CornerRadius(h / 2),
    )
    drawRoundRect(Color.White.copy(alpha = alpha), topLeft, Size(w, h), CornerRadius(h / 2))
    drawText(layout, color = DogInk, topLeft = topLeft + Offset(10f, 5f), alpha = alpha)
  }
}

/** De hond op een zachte achtergrond, voor bovenaan het Vandaag-scherm. */
@Composable
fun DogScene(mood: DogMood, modifier: Modifier = Modifier) {
  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .height(190.dp)
        .clip(RoundedCornerShape(28.dp))
        .background(Brush.verticalGradient(listOf(ForestLight, ForestLight.copy(alpha = 0.55f))))
  ) {
    Crossfade(
      targetState = mood,
      animationSpec = tween(400),
      modifier = Modifier.fillMaxSize(),
      label = "dogMood",
    ) { current ->
      Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.align(Alignment.TopStart).padding(18.dp).size(28.dp)) {
          if (current == DogMood.SLEEPING) drawMoon() else drawSun()
        }
        AnimatedDog(current, Modifier.align(Alignment.BottomCenter).height(180.dp))
      }
    }
  }
}

private fun DrawScope.drawSun() {
  val c = Offset(size.width / 2, size.height / 2)
  val unit = size.minDimension / 28f
  drawCircle(Apricot, radius = 7f * unit, center = c)
  for (i in 0 until 8) {
    val a = i * PI / 4
    val dir = Offset(cos(a).toFloat(), sin(a).toFloat())
    drawLine(
      Apricot,
      c + dir * (10f * unit),
      c + dir * (13.5f * unit),
      strokeWidth = 2.6f * unit,
      cap = StrokeCap.Round,
    )
  }
}

private fun DrawScope.drawMoon() {
  val unit = size.minDimension / 28f
  val c = Offset(size.width / 2 - 2f * unit, size.height / 2 + 1f * unit)
  val moon =
    Path.combine(
      PathOperation.Difference,
      Path().apply { addOval(Rect(c, 11f * unit)) },
      Path().apply { addOval(Rect(c + Offset(6f * unit, -4f * unit), 10f * unit)) },
    )
  drawPath(moon, Apricot)
  drawCircle(Apricot, radius = 1.6f * unit, center = Offset(size.width - 5f * unit, 6f * unit))
  drawCircle(Apricot, radius = 1.1f * unit, center = Offset(size.width - 2.5f * unit, 14f * unit))
}

@Preview(showBackground = true)
@Composable
private fun DogIdlePreview() {
  DogScene(DogMood.IDLE, Modifier.padding(16.dp))
}

@Preview(showBackground = true)
@Composable
private fun DogHappyPreview() {
  DogScene(DogMood.HAPPY, Modifier.padding(16.dp))
}

@Preview(showBackground = true)
@Composable
private fun DogHungryPreview() {
  DogScene(DogMood.HUNGRY, Modifier.padding(16.dp))
}

@Preview(showBackground = true)
@Composable
private fun DogSleepingPreview() {
  DogScene(DogMood.SLEEPING, Modifier.padding(16.dp))
}
