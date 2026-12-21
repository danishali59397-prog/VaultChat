package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.VaultCyan
import java.security.MessageDigest

/**
 * Deterministic offline QR-matrix preview rendered strictly from the user's cryptographic
 * Vault ID & Keystore fingerprint (zero external network calls).
 */
@Composable
fun VaultQrPreview(
  payload: String,
  modifier: Modifier = Modifier,
  moduleColor: Color = Color(0xFFEAF0F7),
  accentColor: Color = VaultCyan
) {
  val gridSize = 21
  val matrix = remember(payload) { buildDeterministicMatrix(payload, gridSize) }

  Box(
    modifier = modifier
      .clip(RoundedCornerShape(20.dp))
      .background(Color(0xFF0A0F17))
      .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
      .padding(16.dp)
  ) {
    Canvas(modifier = Modifier.matchParentSize()) {
      val cellW = size.width / gridSize
      val cellH = size.height / gridSize
      val gap = cellW * 0.14f

      for (r in 0 until gridSize) {
        for (c in 0 until gridSize) {
          if (matrix[r][c]) {
            val isFinder = (r < 7 && c < 7) || (r < 7 && c >= gridSize - 7) || (r >= gridSize - 7 && c < 7)
            val isCenterCore = r in 9..11 && c in 9..11
            val color = when {
              isFinder && ((r in 2..4 && c in 2..4) ||
                (r in 2..4 && c in (gridSize - 5)..(gridSize - 3)) ||
                (r in (gridSize - 5)..(gridSize - 3) && c in 2..4)) -> accentColor
              isCenterCore -> accentColor
              else -> moduleColor
            }
            drawRoundRect(
              color = color,
              topLeft = Offset(c * cellW + gap / 2f, r * cellH + gap / 2f),
              size = Size(cellW - gap, cellH - gap),
              cornerRadius = CornerRadius(cellW * 0.22f, cellH * 0.22f)
            )
          }
        }
      }

      // Subtle center obsidian emblem cutout
      val coreSize = cellW * 3.2f
      val coreOffset = Offset((size.width - coreSize) / 2f, (size.height - coreSize) / 2f)
      drawRoundRect(
        color = ObsidianVoid,
        topLeft = coreOffset,
        size = Size(coreSize, coreSize),
        cornerRadius = CornerRadius(cellW * 0.6f, cellH * 0.6f)
      )
      drawRoundRect(
        color = accentColor,
        topLeft = Offset(coreOffset.x + cellW * 0.85f, coreOffset.y + cellH * 0.85f),
        size = Size(coreSize - cellW * 1.7f, coreSize - cellH * 1.7f),
        cornerRadius = CornerRadius(cellW * 0.35f, cellH * 0.35f)
      )
    }
  }
}

private fun buildDeterministicMatrix(payload: String, size: Int): Array<BooleanArray> {
  val matrix = Array(size) { BooleanArray(size) }
  val hash = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray())

  fun drawFinder(row: Int, col: Int) {
    for (dr in 0..6) {
      for (dc in 0..6) {
        val onBorder = dr == 0 || dr == 6 || dc == 0 || dc == 6
        val inCore = dr in 2..4 && dc in 2..4
        matrix[row + dr][col + dc] = onBorder || inCore
      }
    }
  }

  drawFinder(0, 0)
  drawFinder(0, size - 7)
  drawFinder(size - 7, 0)

  var bitIndex = 0
  for (r in 0 until size) {
    for (c in 0 until size) {
      val reserved = (r < 8 && c < 8) || (r < 8 && c >= size - 8) || (r >= size - 8 && c < 8)
      if (!reserved) {
        val byteVal = hash[(bitIndex / 8) % hash.size].toInt() and 0xFF
        val mix = ((byteVal shr (bitIndex % 8)) xor (r * 7 + c * 13)) and 1
        matrix[r][c] = mix == 1
        bitIndex++
      }
    }
  }
  return matrix
}
