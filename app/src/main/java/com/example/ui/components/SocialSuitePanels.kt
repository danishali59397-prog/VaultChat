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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
 * Lightweight GPU-accelerated wallpaper backdrop for ChatDetailScreen.
 * Uses flat color / simple Canvas patterns or a downsampled RGB_565 gallery bitmap.
 */
@Composable
fun ChatWallpaperLayer(
  config: ChatThemeConfig,
  wallpaperBitmap: Bitmap?,
  modifier: Modifier = Modifier
) {
  val perf = LocalDevicePerf.current
  val primary = remember(config.wallpaper.primaryHex) { Color(config.wallpaper.primaryHex) }
  val secondary = remember(config.wallpaper.secondaryHex) { Color(config.wallpaper.secondaryHex) }
  val accent = remember(config.bubbleAccentHex) { Color(config.bubbleAccentHex) }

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
          .background(Color.Black.copy(alpha = 0.56f))
      )
    } else if (perf.enableRichShadowsAndGradients && config.wallpaper != ChatWallpaperPreset.AMOLED_PURE) {
      val brush = remember(primary, secondary) {
        Brush.verticalGradient(colors = listOf(primary, secondary, primary))
      }
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(brush)
      )
    } else {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(primary)
      )
    }

    if (config.wallpaper.patternType != "none" && config.wallpaper.patternType != "photo") {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        when (config.wallpaper.patternType) {
          "dots" -> {
            val step = 56f
            var y = 24f
            while (y < h) {
              var x = 24f
              while (x < w) {
                drawCircle(
                  color = accent.copy(alpha = 0.08f),
                  radius = 3.2f,
                  center = Offset(x, y)
                )
                x += step
              }
              y += step
            }
          }
          "grid" -> {
            val step = 88f
            var x = 0f
            while (x < w) {
              drawLine(accent.copy(alpha = 0.06f), Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
              x += step
            }
            var y = 0f
            while (y < h) {
              drawLine(accent.copy(alpha = 0.06f), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
              y += step
            }
          }
          "waves" -> {
            for (i in 1..5) {
              drawCircle(
                color = accent.copy(alpha = 0.06f),
                radius = w * (0.28f + i * 0.16f),
                center = Offset(w * 0.85f, h * 0.18f),
                style = Stroke(width = 2f)
              )
            }
          }
          "glow" -> {
            drawCircle(
              color = accent.copy(alpha = 0.10f),
              radius = w * 0.55f,
              center = Offset(w * 0.15f, h * 0.25f)
            )
            drawCircle(
              color = Color(0xFFF59E0B).copy(alpha = 0.06f),
              radius = w * 0.45f,
              center = Offset(w * 0.85f, h * 0.78f)
            )
          }
          "stars" -> {
            val rng = Random(42)
            repeat(28) {
              val sx = rng.nextFloat() * w
              val sy = rng.nextFloat() * h
              drawCircle(
                color = Color.White.copy(alpha = 0.14f + rng.nextFloat() * 0.16f),
                radius = 1.6f + rng.nextFloat() * 2.2f,
                center = Offset(sx, sy)
              )
            }
          }
        }
      }
    }
  }
}

/**
 * Dialog to customize per-chat wallpaper, bubble style, accent color, and gallery photo
 * with "Only for Me" vs "For Both of Us" encrypted sync toggle.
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
  var forBothOfUs by remember(currentConfig) { mutableStateOf(currentConfig.sharedForBoth) }
  val previewAccent = Color(accentHex)

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = palette.surfaceElevated,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Palette, contentDescription = null, tint = previewAccent, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Chat Wallpaper & Theme", color = TextPrimary)
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        // Live mini preview
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = Color(wallpaper.primaryHex),
          border = BorderStroke(1.dp, previewAccent.copy(alpha = 0.4f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Surface(
              shape = RoundedCornerShape(bubbleStyle.cornerDp.dp),
              color = palette.surface.copy(alpha = 0.9f),
              border = BorderStroke(0.75.dp, palette.glassBorder)
            ) {
              Text(
                "Salam! Kya scene hai?",
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
              )
            }
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
              Surface(
                shape = RoundedCornerShape(bubbleStyle.cornerDp.dp),
                color = if (bubbleStyle == ChatBubbleStyle.NEON_OUTLINE) Color.Transparent else previewAccent.copy(alpha = 0.24f),
                border = BorderStroke(
                  if (bubbleStyle == ChatBubbleStyle.NEON_OUTLINE) 1.5.dp else 0.9.dp,
                  previewAccent.copy(alpha = 0.85f)
                )
              ) {
                Text(
                  "${wallpaper.label} · ${bubbleStyle.label}",
                  style = MaterialTheme.typography.bodySmall,
                  color = TextPrimary,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
              }
            }
          }
        }

        // Wallpaper Presets
        Text("Wallpaper", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(
            items = ChatWallpaperPreset.entries.filter { it != ChatWallpaperPreset.GALLERY_PHOTO },
            key = { it.id }
          ) { preset ->
            val selected = wallpaper == preset
            Surface(
              onClick = { wallpaper = preset },
              shape = RoundedCornerShape(12.dp),
              color = Color(preset.primaryHex),
              border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) previewAccent else palette.glassBorder),
              modifier = Modifier
                .size(width = 72.dp, height = 54.dp)
                .testTag("wallpaper_preset_${preset.id}")
            ) {
              Box(contentAlignment = Alignment.Center) {
                Text(
                  text = preset.label,
                  style = MaterialTheme.typography.labelSmall,
                  color = if (selected) previewAccent else TextPrimary,
                  maxLines = 1
                )
              }
            }
          }
        }

        OutlinedButton(
          onClick = onPickGalleryPhoto,
          border = BorderStroke(1.dp, previewAccent.copy(alpha = 0.55f)),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("wallpaper_pick_gallery")
        ) {
          Icon(Icons.Rounded.Image, contentDescription = null, tint = previewAccent, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            if (pendingPhotoUri != null) "Gallery Photo Selected ✓" else "Choose Gallery Photo",
            color = previewAccent
          )
        }

        // Bubble Styles
        Text("Bubble Style", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          ChatBubbleStyle.entries.forEach { style ->
            val selected = bubbleStyle == style
            Surface(
              onClick = { bubbleStyle = style },
              shape = RoundedCornerShape(10.dp),
              color = if (selected) previewAccent.copy(alpha = 0.18f) else palette.voidBg.copy(alpha = 0.5f),
              border = BorderStroke(1.dp, if (selected) previewAccent else palette.glassBorder),
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("bubble_style_${style.id}")
            ) {
              Box(contentAlignment = Alignment.Center) {
                Text(
                  text = style.label,
                  style = MaterialTheme.typography.labelMedium,
                  color = if (selected) previewAccent else TextSecondary
                )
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
                .size(36.dp)
                .clip(CircleShape)
                .background(Color(hex))
                .border(if (selected) 2.5.dp else 1.dp, if (selected) TextPrimary else Color.Transparent, CircleShape)
                .clickable { accentHex = hex }
            )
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
          onApply(
            currentConfig.copy(
              wallpaper = wallpaper,
              bubbleStyle = bubbleStyle,
              bubbleAccentHex = accentHex,
              sharedForBoth = forBothOfUs
            ),
            forBothOfUs
          )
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
