package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LooksOne
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.example.R
import com.example.core.media.StickerProcessor
import com.example.domain.model.BuiltInSticker
import com.example.domain.model.ChatMessage
import com.example.domain.model.FunGamesCatalog
import com.example.domain.model.MastiCard
import com.example.domain.model.MessageType
import com.example.domain.model.SoundEmoji
import com.example.domain.model.StickerBorderStyle
import com.example.domain.model.StickerPack
import com.example.domain.model.VaultStickerCatalog
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianGlassBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VaultAmber
import com.example.ui.theme.VaultCyan
import com.example.ui.theme.VaultEmerald
import com.example.ui.theme.VaultSlateBlue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Expressive Sound Emoji & Fun & Games mini-pack drawer docked above the chat composer.
 */
@Composable
fun SoundEmojiBar(
  silentModeEnabled: Boolean,
  onSelectEmoji: (SoundEmoji) -> Unit,
  onSendMastiCard: (MastiCard) -> Unit = {},
  modifier: Modifier = Modifier
) {
  val view = LocalView.current
  var activeTab by remember { mutableIntStateOf(0) } // 0 Sound Emojis, 1 Fun & Games

  Surface(
    color = ObsidianSurface.copy(alpha = 0.96f),
    border = BorderStroke(0.5.dp, ObsidianGlassBorder),
    modifier = modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(top = 8.dp, bottom = 10.dp)) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Row(
          modifier = Modifier.weight(1f),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          val tabs = listOf(0 to "Sound Emojis", 1 to "Fun & Games")
          tabs.forEach { (idx, title) ->
            val selected = activeTab == idx
            Surface(
              onClick = { activeTab = idx },
              shape = CircleShape,
              color = if (selected) VaultCyan.copy(alpha = 0.18f) else ObsidianSurfaceElevated.copy(alpha = 0.65f),
              border = BorderStroke(1.dp, if (selected) VaultCyan else ObsidianGlassBorder),
              modifier = Modifier
                .height(36.dp)
                .testTag(if (idx == 0) "drawer_tab_sounds" else "drawer_tab_fun_games")
            ) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                Text(
                  text = title,
                  style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                  ),
                  color = if (selected) VaultCyan else TextSecondary,
                  maxLines = 1
                )
              }
            }
          }
        }
        if (silentModeEnabled && activeTab == 0) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.Headphones,
              contentDescription = null,
              tint = VaultAmber,
              modifier = Modifier.size(12.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
              text = "HEADPHONES",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
              color = VaultAmber
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      if (activeTab == 0) {
        LazyRow(
          contentPadding = PaddingValues(horizontal = 12.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          items(SoundEmoji.entries, key = { it.id }) { emoji ->
            Surface(
              onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onSelectEmoji(emoji)
              },
              shape = RoundedCornerShape(14.dp),
              color = ObsidianSurfaceElevated.copy(alpha = 0.85f),
              border = BorderStroke(1.dp, ObsidianGlassBorder),
              modifier = Modifier
                .height(54.dp)
                .testTag("sound_emoji_${emoji.id}")
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(text = emoji.glyph, fontSize = 22.sp)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = emoji.label,
                  style = MaterialTheme.typography.labelLarge,
                  color = TextPrimary
                )
              }
            }
          }
        }
      } else {
        LazyRow(
          contentPadding = PaddingValues(horizontal = 12.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          item(key = "roll_dice") {
            FunGameChip(
              glyph = "🎲",
              label = "Roll Dice",
              sub = "1–6",
              accent = VaultCyan,
              testTag = "fun_roll_dice",
              onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onSendMastiCard(FunGamesCatalog.rollDice())
              }
            )
          }
          item(key = "flip_coin") {
            FunGameChip(
              glyph = "🪙",
              label = "Flip Coin",
              sub = "Heads/Tails",
              accent = VaultAmber,
              testTag = "fun_flip_coin",
              onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onSendMastiCard(FunGamesCatalog.flipCoin())
              }
            )
          }
          item(key = "truth") {
            FunGameChip(
              glyph = "🤫",
              label = "Truth",
              sub = "${FunGamesCatalog.truthPrompts.size} prompts",
              accent = VaultEmerald,
              testTag = "fun_truth",
              onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onSendMastiCard(FunGamesCatalog.randomTruth())
              }
            )
          }
          item(key = "dare") {
            FunGameChip(
              glyph = "⚡",
              label = "Dare",
              sub = "${FunGamesCatalog.darePrompts.size} dares",
              accent = VaultAmber,
              testTag = "fun_dare",
              onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onSendMastiCard(FunGamesCatalog.randomDare())
              }
            )
          }
          item(key = "truth_or_dare") {
            FunGameChip(
              glyph = "🎭",
              label = "Truth or Dare",
              sub = "${FunGamesCatalog.truthOrDarePrompts.size} cards",
              accent = VaultCyan,
              testTag = "fun_random_tod",
              onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onSendMastiCard(FunGamesCatalog.randomTruthOrDare())
              }
            )
          }
        }
      }
    }
  }
}

@Composable
private fun FunGameChip(
  glyph: String,
  label: String,
  sub: String,
  accent: Color,
  testTag: String,
  onClick: () -> Unit
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(14.dp),
    color = ObsidianSurfaceElevated.copy(alpha = 0.88f),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
    modifier = Modifier
      .height(54.dp)
      .testTag(testTag)
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text(text = glyph, fontSize = 22.sp)
      Spacer(modifier = Modifier.width(8.dp))
      Column {
        Text(
          text = label,
          style = MaterialTheme.typography.labelLarge,
          color = TextPrimary
        )
        Text(
          text = sub,
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
          color = accent
        )
      }
    }
  }
}

/**
 * Obsidian Glass Sticker Picker panel featuring 2 animated geometric packs + "Create Sticker from Photo".
 */
@Composable
fun StickerPickerPanel(
  customStickers: List<ChatMessage>,
  loadDecryptedBitmap: suspend (ChatMessage) -> Bitmap?,
  onSendBuiltInSticker: (BuiltInSticker) -> Unit,
  onResendCustomSticker: (ChatMessage) -> Unit,
  onCreateFromPhotoClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  var selectedPack by remember { mutableStateOf(StickerPack.FUNNY) }
  val packStickers = remember(selectedPack) { VaultStickerCatalog.byPack(selectedPack) }

  Surface(
    color = ObsidianSurface.copy(alpha = 0.98f),
    border = BorderStroke(0.5.dp, ObsidianGlassBorder),
    modifier = modifier
      .fillMaxWidth()
      .height(272.dp)
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        LazyRow(
          modifier = Modifier.weight(1f),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          items(StickerPack.entries, key = { it.id }) { pack ->
            val active = pack == selectedPack
            Surface(
              onClick = { selectedPack = pack },
              shape = CircleShape,
              color = if (active) VaultCyan.copy(alpha = 0.16f) else Color.Transparent,
              border = BorderStroke(1.dp, if (active) VaultCyan.copy(alpha = 0.65f) else ObsidianGlassBorder),
              modifier = Modifier
                .height(48.dp)
                .testTag("sticker_pack_${pack.id}")
            ) {
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
              ) {
                Text(
                  text = pack.title,
                  style = MaterialTheme.typography.labelLarge,
                  color = if (active) VaultCyan else TextSecondary,
                  maxLines = 1
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.weight(1f))

        Surface(
          onClick = onCreateFromPhotoClick,
          shape = CircleShape,
          color = VaultCyan,
          modifier = Modifier
            .height(48.dp)
            .testTag("create_photo_sticker_button")
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(
              imageVector = Icons.Rounded.AddPhotoAlternate,
              contentDescription = stringResource(R.string.sticker_create_from_photo),
              tint = ObsidianVoid,
              modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = "Photo",
              style = MaterialTheme.typography.labelLarge,
              color = ObsidianVoid
            )
          }
        }
      }

      if (selectedPack == StickerPack.CUSTOM && customStickers.isEmpty()) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
          contentAlignment = Alignment.Center
        ) {
          Text(
            text = "No custom stickers yet. Tap Photo above to crop & encrypt any photo into your sticker pack!",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            textAlign = TextAlign.Center
          )
        }
      } else {
        LazyVerticalGrid(
          columns = GridCells.Fixed(3),
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
          contentPadding = PaddingValues(bottom = 12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          if (selectedPack == StickerPack.CUSTOM) {
            items(customStickers, key = { it.id }) { item ->
              val bmp by produceState<Bitmap?>(initialValue = null, item.id) {
                value = loadDecryptedBitmap(item)
              }
              Surface(
                onClick = { onResendCustomSticker(item) },
                shape = RoundedCornerShape(16.dp),
                color = ObsidianSurfaceElevated.copy(alpha = 0.68f),
                border = BorderStroke(0.75.dp, ObsidianGlassBorder),
                modifier = Modifier
                  .aspectRatio(1.0f)
                  .testTag("custom_sticker_${item.id}")
              ) {
                val loaded = bmp
                if (loaded != null) {
                  Image(
                    bitmap = loaded.asImageBitmap(),
                    contentDescription = "Custom sticker",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().padding(6.dp).clip(RoundedCornerShape(12.dp))
                  )
                } else {
                  Box(contentAlignment = Alignment.Center) {
                    Text("✨", fontSize = 24.sp)
                  }
                }
              }
            }
          } else {
            items(packStickers, key = { it.id }) { sticker ->
              Surface(
                onClick = { onSendBuiltInSticker(sticker) },
                shape = RoundedCornerShape(16.dp),
                color = ObsidianSurfaceElevated.copy(alpha = 0.68f),
                border = BorderStroke(0.75.dp, ObsidianGlassBorder),
                modifier = Modifier
                  .aspectRatio(1.08f)
                  .testTag("sticker_item_${sticker.id}")
              ) {
                Column(
                  modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.Center
                ) {
                  BuiltInStickerArt(
                    stickerId = sticker.id,
                    size = 56.dp
                  )
                  Spacer(modifier = Modifier.height(2.dp))
                  Text(
                    text = sticker.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

/**
 * Lightweight 120Hz animated Canvas geometric sticker renderer.
 */
@Composable
fun BuiltInStickerArt(
  stickerId: String,
  size: Dp = 108.dp,
  modifier: Modifier = Modifier
) {
  val expressive = remember(stickerId) { VaultStickerCatalog.find(stickerId)?.takeIf { it.glyph.isNotEmpty() } }
  if (expressive != null) {
    val badgeColor = when (expressive.pack) {
      StickerPack.FUNNY -> VaultAmber
      StickerPack.CUTE -> Color(0xFFF43F5E)
      else -> VaultCyan
    }
    Surface(
      shape = RoundedCornerShape(size * 0.24f),
      color = ObsidianSurfaceElevated.copy(alpha = 0.92f),
      border = BorderStroke(1.25.dp, badgeColor.copy(alpha = 0.65f)),
      modifier = modifier.size(size)
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
      ) {
        Text(
          text = expressive.glyph,
          fontSize = (size.value * 0.44f).sp
        )
        if (expressive.badgeText.isNotEmpty()) {
          Text(
            text = expressive.badgeText,
            style = MaterialTheme.typography.labelSmall.copy(
              fontFamily = JetBrainsMonoFamily,
              fontWeight = FontWeight.Bold,
              fontSize = (size.value * 0.11f).coerceIn(7f, 12f).sp
            ),
            color = badgeColor,
            maxLines = 1,
            textAlign = TextAlign.Center
          )
        }
      }
    }
    return
  }

  val perf = com.example.core.perf.LocalDevicePerf.current
  val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
  val isResumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
  val pulse: Float
  val spin: Float
  if (perf.isLowRamDevice || !isResumed) {
    pulse = 1f
    spin = 0f
  } else {
    val infinite = rememberInfiniteTransition(label = "sticker_motion")
    pulse = infinite.animateFloat(
      initialValue = 0.9f,
      targetValue = 1.06f,
      animationSpec = infiniteRepeatable(
        animation = tween(1600, easing = LinearEasing),
        repeatMode = RepeatMode.Reverse
      ),
      label = "sticker_pulse"
    ).value
    spin = infinite.animateFloat(
      initialValue = 0f,
      targetValue = 360f,
      animationSpec = infiniteRepeatable(
        animation = tween(8000, easing = LinearEasing),
        repeatMode = RepeatMode.Restart
      ),
      label = "sticker_spin"
    ).value
  }

  val primary = when {
    stickerId.startsWith("glyph_") -> VaultCyan
    stickerId == "pulse_bolt" || stickerId == "pulse_star" -> VaultAmber
    stickerId == "pulse_wave" -> VaultEmerald
    else -> VaultSlateBlue
  }

  Box(
    modifier = modifier.size(size),
    contentAlignment = Alignment.Center
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val cx = this.size.width / 2f
      val cy = this.size.height / 2f
      val r = this.size.minDimension * 0.40f

      // Subtle dark obsidian backing halo
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(primary.copy(alpha = 0.24f * pulse), Color.Transparent),
          center = Offset(cx, cy),
          radius = r * 1.25f
        ),
        radius = r * 1.25f,
        center = Offset(cx, cy)
      )

      when (stickerId) {
        "glyph_shield" -> {
          val path = Path().apply {
            moveTo(cx, cy - r)
            lineTo(cx + r * 0.8f, cy - r * 0.55f)
            lineTo(cx + r * 0.65f, cy + r * 0.35f)
            lineTo(cx, cy + r * 0.95f)
            lineTo(cx - r * 0.65f, cy + r * 0.35f)
            lineTo(cx - r * 0.8f, cy - r * 0.55f)
            close()
          }
          drawPath(path, color = ObsidianSurfaceElevated)
          drawPath(path, color = primary, style = Stroke(width = r * 0.14f, cap = StrokeCap.Round))
          drawCircle(color = primary, radius = r * 0.22f * pulse, center = Offset(cx, cy))
        }
        "glyph_lock" -> {
          drawArc(
            color = primary,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(cx - r * 0.42f, cy - r * 0.78f),
            size = Size(r * 0.84f, r * 0.84f),
            style = Stroke(width = r * 0.15f, cap = StrokeCap.Round)
          )
          drawRoundRect(
            color = primary.copy(alpha = 0.2f),
            topLeft = Offset(cx - r * 0.62f, cy - r * 0.25f),
            size = Size(r * 1.24f, r * 1.0f),
            cornerRadius = CornerRadius(r * 0.22f)
          )
          drawRoundRect(
            color = primary,
            topLeft = Offset(cx - r * 0.62f, cy - r * 0.25f),
            size = Size(r * 1.24f, r * 1.0f),
            cornerRadius = CornerRadius(r * 0.22f),
            style = Stroke(width = r * 0.12f)
          )
          drawCircle(color = TextPrimary, radius = r * 0.14f, center = Offset(cx, cy + r * 0.24f))
        }
        "glyph_eye" -> {
          val eye = Path().apply {
            moveTo(cx - r * 0.95f, cy)
            quadraticTo(cx, cy - r * 0.85f, cx + r * 0.95f, cy)
            quadraticTo(cx, cy + r * 0.85f, cx - r * 0.95f, cy)
            close()
          }
          drawPath(eye, color = primary, style = Stroke(width = r * 0.12f))
          drawCircle(color = primary, radius = r * 0.25f * pulse, center = Offset(cx, cy))
          drawLine(
            color = VaultAmber,
            start = Offset(cx - r * 0.72f, cy + r * 0.62f),
            end = Offset(cx + r * 0.72f, cy - r * 0.62f),
            strokeWidth = r * 0.14f,
            cap = StrokeCap.Round
          )
        }
        "glyph_key" -> {
          drawCircle(
            color = primary,
            radius = r * 0.42f,
            center = Offset(cx - r * 0.35f, cy),
            style = Stroke(width = r * 0.14f)
          )
          drawLine(
            color = primary,
            start = Offset(cx + r * 0.08f, cy),
            end = Offset(cx + r * 0.92f, cy),
            strokeWidth = r * 0.14f,
            cap = StrokeCap.Round
          )
          drawLine(
            color = primary,
            start = Offset(cx + r * 0.62f, cy),
            end = Offset(cx + r * 0.62f, cy + r * 0.34f),
            strokeWidth = r * 0.14f,
            cap = StrokeCap.Round
          )
          drawLine(
            color = primary,
            start = Offset(cx + r * 0.86f, cy),
            end = Offset(cx + r * 0.86f, cy + r * 0.28f),
            strokeWidth = r * 0.14f,
            cap = StrokeCap.Round
          )
        }
        "glyph_burn" -> {
          val flame = Path().apply {
            moveTo(cx, cy - r * 0.95f * pulse)
            cubicTo(cx + r * 0.75f, cy - r * 0.1f, cx + r * 0.85f, cy + r * 0.85f, cx, cy + r * 0.9f)
            cubicTo(cx - r * 0.85f, cy + r * 0.85f, cx - r * 0.75f, cy - r * 0.1f, cx, cy - r * 0.95f * pulse)
            close()
          }
          drawPath(flame, color = VaultAmber.copy(alpha = 0.25f))
          drawPath(flame, color = VaultAmber, style = Stroke(width = r * 0.12f))
          drawCircle(color = primary, radius = r * 0.22f, center = Offset(cx, cy + r * 0.32f))
        }
        "glyph_node" -> {
          val p1 = Offset(cx - r * 0.65f, cy - r * 0.45f)
          val p2 = Offset(cx + r * 0.65f, cy - r * 0.45f)
          val p3 = Offset(cx, cy + r * 0.68f)
          drawLine(primary.copy(alpha = 0.7f), p1, p2, r * 0.08f)
          drawLine(primary.copy(alpha = 0.7f), p2, p3, r * 0.08f)
          drawLine(primary.copy(alpha = 0.7f), p3, p1, r * 0.08f)
          listOf(p1, p2, p3).forEach {
            drawCircle(ObsidianVoid, r * 0.24f, it)
            drawCircle(primary, r * 0.22f * pulse, it, style = Stroke(r * 0.1f))
          }
        }
        "pulse_radar" -> {
          drawCircle(primary.copy(alpha = 0.35f), r * 0.9f, Offset(cx, cy), style = Stroke(r * 0.07f))
          drawCircle(primary.copy(alpha = 0.65f), r * 0.56f, Offset(cx, cy), style = Stroke(r * 0.08f))
          drawArc(
            color = primary,
            startAngle = spin,
            sweepAngle = 72f,
            useCenter = true,
            topLeft = Offset(cx - r * 0.85f, cy - r * 0.85f),
            size = Size(r * 1.7f, r * 1.7f),
            alpha = 0.35f
          )
          drawCircle(primary, r * 0.14f, Offset(cx, cy))
        }
        "pulse_bolt" -> {
          val bolt = Path().apply {
            moveTo(cx + r * 0.18f, cy - r * 0.92f)
            lineTo(cx - r * 0.52f, cy + r * 0.08f)
            lineTo(cx + r * 0.02f, cy + r * 0.08f)
            lineTo(cx - r * 0.20f, cy + r * 0.92f)
            lineTo(cx + r * 0.54f, cy - r * 0.10f)
            lineTo(cx - r * 0.02f, cy - r * 0.10f)
            close()
          }
          drawPath(bolt, color = primary.copy(alpha = 0.25f))
          drawPath(bolt, color = primary, style = Stroke(r * 0.11f, cap = StrokeCap.Round))
        }
        "pulse_orb" -> {
          drawCircle(
            brush = Brush.radialGradient(
              colors = listOf(primary.copy(alpha = 0.9f), VaultCyan.copy(alpha = 0.15f)),
              center = Offset(cx - r * 0.2f, cy - r * 0.2f),
              radius = r * 0.9f
            ),
            radius = r * 0.72f * pulse,
            center = Offset(cx, cy)
          )
          drawArc(
            color = TextPrimary.copy(alpha = 0.7f),
            startAngle = spin,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = Offset(cx - r * 0.92f, cy - r * 0.92f),
            size = Size(r * 1.84f, r * 1.84f),
            style = Stroke(r * 0.08f, cap = StrokeCap.Round)
          )
        }
        "pulse_hex" -> {
          val hex = Path()
          for (i in 0 until 6) {
            val angle = (i * 60.0 + spin * 0.25) * PI / 180.0
            val px = cx + (r * 0.85f * cos(angle)).toFloat()
            val py = cy + (r * 0.85f * sin(angle)).toFloat()
            if (i == 0) hex.moveTo(px, py) else hex.lineTo(px, py)
          }
          hex.close()
          drawPath(hex, color = primary.copy(alpha = 0.18f))
          drawPath(hex, color = primary, style = Stroke(r * 0.12f))
          drawCircle(VaultCyan, r * 0.22f * pulse, Offset(cx, cy))
        }
        "pulse_wave" -> {
          val bars = listOf(0.32f, 0.72f, 0.95f, 0.54f, 0.82f, 0.42f)
          val spacing = (r * 1.7f) / bars.size
          val startX = cx - r * 0.72f
          bars.forEachIndexed { idx, h ->
            val modH = (h * (if (idx % 2 == 0) pulse else (2f - pulse))).coerceIn(0.2f, 1.0f)
            val bh = r * 1.4f * modH
            drawLine(
              color = primary,
              start = Offset(startX + idx * spacing, cy - bh / 2f),
              end = Offset(startX + idx * spacing, cy + bh / 2f),
              strokeWidth = r * 0.16f,
              cap = StrokeCap.Round
            )
          }
        }
        else -> {
          val star = Path()
          for (i in 0 until 8) {
            val rad = if (i % 2 == 0) r * 0.9f * pulse else r * 0.36f
            val angle = (i * 45.0 - 90.0 + spin * 0.2) * PI / 180.0
            val px = cx + (rad * cos(angle)).toFloat()
            val py = cy + (rad * sin(angle)).toFloat()
            if (i == 0) star.moveTo(px, py) else star.lineTo(px, py)
          }
          star.close()
          drawPath(star, color = primary.copy(alpha = 0.28f))
          drawPath(star, color = primary, style = Stroke(r * 0.1f))
        }
      }
    }
  }
}

/**
 * Dialog for previewing a photo cropped into an encrypted rounded Obsidian sticker before sending.
 */
@Composable
fun StickerCreatorDialog(
  sourceUri: Uri,
  onDismiss: () -> Unit,
  onConfirmSend: (StickerBorderStyle) -> Unit
) {
  val context = LocalContext.current
  var selectedBorder by remember { mutableStateOf(StickerBorderStyle.CYAN_GLOW) }
  var isSaving by remember { mutableStateOf(false) }

  val previewBitmap by produceState<Bitmap?>(initialValue = null, sourceUri, selectedBorder) {
    value = withContext(Dispatchers.IO) {
      runCatching {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(sourceUri)?.use { input ->
          BitmapFactory.decodeStream(input, null, boundsOpts)
        }
        val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight).coerceAtLeast(1)
        var sample = 1
        while (maxDim / sample > 768) {
          sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
          inSampleSize = sample
          inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        context.contentResolver.openInputStream(sourceUri)?.use { input ->
          val raw = BitmapFactory.decodeStream(input, null, decodeOpts) ?: return@use null
          val rendered = StickerProcessor.renderRoundedSticker(raw, selectedBorder)
          raw.recycle()
          rendered
        }
      }.getOrNull()
    }
  }

  AlertDialog(
    onDismissRequest = { if (!isSaving) onDismiss() },
    containerColor = ObsidianSurfaceElevated,
    title = {
      Text(stringResource(R.string.sticker_create_from_photo), color = TextPrimary)
    },
    text = {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
      ) {
        Box(
          modifier = Modifier
            .size(184.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(ObsidianVoid),
          contentAlignment = Alignment.Center
        ) {
          val bmp = previewBitmap
          if (bmp != null) {
            Image(
              bitmap = bmp.asImageBitmap(),
              contentDescription = "Sticker crop preview",
              contentScale = ContentScale.Fit,
              modifier = Modifier.fillMaxSize()
            )
          } else {
            CircularProgressIndicator(color = VaultCyan, modifier = Modifier.size(28.dp))
          }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          StickerBorderStyle.entries.forEach { style ->
            val selected = style == selectedBorder
            val swatch = when (style) {
              StickerBorderStyle.CYAN_GLOW -> VaultCyan
              StickerBorderStyle.EMERALD_RING -> VaultEmerald
              StickerBorderStyle.OBSIDIAN_EDGE -> TextPrimary
              StickerBorderStyle.AMBER_GOLD -> VaultAmber
            }
            Surface(
              onClick = { selectedBorder = style },
              shape = RoundedCornerShape(10.dp),
              color = if (selected) swatch.copy(alpha = 0.2f) else ObsidianVoid.copy(alpha = 0.5f),
              border = BorderStroke(1.dp, if (selected) swatch else ObsidianGlassBorder),
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
            ) {
              Box(contentAlignment = Alignment.Center) {
                Text(
                  text = style.label.substringBefore(" "),
                  style = MaterialTheme.typography.labelSmall,
                  color = if (selected) swatch else TextSecondary
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
          text = "Cropped & encrypted with AES-256-GCM before storing or sending.",
          style = MaterialTheme.typography.bodySmall,
          color = TextTertiary,
          textAlign = TextAlign.Center
        )
      }
    },
    confirmButton = {
      TextButton(
        enabled = !isSaving && previewBitmap != null,
        onClick = {
          isSaving = true
          onConfirmSend(selectedBorder)
        },
        modifier = Modifier.testTag("sticker_creator_send_button")
      ) {
        Text(
          text = if (isSaving) "Encrypting…" else "Encrypt & Send",
          color = VaultCyan
        )
      }
    },
    dismissButton = {
      TextButton(enabled = !isSaving, onClick = onDismiss) {
        Text(stringResource(R.string.settings_cancel), color = TextSecondary)
      }
    }
  )
}

/**
 * Compact 120Hz Canvas waveform strip for live voice recording & voice note message bubbles.
 */
@Composable
fun WaveformStrip(
  samples: List<Float>,
  activeColor: Color = VaultCyan,
  inactiveColor: Color = activeColor.copy(alpha = 0.35f),
  isActive: Boolean = false,
  modifier: Modifier = Modifier
) {
  val bars = if (samples.isEmpty()) {
    listOf(0.2f, 0.38f, 0.6f, 0.45f, 0.8f, 0.5f, 0.3f, 0.68f, 0.42f, 0.76f, 0.35f, 0.55f, 0.28f, 0.62f, 0.4f, 0.52f)
  } else {
    samples
  }

  Canvas(
    modifier = modifier
      .fillMaxWidth()
      .height(26.dp)
  ) {
    val count = bars.size.coerceAtLeast(1)
    val step = size.width / count
    val barWidth = (step * 0.56f).coerceIn(2.dp.toPx(), 5.dp.toPx())
    val midY = size.height / 2f

    bars.forEachIndexed { idx, amp ->
      val normalized = amp.coerceIn(0.12f, 1.0f)
      val barH = size.height * normalized
      val x = idx * step + step / 2f
      drawLine(
        color = if (isActive) activeColor else inactiveColor,
        start = Offset(x, midY - barH / 2f),
        end = Offset(x, midY + barH / 2f),
        strokeWidth = barWidth,
        cap = StrokeCap.Round
      )
    }
  }
}

/**
 * Interactive lightweight Canvas waveform seekbar supporting tap & drag scrubbing.
 * Keeps allocation near zero for smooth 60fps playback on 2GB-3GB RAM phones.
 */
@Composable
fun VoiceWaveformSeekbar(
  samples: List<Float>,
  progress: Float,
  activeColor: Color = VaultCyan,
  inactiveColor: Color = activeColor.copy(alpha = 0.28f),
  onSeekFraction: (Float) -> Unit,
  modifier: Modifier = Modifier
) {
  val bars = remember(samples) {
    if (samples.isEmpty()) {
      listOf(0.2f, 0.38f, 0.6f, 0.45f, 0.8f, 0.5f, 0.3f, 0.68f, 0.42f, 0.76f, 0.35f, 0.55f, 0.28f, 0.62f, 0.4f, 0.52f)
    } else {
      samples
    }
  }
  val clampedProgress = progress.coerceIn(0f, 1f)

  Canvas(
    modifier = modifier
      .fillMaxWidth()
      .height(30.dp)
      .pointerInput(Unit) {
        detectTapGestures { offset ->
          if (size.width > 0) {
            onSeekFraction((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
          }
        }
      }
      .pointerInput(Unit) {
        detectHorizontalDragGestures { change, _ ->
          change.consume()
          if (size.width > 0) {
            onSeekFraction((change.position.x / size.width.toFloat()).coerceIn(0f, 1f))
          }
        }
      }
  ) {
    val count = bars.size.coerceAtLeast(1)
    val step = size.width / count
    val barWidth = (step * 0.56f).coerceIn(2.dp.toPx(), 5.dp.toPx())
    val midY = size.height / 2f
    val playheadX = size.width * clampedProgress

    bars.forEachIndexed { idx, amp ->
      val normalized = amp.coerceIn(0.14f, 1.0f)
      val barH = size.height * normalized * 0.86f
      val x = idx * step + step / 2f
      val barFraction = (idx + 0.5f) / count.toFloat()
      drawLine(
        color = if (barFraction <= clampedProgress) activeColor else inactiveColor,
        start = Offset(x, midY - barH / 2f),
        end = Offset(x, midY + barH / 2f),
        strokeWidth = barWidth,
        cap = StrokeCap.Round
      )
    }

    drawCircle(
      color = activeColor,
      radius = 4.5.dp.toPx(),
      center = Offset(playheadX.coerceIn(4.5.dp.toPx(), size.width - 4.5.dp.toPx()), midY)
    )
  }
}

/**
 * Full-screen hardware-protected (FLAG_SECURE) viewer for View-Once photos/videos.
 * Automatically shreds the local `.vcb` ciphertext blob when dismissed.
 */
@Composable
fun ViewOnceMediaDialog(
  message: ChatMessage,
  loadDecryptedBitmap: suspend (ChatMessage) -> Bitmap?,
  onCloseAndShred: () -> Unit
) {
  val bitmap by produceState<Bitmap?>(initialValue = null, message.id) {
    value = loadDecryptedBitmap(message)
  }

  Dialog(
    onDismissRequest = onCloseAndShred,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(ObsidianVoid)
        .clickable(onClick = onCloseAndShred)
    ) {
      if (message.type == MessageType.PHOTO) {
        val bmp = bitmap
        if (bmp != null) {
          Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = "View-once decrypted photo",
            contentScale = ContentScale.Fit,
            modifier = Modifier
              .fillMaxSize()
              .padding(16.dp)
          )
        } else {
          CircularProgressIndicator(
            color = VaultCyan,
            modifier = Modifier.align(Alignment.Center)
          )
        }
      } else {
        Column(
          modifier = Modifier
            .align(Alignment.Center)
            .padding(32.dp),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          Icon(
            imageVector = Icons.Rounded.Videocam,
            contentDescription = null,
            tint = VaultCyan,
            modifier = Modifier.size(64.dp)
          )
          Spacer(modifier = Modifier.height(14.dp))
          Text(
            text = "Encrypted View-Once Video",
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "Decrypted in volatile memory · ${message.mediaMimeType ?: "video/mp4"}. Closing shreds this file permanently.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center
          )
        }
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .align(Alignment.TopCenter)
          .padding(horizontal = 16.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        VaultBadge(
          label = "VIEW ONCE · AUTO-SHRED ON CLOSE",
          icon = Icons.Rounded.LooksOne,
          tint = VaultAmber
        )
        IconButton(
          onClick = onCloseAndShred,
          modifier = Modifier
            .border(1.dp, ObsidianGlassBorder, CircleShape)
            .background(ObsidianSurfaceElevated.copy(alpha = 0.7f), CircleShape)
            .testTag("view_once_close_button")
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "Close and shred",
            tint = TextPrimary
          )
        }
      }
    }
  }
}
