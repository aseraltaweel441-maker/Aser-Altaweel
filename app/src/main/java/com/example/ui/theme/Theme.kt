package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val FrontlineColorScheme = darkColorScheme(
  primary = BrassAmber,
  onPrimary = SlateCharcoal,
  primaryContainer = BrassAmberDark,
  onPrimaryContainer = WarmSand,
  secondary = OliveDrab,
  onSecondary = WarmSand,
  secondaryContainer = OliveDrabDark,
  onSecondaryContainer = WarmSand,
  tertiary = AlliedBlue,
  onTertiary = WarmSand,
  background = SlateCharcoal,
  onBackground = WarmSand,
  surface = SlateSurface,
  onSurface = WarmSand,
  surfaceVariant = SlateSurfaceElevated,
  onSurfaceVariant = MutedKhaki,
  outline = BorderOlive,
  error = AxisCrimson,
  onError = WarmSand
)

private val FrontlineShapes = Shapes(
  small = RoundedCornerShape(6.dp),
  medium = RoundedCornerShape(10.dp),
  large = RoundedCornerShape(14.dp)
)

@Composable
fun FrontlineTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = FrontlineColorScheme,
    typography = Typography,
    shapes = FrontlineShapes,
    content = content
  )
}
