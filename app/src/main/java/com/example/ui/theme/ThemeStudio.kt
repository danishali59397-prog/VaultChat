package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class VaultThemePreset(val id: String, val label: String, val description: String) {
  OBSIDIAN_GLASS("obsidian", "Obsidian Glass", "Smoked slate & luminous cyan"),
  MIDNIGHT_PURPLE("midnight", "Midnight Purple", "Deep indigo glass & soft violet"),
  NEON_CYBER("cyber", "Neon Cyber", "Carbon charcoal & electric teal"),
  AMOLED_BLACK("amoled", "AMOLED Black", "True #000000 battery-saving void"),
  EMERALD_MIDNIGHT("emerald_midnight", "Emerald Midnight", "Deep forest night & mint glow"),
  ROSE_VELVET("rose_velvet", "Rose Velvet", "Warm plum silk & blush rose"),
  CYBER_INDIGO("cyber_indigo", "Cyber Indigo", "Electric cobalt & neon slate");

  companion object {
    fun fromId(id: String?): VaultThemePreset =
      entries.firstOrNull { it.id == id } ?: OBSIDIAN_GLASS
  }
}

enum class BubbleAccentPreset(val id: String, val label: String, val color: Color, val outgoingTint: Color) {
  CYAN("cyan", "Cyan", Color(0xFF2EE6D6), Color(0xFF12323A)),
  EMERALD("emerald", "Emerald", Color(0xFF34D399), Color(0xFF11352B)),
  VIOLET("violet", "Violet", Color(0xFFA78BFA), Color(0xFF261C42)),
  AMBER("amber", "Amber", Color(0xFFF5B041), Color(0xFF362811)),
  ROSE("rose", "Rose", Color(0xFFFF6B8A), Color(0xFF3A1624));

  companion object {
    fun fromId(id: String?): BubbleAccentPreset =
      entries.firstOrNull { it.id == id } ?: CYAN
  }
}

@Immutable
data class VaultPalette(
  val themePreset: VaultThemePreset,
  val accentPreset: BubbleAccentPreset,
  val voidBg: Color,
  val baseBg: Color,
  val backdropTop: Color,
  val surface: Color,
  val surfaceElevated: Color,
  val glassBorder: Color,
  val accent: Color,
  val accentContainer: Color,
  val bubbleOutgoing: Color,
  val bubbleOutgoingBorder: Color,
  val bubbleIncoming: Color,
  val bubbleIncomingBorder: Color
)

fun resolveVaultPalette(
  theme: VaultThemePreset,
  bubbleAccent: BubbleAccentPreset
): VaultPalette {
  val accent = bubbleAccent.color
  val outBg = bubbleAccent.outgoingTint
  return when (theme) {
    VaultThemePreset.OBSIDIAN_GLASS -> VaultPalette(
      themePreset = theme,
      accentPreset = bubbleAccent,
      voidBg = ObsidianVoid,
      baseBg = ObsidianBase,
      backdropTop = Color(0xFF0A1019),
      surface = ObsidianSurface,
      surfaceElevated = ObsidianSurfaceElevated,
      glassBorder = ObsidianGlassBorder,
      accent = accent,
      accentContainer = accent.copy(alpha = 0.16f),
      bubbleOutgoing = outBg,
      bubbleOutgoingBorder = accent.copy(alpha = 0.38f),
      bubbleIncoming = BubbleIncoming,
      bubbleIncomingBorder = BubbleIncomingBorder
    )
    VaultThemePreset.MIDNIGHT_PURPLE -> VaultPalette(
      themePreset = theme,
      accentPreset = bubbleAccent,
      voidBg = Color(0xFF0A0614),
      baseBg = Color(0xFF100A20),
      backdropTop = Color(0xFF191033),
      surface = Color(0xFF150E2A),
      surfaceElevated = Color(0xFF1F163B),
      glassBorder = Color(0x30C4B5FD),
      accent = accent,
      accentContainer = accent.copy(alpha = 0.18f),
      bubbleOutgoing = outBg,
      bubbleOutgoingBorder = accent.copy(alpha = 0.44f),
      bubbleIncoming = Color(0xFF1B1333),
      bubbleIncomingBorder = Color(0x2EC4B5FD)
    )
    VaultThemePreset.NEON_CYBER -> VaultPalette(
      themePreset = theme,
      accentPreset = bubbleAccent,
      voidBg = Color(0xFF04090B),
      baseBg = Color(0xFF071115),
      backdropTop = Color(0xFF0A1E24),
      surface = Color(0xFF0B1920),
      surfaceElevated = Color(0xFF112630),
      glassBorder = Color(0x3B2EE6D6),
      accent = accent,
      accentContainer = accent.copy(alpha = 0.20f),
      bubbleOutgoing = outBg,
      bubbleOutgoingBorder = accent.copy(alpha = 0.58f),
      bubbleIncoming = Color(0xFF0E2029),
      bubbleIncomingBorder = Color(0x302EE6D6)
    )
    VaultThemePreset.AMOLED_BLACK -> VaultPalette(
      themePreset = theme,
      accentPreset = bubbleAccent,
      voidBg = Color(0xFF000000),
      baseBg = Color(0xFF000000),
      backdropTop = Color(0xFF030508),
      surface = Color(0xFF090B0E),
      surfaceElevated = Color(0xFF12151B),
      glassBorder = Color(0x22FFFFFF),
      accent = accent,
      accentContainer = accent.copy(alpha = 0.15f),
      bubbleOutgoing = outBg.copy(alpha = 0.85f),
      bubbleOutgoingBorder = accent.copy(alpha = 0.45f),
      bubbleIncoming = Color(0xFF0D1014),
      bubbleIncomingBorder = Color(0x20FFFFFF)
    )
    VaultThemePreset.EMERALD_MIDNIGHT -> VaultPalette(
      themePreset = theme,
      accentPreset = bubbleAccent,
      voidBg = Color(0xFF040C09),
      baseBg = Color(0xFF071410),
      backdropTop = Color(0xFF0D261D),
      surface = Color(0xFF0B1E18),
      surfaceElevated = Color(0xFF122C23),
      glassBorder = Color(0x3334D399),
      accent = accent,
      accentContainer = accent.copy(alpha = 0.18f),
      bubbleOutgoing = outBg,
      bubbleOutgoingBorder = accent.copy(alpha = 0.48f),
      bubbleIncoming = Color(0xFF10241D),
      bubbleIncomingBorder = Color(0x2E6EE7B7)
    )
    VaultThemePreset.ROSE_VELVET -> VaultPalette(
      themePreset = theme,
      accentPreset = bubbleAccent,
      voidBg = Color(0xFF12060D),
      baseBg = Color(0xFF190A13),
      backdropTop = Color(0xFF2B1121),
      surface = Color(0xFF220E1A),
      surfaceElevated = Color(0xFF2E1424),
      glassBorder = Color(0x33FB7185),
      accent = accent,
      accentContainer = accent.copy(alpha = 0.19f),
      bubbleOutgoing = outBg,
      bubbleOutgoingBorder = accent.copy(alpha = 0.48f),
      bubbleIncoming = Color(0xFF271320),
      bubbleIncomingBorder = Color(0x30FDA4AF)
    )
    VaultThemePreset.CYBER_INDIGO -> VaultPalette(
      themePreset = theme,
      accentPreset = bubbleAccent,
      voidBg = Color(0xFF050816),
      baseBg = Color(0xFF090E24),
      backdropTop = Color(0xFF141E48),
      surface = Color(0xFF0E1533),
      surfaceElevated = Color(0xFF17214C),
      glassBorder = Color(0x38818CF8),
      accent = accent,
      accentContainer = accent.copy(alpha = 0.20f),
      bubbleOutgoing = outBg,
      bubbleOutgoingBorder = accent.copy(alpha = 0.56f),
      bubbleIncoming = Color(0xFF141C3D),
      bubbleIncomingBorder = Color(0x33818CF8)
    )
  }
}

val LocalVaultPalette = staticCompositionLocalOf {
  resolveVaultPalette(VaultThemePreset.OBSIDIAN_GLASS, BubbleAccentPreset.CYAN)
}

object VaultTheme {
  val palette: VaultPalette
    @Composable get() = LocalVaultPalette.current
}
