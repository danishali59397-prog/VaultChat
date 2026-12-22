package com.example.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.example.domain.model.ChatBubbleStyle
import com.example.domain.model.ChatWallpaperPreset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val sceneStars by lazy {
  val rng = Random(404)
  List(44) { i ->
    Triple(rng.nextFloat(), rng.nextFloat() * 0.68f, (if (i % 9 == 0) 2.2f else 0.9f + rng.nextFloat() * 1.4f)) to
      (0.32f + rng.nextFloat() * 0.62f)
  }
}

private val sceneRaindrops by lazy {
  val rng = Random(909)
  List(32) {
    Triple(rng.nextFloat(), rng.nextFloat(), 0.035f + rng.nextFloat() * 0.055f) to (0.08f + rng.nextFloat() * 0.14f)
  }
}

private val sceneSkylineBack by lazy {
  val rng = Random(202)
  buildList {
    var x = 0f
    while (x < 1.05f) {
      val bw = 0.055f + rng.nextFloat() * 0.065f
      val bh = 0.14f + rng.nextFloat() * 0.22f
      add(Triple(x, bw, bh))
      x += bw * 0.92f
    }
  }
}

private val sceneSkylineFront by lazy {
  val rng = Random(303)
  buildList {
    var x = -0.02f
    while (x < 1.04f) {
      val bw = 0.065f + rng.nextFloat() * 0.075f
      val bh = 0.09f + rng.nextFloat() * 0.19f
      add(Triple(x, bw, bh))
      x += bw + 0.008f
    }
  }
}

private val sceneDoodles by lazy {
  val rng = Random(515)
  List(26) { idx ->
    val col = idx % 5
    val row = idx / 5
    val nx = ((col + if (row % 2 == 1) 0.54f else 0.16f) / 5f + (rng.nextFloat() - 0.5f) * 0.05f).coerceIn(0.06f, 0.94f)
    val ny = ((row + 0.36f) / 6f + (rng.nextFloat() - 0.5f) * 0.04f).coerceIn(0.05f, 0.95f)
    val rot = (rng.nextFloat() - 0.5f) * 34f
    Triple(nx, ny, 10f + rng.nextFloat() * 5.5f) to (idx % 6 to rot)
  }
}

private val scenePastelHearts by lazy {
  val rng = Random(707)
  List(22) { idx ->
    Triple(rng.nextFloat() * 0.9f + 0.05f, rng.nextFloat() * 0.9f + 0.05f, 10f + rng.nextFloat() * 14f) to
      ((idx % 3) to ((rng.nextFloat() - 0.5f) * 28f))
  }
}

private val uiStitchDashEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f), 0f)

/**
 * Pure Jetpack Compose Vector/Canvas illustrated scene wallpapers.
 * Static seeded geometry, Path, and Brush objects are cached per size/preset via [drawWithCache]
 * so scrolling and redraws stay allocation-free at 60fps on 4GB RAM devices.
 */
@Composable
fun ChatWallpaperSceneCanvas(
  preset: ChatWallpaperPreset,
  accentColor: Color,
  modifier: Modifier = Modifier,
  isThumbnail: Boolean = false
) {
  Spacer(
    modifier = modifier
      .fillMaxSize()
      .drawWithCache {
        val reusablePath = Path()
        val w = size.width
        val h = size.height
        val bgBrush = when (preset) {
          ChatWallpaperPreset.MOONLIT_NIGHT -> Brush.verticalGradient(
            listOf(Color(0xFF060B1E), Color(0xFF0F1B3D), Color(0xFF1A2854), Color(0xFF101830))
          )
          ChatWallpaperPreset.FLORAL_BOTANICAL -> Brush.verticalGradient(
            listOf(Color(0xFF0B1412), Color(0xFF101C18), Color(0xFF131D1B), Color(0xFF0A100F))
          )
          ChatWallpaperPreset.RAINY_NEON_CITY -> Brush.verticalGradient(
            listOf(Color(0xFF070917), Color(0xFF10132A), Color(0xFF1D1536), Color(0xFF0B1020))
          )
          ChatWallpaperPreset.CUTE_DOODLE_ART -> Brush.verticalGradient(
            listOf(Color(0xFF141826), Color(0xFF1C2135), Color(0xFF151929))
          )
          ChatWallpaperPreset.GOLDEN_DESERT_DUSK -> Brush.verticalGradient(
            listOf(Color(0xFF1A0D2E), Color(0xFF4A1D3D), Color(0xFF9A3448), Color(0xFFD97706), Color(0xFFF59E0B))
          )
          ChatWallpaperPreset.AURORA_GLASS -> Brush.verticalGradient(
            listOf(Color(0xFF040D1A), Color(0xFF071C2B), Color(0xFF09232F), Color(0xFF050B14))
          )
          ChatWallpaperPreset.OBSIDIAN_SLATE -> Brush.verticalGradient(
            listOf(Color(0xFF0A0D12), Color(0xFF121822), Color(0xFF0B0F16))
          )
          ChatWallpaperPreset.CUTE_PASTEL_HEARTS -> Brush.verticalGradient(
            listOf(Color(0xFF1C0E1E), Color(0xFF28142B), Color(0xFF160B18))
          )
          ChatWallpaperPreset.CYBER_NEON -> Brush.verticalGradient(
            listOf(Color(0xFF040714), Color(0xFF0F0D2E), Color(0xFF1F1240), Color(0xFF070B1A))
          )
          ChatWallpaperPreset.SUNSET_CORAL -> Brush.verticalGradient(
            listOf(Color(0xFF1A0F24), Color(0xFF3E1834), Color(0xFF812844), Color(0xFFD96459), Color(0xFF281223))
          )
          ChatWallpaperPreset.GALLERY_PHOTO -> null
        }
        val scale = if (isThumbnail) 0.45f else (w.coerceAtLeast(360f) / 360f).coerceIn(0.85f, 1.5f)
        val moonCenter = Offset(w * 0.74f, h * 0.21f)
        val moonR = (if (isThumbnail) 16f else 28f) * scale
        val glowBrushA = when (preset) {
          ChatWallpaperPreset.MOONLIT_NIGHT -> Brush.radialGradient(
            listOf(Color(0xFFFEF3C7).copy(alpha = 0.28f), Color(0xFF93C5FD).copy(alpha = 0.14f), Color.Transparent),
            center = moonCenter,
            radius = moonR * 4.4f
          )
          ChatWallpaperPreset.FLORAL_BOTANICAL -> Brush.radialGradient(
            listOf(Color(0xFFF9A8D4).copy(alpha = 0.11f), Color.Transparent),
            center = Offset(w * 0.08f, h * 0.12f),
            radius = (w * 0.55f).coerceAtLeast(1f)
          )
          ChatWallpaperPreset.RAINY_NEON_CITY -> Brush.radialGradient(
            listOf(Color(0xFF22D3EE).copy(alpha = 0.22f), Color.Transparent),
            center = Offset(w * 0.22f, h * 0.72f),
            radius = (w * 0.6f).coerceAtLeast(1f)
          )
          ChatWallpaperPreset.CUTE_DOODLE_ART -> Brush.radialGradient(
            listOf(Color(0xFFF472B6).copy(alpha = 0.09f), Color.Transparent),
            center = Offset(w * 0.2f, h * 0.22f),
            radius = (w * 0.62f).coerceAtLeast(1f)
          )
          ChatWallpaperPreset.OBSIDIAN_SLATE -> Brush.radialGradient(
            listOf(accentColor.copy(alpha = 0.09f), Color.Transparent),
            center = Offset(w * 0.78f, h * 0.18f),
            radius = (w * 0.68f).coerceAtLeast(1f)
          )
          ChatWallpaperPreset.CUTE_PASTEL_HEARTS -> Brush.radialGradient(
            listOf(Color(0xFFF472B6).copy(alpha = 0.16f), Color.Transparent),
            center = Offset(w * 0.78f, h * 0.25f),
            radius = (w * 0.65f).coerceAtLeast(1f)
          )
          ChatWallpaperPreset.CYBER_NEON -> Brush.radialGradient(
            listOf(Color(0xFFEC4899).copy(alpha = 0.24f), accentColor.copy(alpha = 0.14f), Color.Transparent),
            center = Offset(w * 0.5f, h * 0.62f),
            radius = (w * 0.65f).coerceAtLeast(1f)
          )
          else -> null
        }
        onDrawBehind {
          if (bgBrush != null) {
            drawRect(brush = bgBrush)
          }
          if (glowBrushA != null) {
            when (preset) {
              ChatWallpaperPreset.MOONLIT_NIGHT -> drawCircle(brush = glowBrushA, center = moonCenter, radius = moonR * 4.4f)
              ChatWallpaperPreset.FLORAL_BOTANICAL -> drawCircle(brush = glowBrushA, center = Offset(w * 0.08f, h * 0.12f), radius = w * 0.55f)
              ChatWallpaperPreset.RAINY_NEON_CITY -> drawCircle(brush = glowBrushA, center = Offset(w * 0.22f, h * 0.72f), radius = w * 0.6f)
              ChatWallpaperPreset.CUTE_DOODLE_ART -> drawCircle(brush = glowBrushA, center = Offset(w * 0.2f, h * 0.22f), radius = w * 0.62f)
              ChatWallpaperPreset.OBSIDIAN_SLATE -> drawCircle(brush = glowBrushA, center = Offset(w * 0.78f, h * 0.18f), radius = w * 0.68f)
              ChatWallpaperPreset.CUTE_PASTEL_HEARTS -> drawCircle(brush = glowBrushA, center = Offset(w * 0.78f, h * 0.25f), radius = w * 0.65f)
              ChatWallpaperPreset.CYBER_NEON -> drawCircle(brush = glowBrushA, center = Offset(w * 0.5f, h * 0.62f), radius = w * 0.65f)
              else -> Unit
            }
          }
          when (preset) {
            ChatWallpaperPreset.MOONLIT_NIGHT -> drawMoonlitNightScene(sceneStars, accentColor, reusablePath, isThumbnail)
            ChatWallpaperPreset.FLORAL_BOTANICAL -> drawFloralBotanicalScene(reusablePath, isThumbnail)
            ChatWallpaperPreset.RAINY_NEON_CITY -> drawRainyNeonCityScene(sceneSkylineBack, sceneSkylineFront, sceneRaindrops, isThumbnail)
            ChatWallpaperPreset.CUTE_DOODLE_ART -> drawCuteDoodleArtScene(sceneDoodles, reusablePath, isThumbnail)
            ChatWallpaperPreset.GOLDEN_DESERT_DUSK -> drawGoldenDesertDuskScene(sceneStars, reusablePath, isThumbnail)
            ChatWallpaperPreset.AURORA_GLASS -> drawAuroraGlassScene(sceneStars, accentColor, reusablePath, isThumbnail)
            ChatWallpaperPreset.OBSIDIAN_SLATE -> drawObsidianSlateScene(accentColor, isThumbnail)
            ChatWallpaperPreset.CUTE_PASTEL_HEARTS -> drawPastelHeartsScene(scenePastelHearts, reusablePath, isThumbnail)
            ChatWallpaperPreset.CYBER_NEON -> drawCyberNeonGridScene(accentColor, isThumbnail)
            ChatWallpaperPreset.SUNSET_CORAL -> drawSunsetCoralScene(reusablePath, isThumbnail)
            ChatWallpaperPreset.GALLERY_PHOTO -> drawRect(Color(0xFF0A0F14))
          }
        }
      }
  )
}

private fun DrawScope.drawMoonlitNightScene(
  stars: List<Pair<Triple<Float, Float, Float>, Float>>,
  accentColor: Color,
  path: Path,
  isThumbnail: Boolean
) {
  val w = size.width
  val h = size.height
  val scale = if (isThumbnail) 0.45f else (w.coerceAtLeast(360f) / 360f).coerceIn(0.85f, 1.5f)
  val moonCenter = Offset(w * 0.74f, h * 0.21f)
  val moonR = (if (isThumbnail) 16f else 28f) * scale

  // Glowing stars + occasional 4-point sparkles
  stars.forEachIndexed { idx, (geom, alpha) ->
    if (isThumbnail && idx % 2 == 1) return@forEachIndexed
    val pos = Offset(geom.first * w, geom.second * h)
    val r = geom.third * (if (isThumbnail) 0.6f else scale * 0.85f)
    if (idx % 10 == 0) {
      drawFourPointStar(path, pos, r * 2.5f, Color(0xFFE0F2FE).copy(alpha = alpha * 0.85f))
    } else {
      val tint = if (idx % 4 == 0) Color(0xFFFEF08A) else Color(0xFFE0F2FE)
      drawCircle(color = tint.copy(alpha = alpha * 0.85f), radius = r, center = pos)
    }
  }

  // Crescent moon (warm pearl circle with sky-colored inner cutout)
  drawCircle(color = Color(0xFFFFFBEB).copy(alpha = 0.94f), radius = moonR, center = moonCenter)
  drawCircle(
    color = Color(0xFF0F1A3B),
    radius = moonR * 0.86f,
    center = Offset(moonCenter.x - moonR * 0.34f, moonCenter.y - moonR * 0.12f)
  )

  // Soft translucent drifting clouds
  drawSoftCloud(Offset(w * 0.22f, h * 0.28f), w * 0.28f, h * 0.042f, Color(0xFF93C5FD).copy(alpha = 0.09f))
  drawSoftCloud(Offset(w * 0.68f, h * 0.36f), w * 0.32f, h * 0.038f, Color(0xFFC7D2FE).copy(alpha = 0.08f))
  drawSoftCloud(Offset(w * 0.34f, h * 0.56f), w * 0.38f, h * 0.046f, accentColor.copy(alpha = 0.06f))

  // Far misty mountain ridge
  path.reset()
  path.moveTo(0f, h)
  path.lineTo(0f, h * 0.78f)
  path.lineTo(w * 0.18f, h * 0.69f)
  path.lineTo(w * 0.38f, h * 0.76f)
  path.lineTo(w * 0.62f, h * 0.66f)
  path.lineTo(w * 0.84f, h * 0.74f)
  path.lineTo(w, h * 0.68f)
  path.lineTo(w, h)
  path.close()
  drawPath(path, color = Color(0xFF172554).copy(alpha = 0.78f))

  // Foreground dark mountain peaks silhouette
  path.reset()
  path.moveTo(0f, h)
  path.lineTo(0f, h * 0.84f)
  path.lineTo(w * 0.14f, h * 0.75f)
  path.lineTo(w * 0.3f, h * 0.83f)
  path.lineTo(w * 0.48f, h * 0.73f)
  path.lineTo(w * 0.71f, h * 0.85f)
  path.lineTo(w * 0.9f, h * 0.74f)
  path.lineTo(w, h * 0.81f)
  path.lineTo(w, h)
  path.close()
  drawPath(path, color = Color(0xFF0A1124))
  drawPath(
    path = path,
    color = Color(0xFF93C5FD).copy(alpha = 0.16f),
    style = Stroke(width = if (isThumbnail) 1f else 1.8f, join = StrokeJoin.Round)
  )
}

private fun DrawScope.drawSoftCloud(center: Offset, width: Float, puffR: Float, color: Color) {
  drawRoundRect(
    color = color,
    topLeft = Offset(center.x - width * 0.5f, center.y - puffR * 0.45f),
    size = Size(width, puffR * 0.95f),
    cornerRadius = CornerRadius(puffR, puffR)
  )
  drawCircle(color = color, radius = puffR * 0.92f, center = Offset(center.x - width * 0.18f, center.y - puffR * 0.42f))
  drawCircle(color = color, radius = puffR * 1.15f, center = Offset(center.x + width * 0.08f, center.y - puffR * 0.58f))
  drawCircle(color = color, radius = puffR * 0.74f, center = Offset(center.x + width * 0.28f, center.y - puffR * 0.25f))
}

private fun DrawScope.drawFloralBotanicalScene(path: Path, isThumbnail: Boolean) {
  val w = size.width
  val h = size.height
  val scale = if (isThumbnail) 0.46f else (w.coerceAtLeast(360f) / 360f).coerceIn(0.85f, 1.45f)

  // Secondary botanical corner haze keeps center dark & calm for reading
  drawCircle(
    brush = Brush.radialGradient(
      colors = listOf(Color(0xFF6EE7B7).copy(alpha = 0.1f), Color.Transparent),
      center = Offset(w * 0.92f, h * 0.86f),
      radius = w * 0.6f
    ),
    center = Offset(w * 0.92f, h * 0.86f),
    radius = w * 0.6f
  )

  val vineStroke = Stroke(width = (if (isThumbnail) 1.4f else 2.2f), cap = StrokeCap.Round)
  val vineColor = Color(0xFF86EFAC).copy(alpha = 0.28f)
  val leafColor = Color(0xFF4ADE80).copy(alpha = 0.20f)
  val leafEdge = Color(0xFFBBF7D0).copy(alpha = 0.28f)

  // Top-left cascading vine
  path.reset()
  path.moveTo(-w * 0.03f, h * 0.06f)
  path.cubicTo(w * 0.14f, h * 0.09f, w * 0.06f, h * 0.26f, w * 0.22f, h * 0.34f)
  drawPath(path, vineColor, style = vineStroke)
  drawBotanicalLeaf(path, Offset(w * 0.08f, h * 0.11f), 22f * scale, -28f, leafColor, leafEdge)
  drawBotanicalLeaf(path, Offset(w * 0.15f, h * 0.16f), 19f * scale, 35f, leafColor, leafEdge)
  drawBotanicalLeaf(path, Offset(w * 0.11f, h * 0.24f), 21f * scale, -45f, leafColor, leafEdge)
  drawBotanicalLeaf(path, Offset(w * 0.19f, h * 0.31f), 16f * scale, 18f, leafColor, leafEdge)
  drawPastelBlossom(Offset(w * 0.09f, h * 0.08f), 10f * scale, Color(0xFFF9A8D4).copy(alpha = 0.65f))
  drawPastelBlossom(Offset(w * 0.14f, h * 0.20f), 8.5f * scale, Color(0xFFDDD6FE).copy(alpha = 0.62f))
  drawPastelBlossom(Offset(w * 0.22f, h * 0.34f), 7f * scale, Color(0xFFFDE68A).copy(alpha = 0.56f))

  // Top-right delicate branch
  path.reset()
  path.moveTo(w * 1.03f, h * 0.14f)
  path.cubicTo(w * 0.84f, h * 0.16f, w * 0.9f, h * 0.31f, w * 0.78f, h * 0.39f)
  drawPath(path, vineColor, style = vineStroke)
  drawBotanicalLeaf(path, Offset(w * 0.92f, h * 0.17f), 21f * scale, 140f, leafColor, leafEdge)
  drawBotanicalLeaf(path, Offset(w * 0.86f, h * 0.24f), 18f * scale, -145f, leafColor, leafEdge)
  drawBotanicalLeaf(path, Offset(w * 0.81f, h * 0.34f), 15f * scale, 162f, leafColor, leafEdge)
  drawPastelBlossom(Offset(w * 0.91f, h * 0.15f), 9.5f * scale, Color(0xFFFBCFE8).copy(alpha = 0.62f))
  drawPastelBlossom(Offset(w * 0.84f, h * 0.29f), 7.5f * scale, Color(0xFFFECDD3).copy(alpha = 0.55f))

  // Bottom-left upward spray
  path.reset()
  path.moveTo(-w * 0.02f, h * 0.96f)
  path.cubicTo(w * 0.14f, h * 0.86f, w * 0.08f, h * 0.72f, w * 0.26f, h * 0.64f)
  drawPath(path, vineColor, style = vineStroke)
  drawBotanicalLeaf(path, Offset(w * 0.08f, h * 0.88f), 22f * scale, -50f, leafColor, leafEdge)
  drawBotanicalLeaf(path, Offset(w * 0.14f, h * 0.79f), 19f * scale, 12f, leafColor, leafEdge)
  drawBotanicalLeaf(path, Offset(w * 0.18f, h * 0.70f), 17f * scale, -62f, leafColor, leafEdge)
  drawPastelBlossom(Offset(w * 0.09f, h * 0.83f), 10f * scale, Color(0xFFC4B5FD).copy(alpha = 0.62f))
  drawPastelBlossom(Offset(w * 0.25f, h * 0.65f), 8f * scale, Color(0xFFF9A8D4).copy(alpha = 0.58f))

  // Bottom-right lush vine
  path.reset()
  path.moveTo(w * 1.03f, h * 0.92f)
  path.cubicTo(w * 0.82f, h * 0.84f, w * 0.9f, h * 0.68f, w * 0.76f, h * 0.58f)
  drawPath(path, vineColor, style = vineStroke)
  drawBotanicalLeaf(path, Offset(w * 0.92f, h * 0.86f), 23f * scale, -128f, leafColor, leafEdge)
  drawBotanicalLeaf(path, Offset(w * 0.86f, h * 0.76f), 20f * scale, 168f, leafColor, leafEdge)
  drawBotanicalLeaf(path, Offset(w * 0.81f, h * 0.66f), 18f * scale, -118f, leafColor, leafEdge)
  drawPastelBlossom(Offset(w * 0.9f, h * 0.80f), 11f * scale, Color(0xFFFDA4AF).copy(alpha = 0.62f))
  drawPastelBlossom(Offset(w * 0.83f, h * 0.68f), 8.5f * scale, Color(0xFFFDE68A).copy(alpha = 0.54f))
}

private fun DrawScope.drawBotanicalLeaf(
  path: Path,
  origin: Offset,
  len: Float,
  angleDeg: Float,
  fill: Color,
  edge: Color
) {
  rotate(degrees = angleDeg, pivot = origin) {
    path.reset()
    path.moveTo(origin.x, origin.y)
    path.quadraticTo(origin.x + len * 0.5f, origin.y - len * 0.48f, origin.x + len, origin.y)
    path.quadraticTo(origin.x + len * 0.5f, origin.y + len * 0.48f, origin.x, origin.y)
    path.close()
    drawPath(path, fill)
    drawPath(path, edge, style = Stroke(width = 1.2f))
    drawLine(edge, origin, Offset(origin.x + len * 0.85f, origin.y), strokeWidth = 1f)
  }
}

private fun DrawScope.drawPastelBlossom(center: Offset, petalR: Float, color: Color) {
  for (i in 0 until 5) {
    val rad = (i * 72.0 - 90.0) * PI / 180.0
    val px = center.x + cos(rad).toFloat() * petalR * 0.82f
    val py = center.y + sin(rad).toFloat() * petalR * 0.82f
    drawCircle(color = color, radius = petalR * 0.56f, center = Offset(px, py))
  }
  drawCircle(color = Color(0xFFFEF08A).copy(alpha = 0.85f), radius = petalR * 0.34f, center = center)
}

private fun DrawScope.drawRainyNeonCityScene(
  skylineBack: List<Triple<Float, Float, Float>>,
  skylineFront: List<Triple<Float, Float, Float>>,
  raindrops: List<Pair<Triple<Float, Float, Float>, Float>>,
  isThumbnail: Boolean
) {
  val w = size.width
  val h = size.height

  // Secondary neon city smog / horizon glow
  drawCircle(
    brush = Brush.radialGradient(
      colors = listOf(Color(0xFFF472B6).copy(alpha = 0.22f), Color.Transparent),
      center = Offset(w * 0.8f, h * 0.68f),
      radius = w * 0.58f
    ),
    center = Offset(w * 0.8f, h * 0.68f),
    radius = w * 0.58f
  )

  // Back skyline silhouette
  skylineBack.forEachIndexed { idx, (xf, wf, hf) ->
    val bx = xf * w
    val bw = wf * w
    val bh = hf * h
    val top = h - bh
    drawRect(color = Color(0xFF131831), topLeft = Offset(bx, top), size = Size(bw, bh))
    if (idx % 3 == 0) {
      drawLine(
        color = Color(0xFFF472B6).copy(alpha = 0.35f),
        start = Offset(bx + bw * 0.5f, top),
        end = Offset(bx + bw * 0.5f, top - h * 0.04f),
        strokeWidth = if (isThumbnail) 1f else 2f
      )
    }
  }

  // Front skyscrapers with glowing neon window grids
  val winPalette = listOf(
    Color(0xFFFDE68A).copy(alpha = 0.55f),
    Color(0xFF67E8F9).copy(alpha = 0.48f),
    Color(0xFFF9A8D4).copy(alpha = 0.46f)
  )
  skylineFront.forEachIndexed { idx, (xf, wf, hf) ->
    val bx = xf * w
    val bw = wf * w
    val bh = hf * h
    val top = h - bh
    drawRect(color = Color(0xFF090C18), topLeft = Offset(bx, top), size = Size(bw, bh))
    val rimColor = if (idx % 2 == 0) Color(0xFF22D3EE).copy(alpha = 0.25f) else Color(0xFFF472B6).copy(alpha = 0.24f)
    drawLine(rimColor, Offset(bx, top), Offset(bx + bw, top), strokeWidth = if (isThumbnail) 1f else 1.6f)

    // Tiny window lights
    val cols = 3
    val cellW = bw / (cols + 1.2f)
    val cellH = (if (isThumbnail) 4f else 9f)
    val rows = (bh / (cellH * 2.1f)).toInt().coerceAtMost(8)
    for (r in 1..rows) {
      for (c in 0 until cols) {
        if ((idx + r * 3 + c * 5) % 4 == 0) {
          val wx = bx + cellW * (c + 0.55f)
          val wy = top + r * cellH * 1.95f
          drawRect(
            color = winPalette[(idx + r + c) % winPalette.size],
            topLeft = Offset(wx, wy),
            size = Size(cellW * 0.45f, cellH * 0.58f)
          )
        }
      }
    }
  }

  // Faint angled rain streaks across the night sky
  val streakWidth = if (isThumbnail) 0.9f else 1.3f
  raindrops.forEachIndexed { idx, (geom, alpha) ->
    if (isThumbnail && idx % 2 == 1) return@forEachIndexed
    val sx = geom.first * w
    val sy = geom.second * h
    val len = geom.third * h
    drawLine(
      color = Color(0xFFBAE6FD).copy(alpha = alpha * 0.72f),
      start = Offset(sx, sy),
      end = Offset(sx - len * 0.16f, sy + len),
      strokeWidth = streakWidth,
      cap = StrokeCap.Round
    )
  }
}

private fun DrawScope.drawCuteDoodleArtScene(
  doodles: List<Pair<Triple<Float, Float, Float>, Pair<Int, Float>>>,
  path: Path,
  isThumbnail: Boolean
) {
  val w = size.width
  val h = size.height
  val scale = if (isThumbnail) 0.52f else (w.coerceAtLeast(360f) / 360f).coerceIn(0.85f, 1.35f)
  drawCircle(
    brush = Brush.radialGradient(
      colors = listOf(Color(0xFF38BDF8).copy(alpha = 0.08f), Color.Transparent),
      center = Offset(w * 0.84f, h * 0.76f),
      radius = w * 0.58f
    ),
    center = Offset(w * 0.84f, h * 0.76f),
    radius = w * 0.58f
  )

  val stroke = Stroke(width = if (isThumbnail) 1.2f else 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
  val colors = listOf(
    Color(0xFFF9A8D4).copy(alpha = 0.21f), // heart pink
    Color(0xFFFDE68A).copy(alpha = 0.22f), // star gold
    Color(0xFFFDBA74).copy(alpha = 0.20f), // coffee amber
    Color(0xFFC4B5FD).copy(alpha = 0.22f), // music note lavender
    Color(0xFF86EFAC).copy(alpha = 0.19f), // flower mint
    Color(0xFF7DD3FC).copy(alpha = 0.19f)  // bubble sky
  )
  doodles.forEachIndexed { idx, (geom, spec) ->
    if (isThumbnail && idx % 2 == 1) return@forEachIndexed
    val c = Offset(geom.first * w, geom.second * h)
    val r = geom.third * scale
    val kind = spec.first
    val tint = colors[kind]
    rotate(degrees = spec.second, pivot = c) {
      when (kind) {
        0 -> {
          // Heart doodle
          path.reset()
          path.moveTo(c.x, c.y + r * 0.7f)
          path.cubicTo(c.x - r * 1.08f, c.y + r * 0.06f, c.x - r * 0.94f, c.y - r * 0.75f, c.x, c.y - r * 0.2f)
          path.cubicTo(c.x + r * 0.94f, c.y - r * 0.75f, c.x + r * 1.08f, c.y + r * 0.06f, c.x, c.y + r * 0.7f)
          path.close()
          drawPath(path, tint, style = stroke)
        }
        1 -> drawFourPointStar(path, c, r, tint, stroke)
        2 -> {
          // Cute coffee cup with handle, saucer, and steam wisps
          path.reset()
          path.moveTo(c.x - r * 0.56f, c.y - r * 0.15f)
          path.lineTo(c.x + r * 0.56f, c.y - r * 0.15f)
          path.lineTo(c.x + r * 0.42f, c.y + r * 0.52f)
          path.lineTo(c.x - r * 0.42f, c.y + r * 0.52f)
          path.close()
          drawPath(path, tint, style = stroke)
          drawArc(
            color = tint,
            startAngle = -75f,
            sweepAngle = 155f,
            useCenter = false,
            topLeft = Offset(c.x + r * 0.28f, c.y - r * 0.04f),
            size = Size(r * 0.46f, r * 0.44f),
            style = stroke
          )
          drawLine(tint, Offset(c.x - r * 0.68f, c.y + r * 0.64f), Offset(c.x + r * 0.68f, c.y + r * 0.64f), strokeWidth = stroke.width)
          drawLine(tint, Offset(c.x - r * 0.2f, c.y - r * 0.34f), Offset(c.x - r * 0.12f, c.y - r * 0.68f), strokeWidth = stroke.width * 0.85f)
          drawLine(tint, Offset(c.x + r * 0.18f, c.y - r * 0.34f), Offset(c.x + r * 0.26f, c.y - r * 0.68f), strokeWidth = stroke.width * 0.85f)
        }
        3 -> {
          // Beamed musical note
          drawCircle(tint, radius = r * 0.24f, center = Offset(c.x - r * 0.42f, c.y + r * 0.48f), style = stroke)
          drawCircle(tint, radius = r * 0.24f, center = Offset(c.x + r * 0.36f, c.y + r * 0.34f), style = stroke)
          drawLine(tint, Offset(c.x - r * 0.18f, c.y + r * 0.44f), Offset(c.x - r * 0.18f, c.y - r * 0.56f), strokeWidth = stroke.width)
          drawLine(tint, Offset(c.x + r * 0.6f, c.y + r * 0.3f), Offset(c.x + r * 0.6f, c.y - r * 0.7f), strokeWidth = stroke.width)
          drawLine(tint, Offset(c.x - r * 0.18f, c.y - r * 0.56f), Offset(c.x + r * 0.6f, c.y - r * 0.7f), strokeWidth = stroke.width * 1.15f)
        }
        4 -> {
          // Tiny 5-petal doodle flower
          for (i in 0 until 5) {
            val rad = (i * 72.0 - 90.0) * PI / 180.0
            val px = c.x + cos(rad).toFloat() * r * 0.52f
            val py = c.y + sin(rad).toFloat() * r * 0.52f
            drawCircle(tint, radius = r * 0.26f, center = Offset(px, py), style = stroke)
          }
          drawCircle(tint, radius = r * 0.16f, center = c)
        }
        else -> {
          // Mini speech bubble
          drawRoundRect(
            color = tint,
            topLeft = Offset(c.x - r * 0.8f, c.y - r * 0.52f),
            size = Size(r * 1.6f, r * 1.0f),
            cornerRadius = CornerRadius(r * 0.38f, r * 0.38f),
            style = stroke
          )
        }
      }
    }
  }
}

private fun DrawScope.drawFourPointStar(
  path: Path,
  center: Offset,
  r: Float,
  color: Color,
  stroke: Stroke? = null
) {
  path.reset()
  path.moveTo(center.x, center.y - r)
  path.quadraticTo(center.x + r * 0.22f, center.y - r * 0.22f, center.x + r, center.y)
  path.quadraticTo(center.x + r * 0.22f, center.y + r * 0.22f, center.x, center.y + r)
  path.quadraticTo(center.x - r * 0.22f, center.y + r * 0.22f, center.x - r, center.y)
  path.quadraticTo(center.x - r * 0.22f, center.y - r * 0.22f, center.x, center.y - r)
  path.close()
  if (stroke != null) drawPath(path, color, style = stroke) else drawPath(path, color)
}

private fun DrawScope.drawGoldenDesertDuskScene(
  stars: List<Pair<Triple<Float, Float, Float>, Float>>,
  path: Path,
  isThumbnail: Boolean
) {
  val w = size.width
  val h = size.height
  val scale = if (isThumbnail) 0.45f else (w.coerceAtLeast(360f) / 360f).coerceIn(0.85f, 1.4f)

  // Faint early-evening stars high in the twilight sky
  stars.forEachIndexed { idx, (geom, alpha) ->
    if (geom.second > 0.42f) return@forEachIndexed
    if (isThumbnail && idx % 2 == 1) return@forEachIndexed
    val pos = Offset(geom.first * w, geom.second * h)
    val r = geom.third * (if (isThumbnail) 0.5f else 0.72f * scale)
    drawCircle(Color(0xFFFEF3C7).copy(alpha = alpha * 0.55f), radius = r, center = pos)
  }

  // Glowing setting sun behind the distant dune crest
  val sunCenter = Offset(w * 0.52f, h * 0.62f)
  val sunR = (if (isThumbnail) 18f else 38f) * scale
  drawCircle(
    brush = Brush.radialGradient(
      colors = listOf(
        Color(0xFFFEF08A).copy(alpha = 0.58f),
        Color(0xFFFB923C).copy(alpha = 0.28f),
        Color.Transparent
      ),
      center = sunCenter,
      radius = sunR * 3.8f
    ),
    center = sunCenter,
    radius = sunR * 3.8f
  )
  drawCircle(
    brush = Brush.verticalGradient(
      colors = listOf(Color(0xFFFFFBEB), Color(0xFFFDE68A), Color(0xFFFB923C)),
      startY = sunCenter.y - sunR,
      endY = sunCenter.y + sunR
    ),
    radius = sunR,
    center = sunCenter
  )

  // Distant warm haze dune ridge
  path.reset()
  path.moveTo(0f, h)
  path.lineTo(0f, h * 0.71f)
  path.quadraticTo(w * 0.28f, h * 0.60f, w * 0.58f, h * 0.70f)
  path.quadraticTo(w * 0.82f, h * 0.77f, w, h * 0.65f)
  path.lineTo(w, h)
  path.close()
  drawPath(path, Color(0xFF6B2D3E).copy(alpha = 0.86f))

  // Mid sweeping golden-shadowed dune
  path.reset()
  path.moveTo(0f, h)
  path.lineTo(0f, h * 0.77f)
  path.quadraticTo(w * 0.24f, h * 0.86f, w * 0.55f, h * 0.72f)
  path.quadraticTo(w * 0.80f, h * 0.62f, w, h * 0.74f)
  path.lineTo(w, h)
  path.close()
  drawPath(
    path = path,
    brush = Brush.verticalGradient(
      colors = listOf(Color(0xFF4A1F2C), Color(0xFF2D1220)),
      startY = h * 0.65f,
      endY = h
    )
  )
  drawPath(
    path = path,
    color = Color(0xFFFBBF24).copy(alpha = 0.28f),
    style = Stroke(width = if (isThumbnail) 1f else 1.8f)
  )

  // Foreground deep silhouette dune
  path.reset()
  path.moveTo(0f, h)
  path.lineTo(0f, h * 0.83f)
  path.quadraticTo(w * 0.34f, h * 0.75f, w * 0.68f, h * 0.87f)
  path.quadraticTo(w * 0.88f, h * 0.93f, w, h * 0.81f)
  path.lineTo(w, h)
  path.close()
  drawPath(path, Color(0xFF1A0A16))
}

private fun DrawScope.drawAuroraGlassScene(
  stars: List<Pair<Triple<Float, Float, Float>, Float>>,
  accentColor: Color,
  path: Path,
  isThumbnail: Boolean
) {
  val w = size.width
  val h = size.height
  // Sweeping northern lights ribbons
  path.reset()
  path.moveTo(-w * 0.1f, h * 0.38f)
  path.cubicTo(w * 0.25f, h * 0.14f, w * 0.62f, h * 0.46f, w * 1.1f, h * 0.22f)
  path.lineTo(w * 1.1f, h * 0.56f)
  path.cubicTo(w * 0.65f, h * 0.72f, w * 0.28f, h * 0.38f, -w * 0.1f, h * 0.58f)
  path.close()
  drawPath(
    path = path,
    brush = Brush.linearGradient(
      colors = listOf(
        Color(0xFF10B981).copy(alpha = 0.22f),
        accentColor.copy(alpha = 0.20f),
        Color(0xFF818CF8).copy(alpha = 0.18f)
      )
    )
  )
  drawCircle(
    brush = Brush.radialGradient(
      colors = listOf(Color(0xFF34D399).copy(alpha = 0.16f), Color.Transparent),
      center = Offset(w * 0.22f, h * 0.24f),
      radius = w * 0.58f
    ),
    center = Offset(w * 0.22f, h * 0.24f),
    radius = w * 0.58f
  )
  stars.forEachIndexed { idx, (geom, alpha) ->
    if (isThumbnail && idx % 3 != 0) return@forEachIndexed
    drawCircle(
      color = Color(0xFFE0F2FE).copy(alpha = alpha * 0.45f),
      radius = geom.third * (if (isThumbnail) 0.45f else 0.75f),
      center = Offset(geom.first * w, geom.second * h)
    )
  }
}

private fun DrawScope.drawObsidianSlateScene(accentColor: Color, isThumbnail: Boolean) {
  val w = size.width
  val h = size.height
  val step = if (isThumbnail) 18f else 48f
  val lineColor = Color.White.copy(alpha = 0.032f)
  var x = -h
  while (x < w + h) {
    drawLine(lineColor, Offset(x, 0f), Offset(x + h * 0.42f, h), strokeWidth = 1f)
    x += step
  }
}

private fun DrawScope.drawPastelHeartsScene(
  hearts: List<Pair<Triple<Float, Float, Float>, Pair<Int, Float>>>,
  path: Path,
  isThumbnail: Boolean
) {
  val w = size.width
  val h = size.height
  val scale = if (isThumbnail) 0.5f else (w.coerceAtLeast(360f) / 360f).coerceIn(0.85f, 1.35f)
  val tints = listOf(
    Color(0xFFF9A8D4).copy(alpha = 0.22f),
    Color(0xFFDDD6FE).copy(alpha = 0.18f),
    Color(0xFFFDA4AF).copy(alpha = 0.20f)
  )
  val stroke = Stroke(width = if (isThumbnail) 1.1f else 1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
  hearts.forEachIndexed { idx, (geom, spec) ->
    if (isThumbnail && idx % 2 == 1) return@forEachIndexed
    val c = Offset(geom.first * w, geom.second * h)
    val r = geom.third * scale
    rotate(degrees = spec.second, pivot = c) {
      path.reset()
      path.moveTo(c.x, c.y + r * 0.68f)
      path.cubicTo(c.x - r * 1.08f, c.y + r * 0.06f, c.x - r * 0.94f, c.y - r * 0.75f, c.x, c.y - r * 0.2f)
      path.cubicTo(c.x + r * 0.94f, c.y - r * 0.75f, c.x + r * 1.08f, c.y + r * 0.06f, c.x, c.y + r * 0.68f)
      path.close()
      if (idx % 3 == 0) drawPath(path, tints[spec.first]) else drawPath(path, tints[spec.first], style = stroke)
    }
  }
}

private fun DrawScope.drawCyberNeonGridScene(accentColor: Color, isThumbnail: Boolean) {
  val w = size.width
  val h = size.height
  val horizonY = h * 0.62f
  // Perspective grid lines below horizon
  val gridColor = accentColor.copy(alpha = 0.24f)
  val cols = if (isThumbnail) 6 else 10
  for (i in 0..cols) {
    val bx = w * (i.toFloat() / cols)
    val tx = w * 0.5f + (bx - w * 0.5f) * 0.14f
    drawLine(gridColor, Offset(tx, horizonY), Offset(bx, h), strokeWidth = if (isThumbnail) 0.9f else 1.3f)
  }
  val rows = if (isThumbnail) 5 else 8
  for (r in 0..rows) {
    val t = (r.toFloat() / rows)
    val y = horizonY + (h - horizonY) * (t * t)
    drawLine(Color(0xFFEC4899).copy(alpha = 0.14f + t * 0.18f), Offset(0f, y), Offset(w, y), strokeWidth = if (isThumbnail) 0.9f else 1.3f)
  }
  // Glowing horizon bar
  drawLine(accentColor.copy(alpha = 0.55f), Offset(0f, horizonY), Offset(w, horizonY), strokeWidth = if (isThumbnail) 1.2f else 2f)
}

private fun DrawScope.drawSunsetCoralScene(path: Path, isThumbnail: Boolean) {
  val w = size.width
  val h = size.height
  val scale = if (isThumbnail) 0.48f else (w.coerceAtLeast(360f) / 360f).coerceIn(0.85f, 1.35f)
  val sunCenter = Offset(w * 0.5f, h * 0.52f)
  val sunR = (if (isThumbnail) 18f else 36f) * scale
  drawCircle(
    brush = Brush.radialGradient(
      colors = listOf(Color(0xFFFDE68A).copy(alpha = 0.42f), Color(0xFFFB7185).copy(alpha = 0.22f), Color.Transparent),
      center = sunCenter,
      radius = sunR * 3.5f
    ),
    center = sunCenter,
    radius = sunR * 3.5f
  )
  drawCircle(Color(0xFFFED7AA).copy(alpha = 0.85f), radius = sunR, center = sunCenter)
  // Soft horizon waves / hills
  path.reset()
  path.moveTo(0f, h)
  path.lineTo(0f, h * 0.72f)
  path.cubicTo(w * 0.28f, h * 0.62f, w * 0.66f, h * 0.80f, w, h * 0.68f)
  path.lineTo(w, h)
  path.close()
  drawPath(path, Color(0xFF351329).copy(alpha = 0.90f))

  path.reset()
  path.moveTo(0f, h)
  path.lineTo(0f, h * 0.82f)
  path.cubicTo(w * 0.35f, h * 0.74f, w * 0.72f, h * 0.90f, w, h * 0.78f)
  path.lineTo(w, h)
  path.close()
  drawPath(path, Color(0xFF1A0B1B))
}

/**
 * Returns the bubble shape for each style, including Organic Cloud's playful asymmetric Terha-Medha corners.
 */
fun decorativeBubbleShape(
  style: ChatBubbleStyle,
  isOutgoing: Boolean,
  seedKey: String = ""
): Shape {
  val wobble = abs(seedKey.hashCode()) % 3
  return when (style) {
    ChatBubbleStyle.BOLD_CARD -> {
      val c = 14.dp
      if (isOutgoing) RoundedCornerShape(c, 6.dp, c, c) else RoundedCornerShape(6.dp, c, c, c)
    }
    ChatBubbleStyle.FLORAL_ACCENT -> {
      val c = 18.dp
      if (isOutgoing) RoundedCornerShape(22.dp, 8.dp, 18.dp, 20.dp) else RoundedCornerShape(8.dp, 22.dp, 20.dp, 18.dp)
    }
    ChatBubbleStyle.ORGANIC_CLOUD -> {
      // Lively asymmetric Terha-Medha hand-crafted corner radii
      when (wobble) {
        0 -> if (isOutgoing) RoundedCornerShape(30.dp, 8.dp, 26.dp, 12.dp) else RoundedCornerShape(10.dp, 30.dp, 14.dp, 26.dp)
        1 -> if (isOutgoing) RoundedCornerShape(22.dp, 10.dp, 30.dp, 16.dp) else RoundedCornerShape(12.dp, 22.dp, 28.dp, 14.dp)
        else -> if (isOutgoing) RoundedCornerShape(28.dp, 12.dp, 18.dp, 28.dp) else RoundedCornerShape(8.dp, 26.dp, 28.dp, 16.dp)
      }
    }
    ChatBubbleStyle.RIBBON_TAG -> {
      if (isOutgoing) RoundedCornerShape(16.dp, 5.dp, 16.dp, 16.dp) else RoundedCornerShape(5.dp, 16.dp, 16.dp, 16.dp)
    }
    ChatBubbleStyle.COMIC_SKETCH -> {
      if (isOutgoing) RoundedCornerShape(12.dp, 4.dp, 12.dp, 12.dp) else RoundedCornerShape(4.dp, 12.dp, 12.dp, 12.dp)
    }
    ChatBubbleStyle.GLASSMORPHIC -> {
      if (isOutgoing) RoundedCornerShape(18.dp, 6.dp, 18.dp, 18.dp) else RoundedCornerShape(6.dp, 18.dp, 18.dp, 18.dp)
    }
    ChatBubbleStyle.GRADIENT_LUXE -> {
      if (isOutgoing) RoundedCornerShape(20.dp, 6.dp, 20.dp, 20.dp) else RoundedCornerShape(6.dp, 20.dp, 20.dp, 20.dp)
    }
    ChatBubbleStyle.MINIMAL_PILL -> {
      if (isOutgoing) RoundedCornerShape(24.dp, 8.dp, 24.dp, 24.dp) else RoundedCornerShape(8.dp, 24.dp, 24.dp, 24.dp)
    }
    ChatBubbleStyle.NEON_EDGE -> {
      if (isOutgoing) RoundedCornerShape(14.dp, 4.dp, 14.dp, 14.dp) else RoundedCornerShape(4.dp, 14.dp, 14.dp, 14.dp)
    }
  }
}

/**
 * Draws decorative overlays behind/around chat bubbles for Floral Accent, Ribbon Tag, and Comic Sketch.
 * Pure Canvas drawBehind — zero extra layout nodes or overdraw overhead.
 */
fun Modifier.decorativeBubbleBackdrop(
  style: ChatBubbleStyle,
  isOutgoing: Boolean,
  accentColor: Color,
  isDeleted: Boolean = false
): Modifier {
  if (isDeleted) return this
  return when (style) {
    ChatBubbleStyle.COMIC_SKETCH -> this.drawBehind {
      val off = 4.dp.toPx()
      val r = 10.dp.toPx()
      drawRoundRect(
        color = if (isOutgoing) accentColor.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.34f),
        topLeft = Offset(if (isOutgoing) off else -off, off),
        size = size,
        cornerRadius = CornerRadius(r, r)
      )
    }
    else -> this
  }
}

/**
 * Draws inner stitched dashed border (Ribbon Tag) and top outer corner accents (Floral Blossom / Heart-Sparkle).
 */
fun Modifier.decorativeBubbleCornerAccent(
  style: ChatBubbleStyle,
  isOutgoing: Boolean,
  accentColor: Color,
  isDeleted: Boolean = false
): Modifier {
  if (isDeleted) return this
  return when (style) {
    ChatBubbleStyle.RIBBON_TAG -> this.drawWithCache {
      val inset = 4.dp.toPx()
      val stitchPath = Path().apply {
        addRoundRect(
          RoundRect(
            rect = Rect(inset, inset, size.width - inset, size.height - inset),
            cornerRadius = CornerRadius(11.dp.toPx(), 11.dp.toPx())
          )
        )
      }
      val stitchStroke = Stroke(width = 1.dp.toPx(), pathEffect = uiStitchDashEffect)
      val hx = if (isOutgoing) size.width - 7.dp.toPx() else 7.dp.toPx()
      val hy = 0.5.dp.toPx()
      val hs = 4.8.dp.toPx()
      val heartPath = Path().apply {
        moveTo(hx, hy + hs * 0.72f)
        cubicTo(hx - hs * 1.15f, hy + hs * 0.05f, hx - hs * 0.95f, hy - hs * 0.8f, hx, hy - hs * 0.22f)
        cubicTo(hx + hs * 0.95f, hy - hs * 0.8f, hx + hs * 1.15f, hy + hs * 0.05f, hx, hy + hs * 0.72f)
        close()
      }
      val stitchColor = if (isOutgoing) Color.White.copy(alpha = 0.36f) else accentColor.copy(alpha = 0.40f)
      val heartColor = if (isOutgoing) Color(0xFFFDA4AF) else accentColor
      onDrawWithContent {
        drawContent()
        drawPath(path = stitchPath, color = stitchColor, style = stitchStroke)
        drawPath(path = heartPath, color = heartColor)
      }
    }
    ChatBubbleStyle.FLORAL_ACCENT -> this.drawWithCache {
      val localPath = Path()
      val cx = if (isOutgoing) size.width - 6.dp.toPx() else 6.dp.toPx()
      val cy = 1.dp.toPx()
      val petalR = 3.9.dp.toPx()
      val leafOrigin = Offset(cx, cy + 2.dp.toPx())
      val lenA = 10.dp.toPx()
      val lenB = 8.5.dp.toPx()
      val angA = if (isOutgoing) 156f else 24f
      val angB = if (isOutgoing) -140f else -40f
      val blossomColor = if (isOutgoing) Color(0xFFF9A8D4) else accentColor.copy(alpha = 0.95f)
      onDrawWithContent {
        drawContent()
        drawBotanicalLeaf(
          path = localPath,
          origin = leafOrigin,
          len = lenA,
          angleDeg = angA,
          fill = Color(0xFF4ADE80).copy(alpha = 0.82f),
          edge = Color(0xFFBBF7D0).copy(alpha = 0.9f)
        )
        drawBotanicalLeaf(
          path = localPath,
          origin = leafOrigin,
          len = lenB,
          angleDeg = angB,
          fill = Color(0xFF34D399).copy(alpha = 0.74f),
          edge = Color(0xFFA7F3D0).copy(alpha = 0.86f)
        )
        drawPastelBlossom(center = Offset(cx, cy), petalR = petalR, color = blossomColor)
      }
    }
    else -> this
  }
}
