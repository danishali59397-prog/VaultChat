package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.ConversationSummary
import com.example.ui.components.ObsidianBackdrop
import com.example.ui.components.ObsidianGlassCard
import com.example.ui.components.VaultAvatar
import com.example.ui.components.VaultBadge
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VaultCrimson
import com.example.ui.theme.VaultTheme

@Composable
fun ChatVaultScreen(
  hiddenConversations: List<ConversationSummary>,
  onBack: () -> Unit,
  onOpenChat: (String) -> Unit,
  onUnhideChat: (String) -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = VaultTheme.palette
  ObsidianBackdrop(modifier = modifier.fillMaxSize()) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.statusBars)
    ) {
      Surface(
        color = palette.surface.copy(alpha = 0.9f),
        border = BorderStroke(0.5.dp, palette.glassBorder),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("vault_back_button")
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = "Back to Inbox",
              tint = TextPrimary
            )
          }
          Spacer(modifier = Modifier.width(6.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Chat Vault",
              style = MaterialTheme.typography.titleLarge,
              color = TextPrimary
            )
            Text(
              text = "Isolated encrypted threads · hidden from Inbox",
              style = MaterialTheme.typography.bodySmall,
              color = TextTertiary
            )
          }
          VaultBadge(
            label = "LOCKED",
            icon = Icons.Rounded.Lock,
            tint = palette.accent
          )
          Spacer(modifier = Modifier.width(12.dp))
        }
      }

      if (hiddenConversations.isEmpty()) {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center
        ) {
          Icon(
            imageVector = Icons.Rounded.Lock,
            contentDescription = null,
            tint = palette.accent.copy(alpha = 0.7f),
            modifier = Modifier.size(54.dp)
          )
          Spacer(modifier = Modifier.height(14.dp))
          Text(
            text = "Chat Vault Empty",
            style = MaterialTheme.typography.headlineMedium,
            color = TextPrimary
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = "Move any conversation here from the Inbox (long-press a chat) or inside Chat Detail menu. Hidden chats never appear in the main inbox or recent previews.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center
          )
        }
      } else {
        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .testTag("chat_vault_list"),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          items(hiddenConversations, key = { it.contact.vaultId }) { summary ->
            ObsidianGlassCard(
              modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenChat(summary.contact.vaultId) }
                .testTag("hidden_chat_${summary.contact.vaultId}"),
              shape = RoundedCornerShape(18.dp),
              accentBorder = palette.accent.copy(alpha = 0.35f)
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                VaultAvatar(alias = summary.contact.alias, vaultId = summary.contact.vaultId, size = 46.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = summary.contact.alias,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  Text(
                    text = summary.lastMessagePreview ?: summary.contact.vaultId,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  Text(
                    text = summary.contact.vaultId,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = palette.accent.copy(alpha = 0.8f)
                  )
                }
                IconButton(
                  onClick = { onUnhideChat(summary.contact.vaultId) },
                  modifier = Modifier.testTag("unhide_chat_${summary.contact.vaultId}")
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Visibility,
                    contentDescription = "Restore to Inbox",
                    tint = TextSecondary,
                    modifier = Modifier.size(20.dp)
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

@Composable
fun ChatVaultPinDialog(
  isSetupMode: Boolean,
  onDismiss: () -> Unit,
  onSubmitPin: (String, onFail: (String) -> Unit) -> Unit
) {
  val palette = VaultTheme.palette
  var pin by remember { mutableStateOf("") }
  var error by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = palette.surfaceElevated,
    icon = {
      Icon(
        imageVector = Icons.Rounded.Lock,
        contentDescription = null,
        tint = palette.accent
      )
    },
    title = {
      Text(
        text = if (isSetupMode) "Create Chat Vault PIN" else "Unlock Chat Vault",
        color = TextPrimary
      )
    },
    text = {
      Column {
        Text(
          text = if (isSetupMode) {
            "Set a separate 4-digit PIN (salted PBKDF2-HMAC-SHA256) to protect hidden chats. Access later by long-pressing the VaultChat header."
          } else {
            "Enter your Chat Vault PIN to reveal hidden encrypted threads."
          },
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary
        )
        Spacer(modifier = Modifier.height(14.dp))
        OutlinedTextField(
          value = pin,
          onValueChange = { next ->
            if (next.length <= 4 && next.all(Char::isDigit)) {
              pin = next
              error = null
            }
          },
          label = { Text("4-digit Vault PIN") },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
          isError = error != null,
          textStyle = MaterialTheme.typography.titleMedium.copy(
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.Bold
          ),
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = palette.accent,
            unfocusedBorderColor = palette.glassBorder,
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            cursorColor = palette.accent
          ),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("chat_vault_pin_input")
        )
        if (error != null) {
          Spacer(modifier = Modifier.height(6.dp))
          Text(error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = VaultCrimson)
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          if (pin.length != 4) {
            error = "Enter exactly 4 digits"
          } else {
            onSubmitPin(pin) { msg -> error = msg }
          }
        },
        modifier = Modifier.testTag("chat_vault_pin_submit")
      ) {
        Text(
          text = if (isSetupMode) "Arm Vault" else "Unlock",
          color = palette.accent
        )
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel", color = TextSecondary)
      }
    }
  )
}
