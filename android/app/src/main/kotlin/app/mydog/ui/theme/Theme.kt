package app.mydog.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val colors =
  lightColorScheme(
    primary = Forest,
    onPrimary = CardWhite,
    primaryContainer = ForestLight,
    onPrimaryContainer = Forest,
    secondary = Apricot,
    onSecondary = CardWhite,
    secondaryContainer = ApricotLight,
    onSecondaryContainer = Ink,
    background = Cream,
    onBackground = Ink,
    surface = Cream,
    onSurface = Ink,
    surfaceContainer = CardWhite,
    surfaceContainerLow = CardWhite,
    surfaceContainerHigh = CardWhite,
    onSurfaceVariant = Muted,
    error = StatusBad,
  )

private val shapes =
  Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
  )

@Composable
fun MyDogTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = colors,
    typography = MyDogTypography,
    shapes = shapes,
    content = content,
  )
}
