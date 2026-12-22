package com.example.ui.components

import android.graphics.Bitmap
import android.net.Uri
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.perf.LocalDevicePerf
import com.example.domain.model.ChatBubbleStyle
import com.example.domain.model.ChatThemeConfig
import com.example.domain.model.ChatWallpaperPreset
import com.example.domain.model.MastiCard
import com.example.domain.model.MastiCategory
import com.example.domain.model.MastiDeckCatalog
import com.example.domain.model.ParticleBurstStyle
import com.example.domain.model.RapidFireCatalog
import com.example.domain.model.RapidFirePoll
import com.example.domain.model.VoluntaryMoodVibe
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VaultAmber
import com.example.ui.theme.VaultEmerald
import com.example.ui.theme.VaultTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure Jetpack Compose Canvas/Brush wallpaper backdrop for ChatDetailScreen.
 * Zero bundled image assets, remembered static geometry, locked 60fps even on low-RAM phones.
 */
@Composable
fun ChatWallpaperLayer(
  config: ChatThemeConfig,
  wallpaperBitmap: Bitmap?,
  modifier: Modifier = Modifier
) {
  val accent = remember(config.bubbleAccentHex) { Color(config.bubbleAccentHex) }
  val dimAlpha = config.galleryDimAlpha.coerceIn(0.15f, 0.9f)

  Box(modifier = modifier.fillMaxSize()) {
    if (config.wallpaper == ChatWallpaperPreset.GALLERY_PHOTO && wallpaperBitmap != null) {
      Image(
        bitmap = wallpaperBitmap.asImageBitmap(),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
      )
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color.Black.copy(alpha = dimAlpha))
      )
    } else {
      ChatWallpaperSceneCanvas(
        preset = config.wallpaper,
        accentColor = accent,
        modifier = Modifier.fillMaxSize()
      )
    }
  }
}

/**
 * Shared helper returning outgoing gradient brush for Gradient Luxe bubbles.
 */
fun gradientLuxeBrush(accentHex: Long): Brush = when (accentHex) {
  0xFFA78BFA, 0xFF60A5FA, 0xFFF43F5E -> Brush.linearGradient(
    colors = listOf(Color(0xFF3B82F6), Color(0xFF7C3AED))
  )
  0xFFF59E0B -> Brush.linearGradient(
    colors = listOf(Color(0xFF0F766E), Color(0xFFD97706))
  )
  else -> Brush.linearGradient(
    colors = listOf(Color(0xFF0D9488), Color(0xFF059669))
  )
}

/**
 * Dialog to customize wallpaper theme, dim overlay for custom photos, bubble style, accent color,
 * and "Only for Me" vs "For Both of Us" encrypted sync toggle.
 */
@Composable
fun ChatWallpaperThemeDialog(
  currentConfig: ChatThemeConfig,
  onPickGalleryPhoto: () -> Unit,
  pendingPhotoUri: Uri?,
  onApply: (ChatThemeConfig, Boolean) -> Unit,
  onDismiss: () -> Unit
) {
  val palette = VaultTheme.palette
  var wallpaper by remember(currentConfig, pendingPhotoUri) {
    mutableStateOf(
      if (pendingPhotoUri != null) ChatWallpaperPreset.GALLERY_PHOTO else currentConfig.wallpaper
    )
  }
  var bubbleStyle by remember(currentConfig) { mutableStateOf(currentConfig.bubbleStyle) }
  var accentHex by remember(currentConfig) { mutableStateOf(currentConfig.bubbleAccentHex) }
  var galleryDimAlpha by remember(currentConfig) { mutableFloatStateOf(currentConfig.galleryDimAlpha.coerceIn(0.15f, 0.9f)) }
  var forBothOfUs by remember(currentConfig) { mutableStateOf(currentConfig.sharedForBoth) }
  val previewAccent = Color(accentHex)
  val previewConfig = remember(wallpaper, bubbleStyle, accentHex, galleryDimAlpha, forBothOfUs) {
    currentConfig.copy(
      wallpaper = wallpaper,
      bubbleStyle = bubbleStyle,
      bubbleAccentHex = accentHex,
      galleryDimAlpha = galleryDimAlpha,
      sharedForBoth = forBothOfUs
    )
  }

  val incomingShape = remember(bubbleStyle) {
    decorativeBubbleShape(bubbleStyle, isOutgoing = false, seedKey = "preview_in")
  }
  val outgoingShape = remember(bubbleStyle) {
    decorativeBubbleShape(bubbleStyle, isOutgoing = true, seedKey = "preview_out")
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = palette.surfaceElevated,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Palette, contentDescription = null, tint = previewAccent, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Appearance & Chat Theme", color = TextPrimary)
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        // Live mini preview rendered with the actual illustrated scene & decorative bubbles
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(126.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, previewAccent.copy(alpha = 0.42f), RoundedCornerShape(16.dp))
        ) {
          ChatWallpaperLayer(
            config = previewConfig,
            wallpaperBitmap = null,
            modifier = Modifier.fillMaxSize()
          )
          Column(
            modifier = Modifier
              .fillMaxSize()
              .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)
          ) {
            val inFill = when (bubbleStyle) {
              ChatBubbleStyle.BOLD_CARD -> Color(0xFF141C2B)
              ChatBubbleStyle.FLORAL_ACCENT -> Color(0xFF13201C).copy(alpha = 0.94f)
              ChatBubbleStyle.ORGANIC_CLOUD -> Color(0xFF182236).copy(alpha = 0.93f)
              ChatBubbleStyle.RIBBON_TAG -> Color(0xFF1B192B).copy(alpha = 0.94f)
              ChatBubbleStyle.COMIC_SKETCH -> Color(0xFF121622)
              ChatBubbleStyle.GLASSMORPHIC -> Color.White.copy(alpha = 0.14f)
              ChatBubbleStyle.GRADIENT_LUXE -> Color(0xFF161E31).copy(alpha = 0.94f)
              ChatBubbleStyle.MINIMAL_PILL -> Color(0xFF121824).copy(alpha = 0.88f)
              ChatBubbleStyle.NEON_EDGE -> Color(0xFF0A0F1E).copy(alpha = 0.95f)
            }
            val inBorder = when (bubbleStyle) {
              ChatBubbleStyle.BOLD_CARD -> BorderStroke(1.5.dp, Color.White.copy(alpha = 0.30f))
              ChatBubbleStyle.FLORAL_ACCENT -> BorderStroke(1.1.dp, Color(0xFF86EFAC).copy(alpha = 0.45f))
              ChatBubbleStyle.ORGANIC_CLOUD -> BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
              ChatBubbleStyle.RIBBON_TAG -> BorderStroke(1.dp, previewAccent.copy(alpha = 0.42f))
              ChatBubbleStyle.COMIC_SKETCH -> BorderStroke(2.dp, Color.White.copy(alpha = 0.82f))
              ChatBubbleStyle.GLASSMORPHIC -> BorderStroke(1.dp, Color.White.copy(alpha = 0.32f))
              ChatBubbleStyle.GRADIENT_LUXE -> BorderStroke(1.dp, Color.White.copy(alpha = 0.20f))
              ChatBubbleStyle.MINIMAL_PILL -> BorderStroke(0.75.dp, Color.White.copy(alpha = 0.16f))
              ChatBubbleStyle.NEON_EDGE -> BorderStroke(1.5.dp, Color(0xFF38BDF8).copy(alpha = 0.72f))
            }
            Box(
              modifier = Modifier
                .graphicsLayer {
                  if (bubbleStyle == ChatBubbleStyle.COMIC_SKETCH) rotationZ = -1.4f
                }
                .decorativeBubbleBackdrop(bubbleStyle, isOutgoing = false, accentColor = previewAccent)
                .decorativeBubbleCornerAccent(bubbleStyle, isOutgoing = false, accentColor = previewAccent)
            ) {
              Surface(
                shape = incomingShape,
                color = inFill,
                border = inBorder,
                shadowElevation = if (bubbleStyle == ChatBubbleStyle.BOLD_CARD) 3.dp else 0.dp
              ) {
                Text(
                  "Salam! Kya scene hai?",
                  style = MaterialTheme.typography.bodySmall,
                  fontWeight = if (bubbleStyle == ChatBubbleStyle.BOLD_CARD || bubbleStyle == ChatBubbleStyle.COMIC_SKETCH) FontWeight.SemiBold else FontWeight.Medium,
                  color = Color(0xFFFFFFFF),
                  modifier = Modifier.padding(
                    horizontal = if (bubbleStyle == ChatBubbleStyle.RIBBON_TAG || bubbleStyle == ChatBubbleStyle.MINIMAL_PILL) 13.dp else 11.dp,
                    vertical = if (bubbleStyle == ChatBubbleStyle.RIBBON_TAG) 8.dp else 6.dp
                  )
                )
              }
            }
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
              val isLuxe = bubbleStyle == ChatBubbleStyle.GRADIENT_LUXE
              val outFill = when (bubbleStyle) {
                ChatBubbleStyle.BOLD_CARD -> previewAccent.copy(alpha = 0.34f)
                ChatBubbleStyle.FLORAL_ACCENT -> Color(0xFF1F1624).copy(alpha = 0.94f)
                ChatBubbleStyle.ORGANIC_CLOUD -> previewAccent.copy(alpha = 0.30f)
                ChatBubbleStyle.RIBBON_TAG -> previewAccent.copy(alpha = 0.28f)
                ChatBubbleStyle.COMIC_SKETCH -> Color(0xFF0E1420)
                ChatBubbleStyle.GLASSMORPHIC -> previewAccent.copy(alpha = 0.22f)
                ChatBubbleStyle.GRADIENT_LUXE -> Color.Transparent
                ChatBubbleStyle.MINIMAL_PILL -> previewAccent.copy(alpha = 0.26f)
                ChatBubbleStyle.NEON_EDGE -> Color(0xFF0A1020).copy(alpha = 0.96f)
              }
              val outBorder = when (bubbleStyle) {
                ChatBubbleStyle.BOLD_CARD -> BorderStroke(1.5.dp, previewAccent.copy(alpha = 0.9f))
                ChatBubbleStyle.FLORAL_ACCENT -> BorderStroke(1.1.dp, Color(0xFFF9A8D4).copy(alpha = 0.58f))
                ChatBubbleStyle.ORGANIC_CLOUD -> BorderStroke(1.1.dp, previewAccent.copy(alpha = 0.55f))
                ChatBubbleStyle.RIBBON_TAG -> BorderStroke(1.dp, Color.White.copy(alpha = 0.32f))
                ChatBubbleStyle.COMIC_SKETCH -> BorderStroke(2.dp, previewAccent)
                ChatBubbleStyle.GLASSMORPHIC -> BorderStroke(1.dp, Color.White.copy(alpha = 0.38f))
                ChatBubbleStyle.GRADIENT_LUXE -> BorderStroke(1.dp, Color.White.copy(alpha = 0.28f))
                ChatBubbleStyle.MINIMAL_PILL -> BorderStroke(0.75.dp, previewAccent.copy(alpha = 0.45f))
                ChatBubbleStyle.NEON_EDGE -> BorderStroke(1.6.dp, previewAccent)
              }
              Box(
                modifier = Modifier
                  .graphicsLayer {
                    if (bubbleStyle == ChatBubbleStyle.COMIC_SKETCH) rotationZ = 1.4f
                  }
                  .decorativeBubbleBackdrop(bubbleStyle, isOutgoing = true, accentColor = previewAccent)
                  .decorativeBubbleCornerAccent(bubbleStyle, isOutgoing = true, accentColor = previewAccent)
              ) {
                Surface(
                  shape = outgoingShape,
                  color = outFill,
                  border = outBorder,
                  shadowElevation = if (bubbleStyle == ChatBubbleStyle.BOLD_CARD) 3.dp else 0.dp
                ) {
                  Box(
                    modifier = if (isLuxe) Modifier.background(gradientLuxeBrush(accentHex)) else Modifier
                  ) {
                    Text(
                      "${wallpaper.label} · ${bubbleStyle.label}",
                      style = MaterialTheme.typography.bodySmall,
                      color = Color(0xFFFFFFFF),
                      fontWeight = if (bubbleStyle == ChatBubbleStyle.BOLD_CARD || bubbleStyle == ChatBubbleStyle.COMIC_SKETCH) FontWeight.SemiBold else FontWeight.Medium,
                      modifier = Modifier.padding(
                        horizontal = if (bubbleStyle == ChatBubbleStyle.RIBBON_TAG || bubbleStyle == ChatBubbleStyle.MINIMAL_PILL) 13.dp else 11.dp,
                        vertical = if (bubbleStyle == ChatBubbleStyle.RIBBON_TAG) 8.dp else 6.dp
                      )
                    )
                  }
                }
              }
            }
          }
        }

        // Wallpaper Presets (4 rich illustrated Canvas scenes)
        Text("Wallpaper Scene", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(
            items = ChatWallpaperPreset.entries.filter { it != ChatWallpaperPreset.GALLERY_PHOTO },
            key = { it.id }
          ) { preset ->
            val selected = wallpaper == preset
            Box(
              modifier = Modifier
                .size(width = 114.dp, height = 74.dp)
                .clip(RoundedCornerShape(14.dp))
                .border(
                  width = if (selected) 2.2.dp else 1.dp,
                  color = if (selected) previewAccent else palette.glassBorder,
                  shape = RoundedCornerShape(14.dp)
                )
                .clickable { wallpaper = preset }
                .testTag("wallpaper_preset_${preset.id}")
            ) {
              ChatWallpaperSceneCanvas(
                preset = preset,
                accentColor = previewAccent,
                isThumbnail = true,
                modifier = Modifier.fillMaxSize()
              )
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .align(Alignment.BottomCenter)
                  .background(
                    Brush.verticalGradient(
                      colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                    )
                  )
                  .padding(horizontal = 6.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
              ) {
                Text(
                  text = preset.label,
                  style = MaterialTheme.typography.labelSmall,
                  color = if (selected) previewAccent else Color(0xFFF8FAFC),
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                  textAlign = TextAlign.Center
                )
              }
            }
          }
        }

        OutlinedButton(
          onClick = onPickGalleryPhoto,
          border = BorderStroke(
            width = if (wallpaper == ChatWallpaperPreset.GALLERY_PHOTO) 1.6.dp else 1.dp,
            color = previewAccent.copy(alpha = if (wallpaper == ChatWallpaperPreset.GALLERY_PHOTO) 0.9f else 0.5f)
          ),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("wallpaper_pick_gallery")
        ) {
          Icon(Icons.Rounded.Image, contentDescription = null, tint = previewAccent, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            if (pendingPhotoUri != null) "Custom Photo Selected ✓" else "Custom Photo from Gallery",
            color = previewAccent
          )
        }

        // Adjustable dim overlay slider for custom photo wallpapers
        if (wallpaper == ChatWallpaperPreset.GALLERY_PHOTO) {
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text("Photo Dim Overlay", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
              Text(
                "${(galleryDimAlpha * 100).toInt()}%",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                color = previewAccent
              )
            }
            Slider(
              value = galleryDimAlpha,
              onValueChange = { galleryDimAlpha = it.coerceIn(0.15f, 0.9f) },
              valueRange = 0.15f..0.9f,
              colors = SliderDefaults.colors(
                thumbColor = previewAccent,
                activeTrackColor = previewAccent,
                inactiveTrackColor = palette.glassBorder
              ),
              modifier = Modifier.testTag("wallpaper_dim_slider")
            )
          }
        }

        // Bubble Styles (2x2 clean grid so labels never clip)
        Text("Message Bubble Style", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
        val styleRows = remember { ChatBubbleStyle.entries.chunked(2) }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          styleRows.forEach { rowItems ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              rowItems.forEach { style ->
                val selected = bubbleStyle == style
                Surface(
                  onClick = { bubbleStyle = style },
                  shape = RoundedCornerShape(12.dp),
                  color = if (selected) previewAccent.copy(alpha = 0.18f) else palette.voidBg.copy(alpha = 0.52f),
                  border = BorderStroke(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) previewAccent else palette.glassBorder
                  ),
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("bubble_style_${style.id}")
                ) {
                  Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                    Text(
                      text = style.label,
                      style = MaterialTheme.typography.labelMedium,
                      color = if (selected) previewAccent else TextSecondary,
                      fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                      maxLines = 1
                    )
                  }
                }
              }
              if (rowItems.size == 1) {
                Spacer(modifier = Modifier.weight(1f))
              }
            }
          }
        }

        // Accent Swatches
        Text("Bubble Accent", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          ChatThemeConfig.accentChoices.forEach { hex ->
            val selected = accentHex == hex
            Box(
              modifier = Modifier
                .size(48.dp)
                .clickable { accentHex = hex },
              contentAlignment = Alignment.Center
            ) {
              Box(
                modifier = Modifier
                  .size(34.dp)
                  .clip(CircleShape)
                  .background(Color(hex))
                  .border(
                    if (selected) 2.5.dp else 1.dp,
                    if (selected) TextPrimary else Color.Transparent,
                    CircleShape
                  )
              )
            }
          }
        }

        // Only for Me vs For Both of Us Toggle
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = palette.voidBg.copy(alpha = 0.55f),
          border = BorderStroke(0.75.dp, if (forBothOfUs) VaultEmerald.copy(alpha = 0.5f) else palette.glassBorder),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
              Text(
                text = if (forBothOfUs) "For Both of Us" else "Only for Me",
                style = MaterialTheme.typography.titleSmall,
                color = if (forBothOfUs) VaultEmerald else TextPrimary
              )
              Text(
                text = if (forBothOfUs) {
                  "Sends an encrypted theme event to sync both phones"
                } else {
                  "Saved strictly on this device"
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextTertiary
              )
            }
            Switch(
              checked = forBothOfUs,
              onCheckedChange = { forBothOfUs = it },
              colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = VaultEmerald),
              modifier = Modifier.testTag("wallpaper_both_toggle")
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onApply(previewConfig, forBothOfUs)
        },
        colors = ButtonDefaults.buttonColors(containerColor = previewAccent, contentColor = ObsidianVoid),
        modifier = Modifier.testTag("wallpaper_apply_button")
      ) {
        Text("Apply")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel", color = TextSecondary)
      }
    }
  )
}

/**
 * Voluntary one-tap Mood Vibe Bar. Strictly NO automatic presence or last-seen tracking.
 */
@Composable
fun MoodVibeBar(
  activeMood: VoluntaryMoodVibe,
  onSelectMood: (VoluntaryMoodVibe) -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = VaultTheme.palette
  val view = LocalView.current

  Column(modifier = modifier.fillMaxWidth()) {
    LazyRow(
      contentPadding = PaddingValues(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      items(
        items = VoluntaryMoodVibe.entries.filter { it != VoluntaryMoodVibe.NONE },
        key = { it.id }
      ) { vibe ->
        val selected = activeMood == vibe
        Surface(
          onClick = {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onSelectMood(if (selected) VoluntaryMoodVibe.NONE else vibe)
          },
          shape = CircleShape,
          color = if (selected) palette.accent.copy(alpha = 0.2f) else palette.surfaceElevated.copy(alpha = 0.65f),
          border = BorderStroke(1.dp, if (selected) palette.accent else palette.glassBorder),
          modifier = Modifier
            .height(36.dp)
            .testTag("mood_vibe_${vibe.id}")
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
          ) {
            Text(vibe.emoji, fontSize = 14.sp)
            Text(
              text = vibe.label,
              style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
              ),
              color = if (selected) palette.accent else TextSecondary
            )
          }
        }
      }
    }
  }
}

/**
 * Combined Roman Urdu "Masti / Vibe Deck" dialog with 3 anti-boredom tools:
 * 1. Roman Urdu Question & Truth-or-Dare Deck (4 categories + shuffle animation)
 * 2. Rapid Fire "This or That" Quick Polls
 * 3. Secret Scratch-to-Reveal Note composer
 */
@Composable
fun MastiDeckDialog(
  onSendCard: (MastiCard) -> Unit,
  onSendPoll: (RapidFirePoll) -> Unit,
  onSendSecretNote: (String) -> Unit,
  onDismiss: () -> Unit
) {
  val palette = VaultTheme.palette
  val view = LocalView.current
  var activeTab by remember { mutableIntStateOf(0) } // 0 Deck, 1 Rapid Fire, 2 Secret Note
  var selectedCategory by remember { mutableStateOf(MastiCategory.ROMANTIC) }
  var currentCard by remember {
    mutableStateOf(MastiDeckCatalog.byCategory(MastiCategory.ROMANTIC).first())
  }
  var secretText by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = palette.surfaceElevated,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = palette.accent, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Masti & Vibe Deck", color = TextPrimary)
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        // Mode tabs
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          val tabs = listOf(
            Triple(0, "Deck", Icons.Rounded.Style),
            Triple(1, "Polls", Icons.Rounded.Poll),
            Triple(2, "Secret", Icons.Rounded.CardGiftcard)
          )
          tabs.forEach { (idx, label, icon) ->
            val selected = activeTab == idx
            Surface(
              onClick = { activeTab = idx },
              shape = RoundedCornerShape(12.dp),
              color = if (selected) palette.accent.copy(alpha = 0.2f) else palette.voidBg.copy(alpha = 0.5f),
              border = BorderStroke(1.dp, if (selected) palette.accent else palette.glassBorder),
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("masti_tab_$idx")
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
              ) {
                Icon(icon, contentDescription = null, tint = if (selected) palette.accent else TextSecondary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(label, style = MaterialTheme.typography.labelMedium, color = if (selected) palette.accent else TextSecondary)
              }
            }
          }
        }

        when (activeTab) {
          0 -> {
            // 4 Roman Urdu category chips
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(MastiCategory.entries, key = { it.id }) { cat ->
                val selected = selectedCategory == cat
                Surface(
                  onClick = {
                    selectedCategory = cat
                    currentCard = MastiDeckCatalog.randomFrom(cat)
                  },
                  shape = CircleShape,
                  color = if (selected) palette.accent.copy(alpha = 0.2f) else Color.Transparent,
                  border = BorderStroke(1.dp, if (selected) palette.accent else palette.glassBorder),
                  modifier = Modifier.height(36.dp)
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                  ) {
                    Text(cat.emoji, fontSize = 13.sp)
                    Text(cat.label, style = MaterialTheme.typography.labelSmall, color = if (selected) palette.accent else TextSecondary)
                  }
                }
              }
            }

            AnimatedContent(
              targetState = currentCard,
              transitionSpec = { (fadeIn(tween(180)) + scaleIn(tween(180), 0.94f)) togetherWith fadeOut(tween(140)) },
              label = "masti_card_shuffle"
            ) { card ->
              Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.voidBg.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.55f)),
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(min = 124.dp)
              ) {
                Column(
                  modifier = Modifier.padding(16.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.Center
                ) {
                  Text(
                    text = "${card.category.emoji} ${card.badge}",
                    style = MaterialTheme.typography.labelSmall.copy(
                      fontFamily = JetBrainsMonoFamily,
                      fontWeight = FontWeight.Bold
                    ),
                    color = palette.accent
                  )
                  Spacer(modifier = Modifier.height(10.dp))
                  Text(
                    text = card.text,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    textAlign = TextAlign.Center
                  )
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              OutlinedButton(
                onClick = {
                  view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                  currentCard = MastiDeckCatalog.randomFrom(selectedCategory, excludeId = currentCard.id)
                },
                border = BorderStroke(1.dp, palette.glassBorder),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .testTag("masti_shuffle_button")
              ) {
                Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Next Card", color = TextPrimary)
              }

              Button(
                onClick = {
                  onSendCard(currentCard)
                  onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = ObsidianVoid),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .testTag("masti_send_card_button")
              ) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Send Card")
              }
            }
          }

          1 -> {
            Text(
              "1-tap encrypted \"This or That\" quick poll:",
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary
            )
            LazyColumn(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 220.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              items(RapidFireCatalog.all, key = { it.id }) { poll ->
                Surface(
                  onClick = {
                    onSendPoll(poll)
                    onDismiss()
                  },
                  shape = RoundedCornerShape(14.dp),
                  color = palette.voidBg.copy(alpha = 0.7f),
                  border = BorderStroke(0.75.dp, palette.glassBorder),
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("poll_pick_${poll.id}")
                ) {
                  Column(modifier = Modifier.padding(12.dp)) {
                    Text(poll.question, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                      "${poll.optionA}  vs  ${poll.optionB}",
                      style = MaterialTheme.typography.bodySmall,
                      color = palette.accent
                    )
                  }
                }
              }
            }
          }

          2 -> {
            Text(
              "Write a playful hidden note covered by a scratch/tap-to-reveal foil card:",
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary
            )
            OutlinedTextField(
              value = secretText,
              onValueChange = { secretText = it.take(160) },
              label = { Text("Secret message…") },
              maxLines = 3,
              colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = VaultAmber,
                unfocusedBorderColor = palette.glassBorder,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                cursorColor = VaultAmber
              ),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("secret_note_input")
            )
            Button(
              enabled = secretText.isNotBlank(),
              onClick = {
                onSendSecretNote(secretText)
                onDismiss()
              },
              colors = ButtonDefaults.buttonColors(containerColor = VaultAmber, contentColor = ObsidianVoid),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("secret_note_send_button")
            ) {
              Icon(Icons.Rounded.CardGiftcard, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Seal Secret Scratch Note")
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) {
        Text("Close", color = TextSecondary)
      }
    }
  )
}

/**
 * Ultra-lightweight GPU-accelerated particle burst overlay (18 particles, 750ms)
 * triggered by double-tapping a message or sending love/party emojis.
 */
@Composable
fun ParticleBurstOverlay(
  burstStyle: ParticleBurstStyle?,
  burstToken: Int,
  onBurstFinished: () -> Unit,
  modifier: Modifier = Modifier
) {
  if (burstStyle == null || burstToken == 0) return

  val progress = remember(burstToken) { Animatable(0f) }
  val seeds = remember(burstToken) {
    val rng = Random(burstToken)
    List(18) { i ->
      val angle = (i * (360f / 18f) + rng.nextFloat() * 14f) * (PI / 180.0)
      Triple(
        cos(angle).toFloat() * (0.45f + rng.nextFloat() * 0.55f),
        sin(angle).toFloat() * (0.45f + rng.nextFloat() * 0.55f) - 0.35f,
        rng.nextInt(4)
      )
    }
  }

  LaunchedEffect(burstToken) {
    progress.snapTo(0f)
    progress.animateTo(1f, tween(durationMillis = 760, easing = LinearEasing))
    onBurstFinished()
  }

  val paletteColors = remember(burstStyle) {
    when (burstStyle) {
      ParticleBurstStyle.HEARTS -> listOf(Color(0xFFF43F5E), Color(0xFFFB7185), Color(0xFFEC4899), Color(0xFFFDA4AF))
      ParticleBurstStyle.CONFETTI -> listOf(Color(0xFF22D3EE), Color(0xFFF59E0B), Color(0xFF10B981), Color(0xFFA78BFA))
      ParticleBurstStyle.SPARKLES -> listOf(Color(0xFFFDE047), Color(0xFF38BDF8), Color(0xFFFFFFFF), Color(0xFF22D3EE))
    }
  }

  Canvas(modifier = modifier.fillMaxSize()) {
    val t = progress.value
    val alpha = (1f - t * t).coerceIn(0f, 1f)
    val cx = size.width * 0.5f
    val cy = size.height * 0.58f
    val spread = size.minDimension * 0.44f

    seeds.forEach { (vx, vy, colorIdx) ->
      val px = cx + vx * spread * t
      val py = cy + vy * spread * t + (t * t * 140f)
      val r = (10f + (colorIdx % 3) * 4f) * (1f - t * 0.35f)
      drawCircle(
        color = paletteColors[colorIdx].copy(alpha = alpha),
        radius = r,
        center = Offset(px, py)
      )
    }
  }
}
