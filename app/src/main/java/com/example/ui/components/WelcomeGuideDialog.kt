package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VaultAmber
import com.example.ui.theme.VaultCrimson
import com.example.ui.theme.VaultEmerald
import com.example.ui.theme.VaultSlateBlue
import com.example.ui.theme.VaultTheme

@Composable
fun WelcomeGuideDialog(
  onDismiss: () -> Unit
) {
  val palette = VaultTheme.palette
  val scrollState = rememberScrollState()

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = palette.surfaceElevated,
      border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.38f)),
      tonalElevation = 8.dp,
      modifier = Modifier
        .fillMaxWidth(0.92f)
        .heightIn(max = 620.dp)
        .testTag("welcome_guide_dialog")
    ) {
      Column(modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Welcome to VaultChat",
              style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
              color = TextPrimary
            )
            Text(
              text = "A quick guide to your private features",
              style = MaterialTheme.typography.bodySmall,
              color = TextTertiary
            )
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("welcome_guide_close_button")
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = "Close welcome guide",
              tint = TextSecondary,
              modifier = Modifier.size(20.dp)
            )
          }
        }

        Column(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f, fill = false)
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          WelcomeFeatureItem(
            icon = Icons.Rounded.Vibration,
            tint = VaultCrimson,
            title = "Shake to Close",
            description = "Shake your phone quickly anytime to lock and close the app instantly."
          )
          WelcomeFeatureItem(
            icon = Icons.Rounded.Key,
            tint = VaultAmber,
            title = "Real PIN & Fake PIN",
            description = "Use your real PIN to open your private chats, or set a Fake PIN to open an empty decoy screen if someone asks to check your phone."
          )
          WelcomeFeatureItem(
            icon = Icons.Rounded.EnhancedEncryption,
            tint = VaultEmerald,
            title = "Private & Encrypted",
            description = "All messages, photos, and voice notes are end-to-end encrypted — no last seen, no online status."
          )
          WelcomeFeatureItem(
            icon = Icons.Rounded.Router,
            tint = palette.accent,
            title = "Direct P2P & Offline Relay",
            description = "Chats connect directly phone-to-phone when possible, and automatically use the encrypted Relay queue when offline."
          )
          WelcomeFeatureItem(
            icon = Icons.Rounded.Timer,
            tint = VaultSlateBlue,
            title = "Disappearing Messages & Media Safety",
            description = "Set auto-delete timers per chat, customize chat themes, and keep notifications private."
          )
        }

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.End
        ) {
          TextButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("welcome_guide_cancel_button")
          ) {
            Text(text = "Cancel", color = TextSecondary)
          }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = onDismiss,
            colors = ButtonDefaults.buttonColors(
              containerColor = palette.accent,
              contentColor = ObsidianVoid
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.testTag("welcome_guide_got_it_button")
          ) {
            Text(
              text = "Got it",
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
            )
          }
        }
      }
    }
  }
}

@Composable
private fun WelcomeFeatureItem(
  icon: ImageVector,
  tint: Color,
  title: String,
  description: String
) {
  val palette = VaultTheme.palette
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = palette.voidBg.copy(alpha = 0.55f),
    border = BorderStroke(0.75.dp, palette.glassBorder),
    modifier = Modifier.fillMaxWidth()
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      verticalAlignment = Alignment.Top
    ) {
      Box(
        modifier = Modifier
          .size(38.dp)
          .clip(CircleShape)
          .background(tint.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = tint,
          modifier = Modifier.size(20.dp)
        )
      }
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
          color = TextPrimary
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
          text = description,
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary
        )
      }
    }
  }
}
