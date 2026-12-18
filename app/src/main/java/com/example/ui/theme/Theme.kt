package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val ChatgramDarkColorScheme =
  darkColorScheme(
    primary = Amethyst500,
    onPrimary = Color.White,
    primaryContainer = Amethyst900,
    onPrimaryContainer = Amethyst300,
    secondary = Amethyst400,
    onSecondary = Color.White,
    secondaryContainer = Obsidian700,
    onSecondaryContainer = TextPrimary,
    tertiary = EmeraldOnline,
    onTertiary = Color.Black,
    background = Obsidian950,
    onBackground = TextPrimary,
    surface = Obsidian900,
    onSurface = TextPrimary,
    surfaceVariant = Obsidian800,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = Obsidian950,
    surfaceContainerLow = Obsidian900,
    surfaceContainer = Obsidian850,
    surfaceContainerHigh = Obsidian800,
    surfaceContainerHighest = Obsidian700,
    outline = ObsidianOutline,
    outlineVariant = Obsidian700,
    error = RoseAlert,
    onError = Color.White,
  )

private val ChatgramShapes =
  Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
  )

@Composable
fun ChatgramTheme(content: @Composable () -> Unit) {
  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as? Activity)?.window
      if (window != null) {
        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
        WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = false
      }
    }
  }

  MaterialTheme(
    colorScheme = ChatgramDarkColorScheme,
    typography = ChatgramTypography,
    shapes = ChatgramShapes,
    content = content,
  )
}
