package com.example.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.model.MastiCard
import com.example.domain.model.RapidFirePoll
import com.example.domain.model.SecretNotePayload
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VaultAmber
import com.example.ui.theme.VaultEmerald
import com.example.ui.theme.VaultTheme

/**
 * Interactive Roman Urdu Masti / Vibe Deck card inside the encrypted chat thread.
 */
@Composable
fun MastiCardBubble(
  card: MastiCard,
  accentColor: Color,
  onReplyToCard: () -> Unit,
  onShuffleNext: () -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = VaultTheme.palette
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = palette.voidBg.copy(alpha = 0.88f),
    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.6f)),
    modifier = modifier.widthIn(min = 230.dp, max = 300.dp)
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Text(
          text = "${card.category.emoji} ${card.badge}",
          style = MaterialTheme.typography.labelSmall.copy(
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.Bold
          ),
          color = accentColor
        )
      }
      Spacer(modifier = Modifier.height(10.dp))
      Text(
        text = card.text,
        style = MaterialTheme.typography.titleMedium,
        color = TextPrimary,
        textAlign = TextAlign.Center
      )
      Spacer(modifier = Modifier.height(12.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Surface(
          onClick = onShuffleNext,
          shape = RoundedCornerShape(10.dp),
          color = palette.surfaceElevated,
          border = BorderStroke(0.75.dp, palette.glassBorder),
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
          ) {
            Icon(Icons.Rounded.Shuffle, contentDescription = "Next card", tint = TextSecondary, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Next", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
          }
        }
        Surface(
          onClick = onReplyToCard,
          shape = RoundedCornerShape(10.dp),
          color = accentColor.copy(alpha = 0.18f),
          border = BorderStroke(0.75.dp, accentColor.copy(alpha = 0.65f)),
          modifier = Modifier
            .weight(1.3f)
            .height(48.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
          ) {
            Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = "Reply to this card", tint = accentColor, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Reply to This", style = MaterialTheme.typography.labelMedium, color = accentColor)
          }
        }
      }
    }
  }
}

/**
 * 1-tap encrypted "This or That" Rapid Fire Poll card with animated progress fill.
 */
@Composable
fun RapidFirePollBubble(
  poll: RapidFirePoll,
  accentColor: Color,
  onVote: (Int) -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = VaultTheme.palette
  val view = LocalView.current
  val totalVotes = (if (poll.myVote >= 0) 1 else 0) + (if (poll.peerVote >= 0) 1 else 0)
  val votesA = (if (poll.myVote == 0) 1 else 0) + (if (poll.peerVote == 0) 1 else 0)
  val votesB = (if (poll.myVote == 1) 1 else 0) + (if (poll.peerVote == 1) 1 else 0)
  val fracA by animateFloatAsState(
    targetValue = if (totalVotes == 0) 0f else votesA.toFloat() / totalVotes,
    animationSpec = spring(stiffness = 380f),
    label = "poll_frac_a"
  )
  val fracB by animateFloatAsState(
    targetValue = if (totalVotes == 0) 0f else votesB.toFloat() / totalVotes,
    animationSpec = spring(stiffness = 380f),
    label = "poll_frac_b"
  )

  Column(
    modifier = modifier.widthIn(min = 230.dp, max = 290.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = VaultAmber, modifier = Modifier.size(15.dp))
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = "RAPID FIRE · THIS OR THAT",
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
        color = VaultAmber
      )
    }
    Text(poll.question, style = MaterialTheme.typography.titleSmall, color = TextPrimary)

    PollOptionBar(
      label = poll.optionA,
      selected = poll.myVote == 0,
      fillFraction = fracA,
      showCount = totalVotes > 0,
      count = votesA,
      accent = accentColor,
      onClick = {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        onVote(0)
      }
    )
    PollOptionBar(
      label = poll.optionB,
      selected = poll.myVote == 1,
      fillFraction = fracB,
      showCount = totalVotes > 0,
      count = votesB,
      accent = accentColor,
      onClick = {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        onVote(1)
      }
    )
  }
}

@Composable
private fun PollOptionBar(
  label: String,
  selected: Boolean,
  fillFraction: Float,
  showCount: Boolean,
  count: Int,
  accent: Color,
  onClick: () -> Unit
) {
  val palette = VaultTheme.palette
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(12.dp),
    color = palette.voidBg.copy(alpha = 0.65f),
    border = BorderStroke(if (selected) 1.25.dp else 0.75.dp, if (selected) accent else palette.glassBorder),
    modifier = Modifier
      .fillMaxWidth()
      .height(48.dp)
  ) {
    Box(modifier = Modifier.fillMaxWidth()) {
      if (fillFraction > 0f) {
        Box(
          modifier = Modifier
            .fillMaxWidth(fillFraction)
            .height(48.dp)
            .background(accent.copy(alpha = if (selected) 0.28f else 0.14f))
        )
      }
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .height(48.dp)
          .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (selected) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
          }
          Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) TextPrimary else TextSecondary
          )
        }
        if (showCount) {
          Text(
            text = "$count",
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
            color = accent
          )
        }
      }
    }
  }
}

/**
 * Playful encrypted Secret Scratch-to-Reveal Note.
 * Supports either tapping or swiping/scratching across the metallic foil to reveal.
 */
@Composable
fun SecretScratchNoteBubble(
  note: SecretNotePayload,
  onReveal: () -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = VaultTheme.palette
  val view = LocalView.current
  var scratchAccum by remember { mutableFloatStateOf(0f) }

  AnimatedContent(
    targetState = note.revealed,
    transitionSpec = { (fadeIn(tween(240)) + scaleIn(tween(240), 0.92f)) togetherWith fadeOut(tween(180)) },
    label = "secret_scratch_reveal",
    modifier = modifier.widthIn(min = 210.dp, max = 280.dp)
  ) { revealed ->
    if (revealed) {
      Column(
        modifier = Modifier
          .clip(RoundedCornerShape(14.dp))
          .background(VaultAmber.copy(alpha = 0.14f))
          .padding(12.dp)
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Rounded.CardGiftcard, contentDescription = null, tint = VaultAmber, modifier = Modifier.size(15.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "SECRET REVEALED",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
            color = VaultAmber
          )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = note.secretText,
          style = MaterialTheme.typography.bodyLarge,
          color = TextPrimary
        )
      }
    } else {
      val foilBrush = remember {
        Brush.linearGradient(
          colors = listOf(Color(0xFF3A3F4B), Color(0xFF6B7280), Color(0xFF374151), Color(0xFF9CA3AF))
        )
      }
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(68.dp)
          .clip(RoundedCornerShape(14.dp))
          .background(foilBrush)
          .pointerInput(Unit) {
            detectHorizontalDragGestures { _, dragAmount ->
              scratchAccum += kotlin.math.abs(dragAmount)
              if (scratchAccum > 90f) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onReveal()
              }
            }
          }
          .clickable {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onReveal()
          }
          .testTag("secret_foil_card"),
        contentAlignment = Alignment.Center
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier
            .clip(CircleShape)
            .background(palette.voidBg.copy(alpha = 0.72f))
            .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
          Icon(Icons.Rounded.CardGiftcard, contentDescription = null, tint = VaultAmber, modifier = Modifier.size(16.dp))
          Text(
            text = note.hint,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = VaultAmber
          )
        }
      }
    }
  }
}

/**
 * Centered pill notifying that an encrypted shared wallpaper/theme control event was applied.
 */
@Composable
fun ThemeEventPill(
  text: String,
  modifier: Modifier = Modifier
) {
  val palette = VaultTheme.palette
  Box(
    modifier = modifier.fillMaxWidth(),
    contentAlignment = Alignment.Center
  ) {
    Surface(
      shape = CircleShape,
      color = palette.surfaceElevated.copy(alpha = 0.85f),
      border = BorderStroke(0.75.dp, VaultEmerald.copy(alpha = 0.4f))
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Icon(Icons.Rounded.Palette, contentDescription = null, tint = VaultEmerald, modifier = Modifier.size(14.dp))
        Text(
          text = text,
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary
        )
      }
    }
  }
}
