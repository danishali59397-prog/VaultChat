package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.core.perf.DevicePerfProfile
import com.example.core.perf.LocalDevicePerf

private val ColorOutlineSubtle = Color(0x1AA7C2E0)

val VaultShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(22.dp),
  extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun VaultChatTheme(
  themePreset: VaultThemePreset = VaultThemePreset.OBSIDIAN_GLASS,
  bubbleAccent: BubbleAccentPreset = BubbleAccentPreset.CYAN,
  content: @Composable () -> Unit
) {
  val context = LocalContext.current
  val devicePerf = remember(context) { DevicePerfProfile.detect(context) }
  val palette = remember(themePreset, bubbleAccent) {
    resolveVaultPalette(themePreset, bubbleAccent)
  }
  val colorScheme = remember(palette) {
    darkColorScheme(
      primary = palette.accent,
      onPrimary = ObsidianVoid,
      primaryContainer = palette.accentContainer,
      onPrimaryContainer = palette.accent,
      secondary = VaultSlateBlue,
      onSecondary = ObsidianVoid,
      secondaryContainer = VaultIndigoTint,
      onSecondaryContainer = TextPrimary,
      tertiary = VaultEmerald,
      onTertiary = ObsidianVoid,
      background = palette.voidBg,
      onBackground = TextPrimary,
      surface = palette.baseBg,
      onSurface = TextPrimary,
      surfaceVariant = palette.surfaceElevated,
      onSurfaceVariant = TextSecondary,
      surfaceContainerLowest = palette.voidBg,
      surfaceContainerLow = palette.baseBg,
      surfaceContainer = palette.surface,
      surfaceContainerHigh = palette.surfaceElevated,
      surfaceContainerHighest = ObsidianSurfaceHigh,
      outline = palette.glassBorder,
      outlineVariant = ColorOutlineSubtle,
      error = VaultCrimson,
      onError = ObsidianVoid,
      errorContainer = VaultCrimsonContainer,
      onErrorContainer = VaultCrimson
    )
  }

  CompositionLocalProvider(
    LocalVaultPalette provides palette,
    LocalDevicePerf provides devicePerf
  ) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = VaultTypography,
      shapes = VaultShapes,
      content = content
    )
  }
}
