package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.perf.LocalDevicePerf
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.VaultIndigoTint
import com.example.ui.theme.VaultSlateBlue
import com.example.ui.theme.VaultTheme

/**
 * Shared dynamic Theme Studio container surface.
 * On low-RAM (<4GB) phones, switches to a single-pass flat surface to avoid shader overdraw
 * while preserving crisp borders and smooth scrolling.
 */
@Composable
fun ObsidianGlassCard(
  modifier: Modifier = Modifier,
  shape: Shape = RoundedCornerShape(20.dp),
  accentBorder: Color = VaultTheme.palette.glassBorder,
  topTint: Color = VaultTheme.palette.surfaceElevated.copy(alpha = 0.88f),
  bottomTint: Color = VaultTheme.palette.surface.copy(alpha = 0.92f),
  content: @Composable BoxScope.() -> Unit
) {
  val perf = LocalDevicePerf.current
  val bgModifier = if (perf.enableRichShadowsAndGradients) {
    val brush = remember(topTint, bottomTint) {
      Brush.verticalGradient(colors = listOf(topTint, bottomTint))
    }
    Modifier.background(brush = brush)
  } else {
    Modifier.background(color = bottomTint)
  }
  Box(
    modifier = modifier
      .clip(shape)
      .then(bgModifier)
      .border(BorderStroke(1.dp, accentBorder), shape = shape),
    content = content
  )
}

/**
 * Dynamic atmospheric backdrop synchronized with Theme Studio presets.
 */
@Composable
fun ObsidianBackdrop(
  modifier: Modifier = Modifier,
  content: @Composable BoxScope.() -> Unit
) {
  val palette = VaultTheme.palette
  val perf = LocalDevicePerf.current
  val bgModifier = if (perf.enableRichShadowsAndGradients) {
    val brush = remember(palette.backdropTop, palette.baseBg, palette.voidBg) {
      Brush.verticalGradient(
        colors = listOf(palette.backdropTop, palette.baseBg, palette.voidBg)
      )
    }
    Modifier.background(brush = brush)
  } else {
    Modifier.background(color = palette.voidBg)
  }
  Box(modifier = modifier.then(bgModifier), content = content)
}

/**
 * Compact monospaced status chip for hardware/transport indicators.
 */
@Composable
fun VaultBadge(
  label: String,
  modifier: Modifier = Modifier,
  icon: ImageVector? = null,
  tint: Color = VaultTheme.palette.accent,
  containerColor: Color = tint.copy(alpha = 0.12f)
) {
  Surface(
    modifier = modifier,
    shape = CircleShape,
    color = containerColor,
    border = BorderStroke(0.75.dp, tint.copy(alpha = 0.35f))
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      if (icon != null) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = tint,
          modifier = Modifier.size(12.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
      }
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(
          fontFamily = JetBrainsMonoFamily,
          fontWeight = FontWeight.SemiBold
        ),
        color = tint
      )
    }
  }
}

/**
 * Deterministic cryptographic monogram avatar derived from a peer's Vault ID.
 */
@Composable
fun VaultAvatar(
  alias: String,
  vaultId: String,
  modifier: Modifier = Modifier,
  size: Dp = 46.dp
) {
  val accent = VaultTheme.palette.accent
  val hash = vaultId.hashCode()
  val palette = listOf(
    Pair(Color(0xFF10363C), accent),
    Pair(Color(0xFF172742), VaultSlateBlue),
    Pair(Color(0xFF1B332E), Color(0xFF34D399)),
    Pair(Color(0xFF28223D), Color(0xFFA78BFA)),
    Pair(Color(0xFF2E261B), Color(0xFFF5B041))
  )
  val index = ((hash % palette.size) + palette.size) % palette.size
  val (bg, fg) = palette[index]
  val initials = alias
    .trim()
    .split(" ")
    .filter { it.isNotBlank() }
    .take(2)
    .joinToString("") { it.first().uppercaseChar().toString() }
    .ifEmpty { vaultId.removePrefix("VC-").take(2) }

  Box(
    modifier = modifier
      .size(size)
      .clip(CircleShape)
      .background(
        Brush.linearGradient(
          colors = listOf(bg, VaultIndigoTint.copy(alpha = 0.7f))
        )
      )
      .border(1.dp, fg.copy(alpha = 0.4f), CircleShape),
    contentAlignment = Alignment.Center
  ) {
    Text(
      text = initials,
      style = MaterialTheme.typography.titleSmall.copy(
        fontFamily = JetBrainsMonoFamily,
        fontWeight = FontWeight.Bold
      ),
      color = fg
    )
  }
}
