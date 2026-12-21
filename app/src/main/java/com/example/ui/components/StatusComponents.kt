package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.model.VaultStatusUpdate
import com.example.ui.theme.BubbleAccentPreset
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VaultAmber
import com.example.ui.theme.VaultCrimson
import com.example.ui.theme.VaultTheme

@Composable
fun StatusStripRow(
  statuses: List<VaultStatusUpdate>,
  onAddStatus: () -> Unit,
  onViewStatus: (VaultStatusUpdate) -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = VaultTheme.palette
  LazyRow(
    modifier = modifier.fillMaxWidth(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    item(key = "add_status") {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
          .width(64.dp)
          .clickable(onClick = onAddStatus)
          .testTag("status_add_button")
      ) {
        Box(
          modifier = Modifier
            .size(54.dp)
            .clip(CircleShape)
            .background(palette.surfaceElevated)
            .border(1.5.dp, palette.accent.copy(alpha = 0.6f), CircleShape),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = "Post 24h status",
            tint = palette.accent,
            modifier = Modifier.size(24.dp)
          )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = "My Status",
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }

    items(statuses, key = { it.id }) { status ->
      val ringColor = BubbleAccentPreset.fromId(status.accentKey).color
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
          .width(64.dp)
          .clickable { onViewStatus(status) }
          .testTag("status_item_${status.id}")
      ) {
        Box(
          modifier = Modifier
            .size(54.dp)
            .clip(CircleShape)
            .border(2.dp, ringColor, CircleShape)
            .padding(3.dp),
          contentAlignment = Alignment.Center
        ) {
          VaultAvatar(
            alias = status.authorAlias,
            vaultId = status.authorVaultId,
            size = 46.dp
          )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = status.authorAlias.substringBefore(" "),
          style = MaterialTheme.typography.labelSmall,
          color = TextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
  }
}

@Composable
fun StatusComposerDialog(
  onDismiss: () -> Unit,
  onPost: (String, String) -> Unit
) {
  val palette = VaultTheme.palette
  var text by remember { mutableStateOf("") }
  var selectedAccent by remember { mutableStateOf(palette.accentPreset) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = palette.surfaceElevated,
    title = { Text("Post 24h Encrypted Status", color = TextPrimary) },
    text = {
      Column {
        Text(
          text = "Visible only to saved Vault IDs. Automatically shredded after 24 hours.",
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary
        )
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
          value = text,
          onValueChange = { if (it.length <= 220) text = it },
          label = { Text("Encrypted update") },
          maxLines = 4,
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = selectedAccent.color,
            unfocusedBorderColor = palette.glassBorder,
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            cursorColor = selectedAccent.color
          ),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("status_text_input")
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          BubbleAccentPreset.entries.forEach { preset ->
            val selected = preset == selectedAccent
            Box(
              modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(preset.color.copy(alpha = if (selected) 0.9f else 0.35f))
                .border(
                  width = if (selected) 2.dp else 0.dp,
                  color = TextPrimary,
                  shape = CircleShape
                )
                .clickable { selectedAccent = preset }
            )
          }
        }
      }
    },
    confirmButton = {
      TextButton(
        enabled = text.isNotBlank(),
        onClick = { onPost(text, selectedAccent.id) },
        modifier = Modifier.testTag("status_post_button")
      ) {
        Text("Publish", color = selectedAccent.color)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel", color = TextSecondary)
      }
    }
  )
}

@Composable
fun StatusViewerDialog(
  status: VaultStatusUpdate,
  onDismiss: () -> Unit,
  onDelete: () -> Unit
) {
  val accent = BubbleAccentPreset.fromId(status.accentKey).color
  val hoursLeft = ((status.expiresAt - System.currentTimeMillis()) / 3_600_000L).coerceAtLeast(1L)

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(
              accent.copy(alpha = 0.25f),
              Color(0xFF07090D),
              Color(0xFF050608)
            )
          )
        )
        .clickable(onClick = onDismiss)
        .padding(horizontal = 24.dp, vertical = 28.dp)
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .align(Alignment.TopCenter),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          VaultAvatar(alias = status.authorAlias, vaultId = status.authorVaultId, size = 42.dp)
          Spacer(modifier = Modifier.width(10.dp))
          Column {
            Text(status.authorAlias, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Rounded.Timer, contentDescription = null, tint = VaultAmber, modifier = Modifier.size(12.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text = "Expires in ${hoursLeft}h · E2EE",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = VaultAmber
              )
            }
          }
        }
        Row {
          if (status.isMine) {
            IconButton(onClick = onDelete) {
              Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete status", tint = VaultCrimson)
            }
          }
          IconButton(onClick = onDismiss) {
            Icon(Icons.Rounded.Close, contentDescription = "Close status", tint = TextPrimary)
          }
        }
      }

      Surface(
        modifier = Modifier
          .align(Alignment.Center)
          .fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = Color(0xCC0E131D),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
      ) {
        Column(
          modifier = Modifier.padding(28.dp),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          Text(
            text = status.text,
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Medium),
            color = TextPrimary,
            textAlign = TextAlign.Center
          )
          Spacer(modifier = Modifier.height(14.dp))
          Text(
            text = status.authorVaultId,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
            color = TextTertiary
          )
        }
      }
    }
  }
}
