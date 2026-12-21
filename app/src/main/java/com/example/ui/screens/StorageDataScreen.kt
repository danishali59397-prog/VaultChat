package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.media.LocalSafeMediaPicker
import com.example.core.media.rememberSafeMediaPicker
import com.example.data.local.MediaSizeLimit
import com.example.domain.model.ChatStorageSummary
import com.example.ui.components.ObsidianGlassCard
import com.example.ui.components.VaultBadge
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VaultAmber
import com.example.ui.theme.VaultCrimson
import com.example.ui.theme.VaultEmerald
import com.example.ui.theme.VaultTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StorageDataScreen(
  summaries: List<ChatStorageSummary>,
  dataSaverEnabled: Boolean,
  sendOriginalImages: Boolean = false,
  maxMediaLimit: MediaSizeLimit = MediaSizeLimit.LIMIT_500_MB,
  availableFreeBytes: Long = 0L,
  onRefresh: () -> Unit,
  onToggleDataSaver: (Boolean) -> Unit,
  onToggleSendOriginalImages: (Boolean) -> Unit = {},
  onSelectMaxMediaLimit: (MediaSizeLimit) -> Unit = {},
  onClearChatMediaOnly: (String, String) -> Unit,
  onExportBackup: (Uri, String, (Boolean) -> Unit) -> Unit,
  onRestoreBackup: (Uri, String, (Boolean) -> Unit) -> Unit,
  onSuppressAutoLock: () -> Unit,
  onBack: () -> Unit,
  onShowToast: (String) -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = VaultTheme.palette

  var pendingClearTarget by remember { mutableStateOf<ChatStorageSummary?>(null) }
  var pendingExportUri by remember { mutableStateOf<Uri?>(null) }
  var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
  var backupBusy by remember { mutableStateOf(false) }

  LaunchedEffect(Unit) { onRefresh() }

  val totalMediaBytes = remember(summaries) { summaries.sumOf { it.mediaBytes } }
  val totalTextBytes = remember(summaries) { summaries.sumOf { it.estimatedTextBytes } }
  val totalBytes = totalMediaBytes + totalTextBytes

  val pickerHost = LocalSafeMediaPicker.current

  val restoreBackupPicker = rememberSafeMediaPicker(
    onUriSelected = { uri -> pendingRestoreUri = uri },
    onFailure = onShowToast
  )

  Column(
    modifier = modifier
      .fillMaxSize()
      .statusBarsPadding()
      .navigationBarsPadding()
  ) {
    // Top bar
    Surface(
      color = palette.surface.copy(alpha = 0.9f),
      border = BorderStroke(0.5.dp, palette.glassBorder),
      modifier = Modifier.fillMaxWidth()
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        IconButton(onClick = onBack, modifier = Modifier.testTag("storage_back_button")) {
          Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = "Storage & Data",
          style = MaterialTheme.typography.titleLarge,
          color = TextPrimary
        )
      }
    }

    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .testTag("storage_data_list"),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      // Total encrypted storage overview
      item(key = "storage_overview") {
        ObsidianGlassCard(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(20.dp),
          accentBorder = palette.accent.copy(alpha = 0.4f)
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Storage, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Encrypted Storage Usage", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
              }
              VaultBadge(label = formatMb(totalBytes), tint = palette.accent)
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              StorageStatPill(
                label = "MEDIA BLOBS",
                value = formatMb(totalMediaBytes),
                tint = VaultAmber,
                modifier = Modifier.weight(1f)
              )
              StorageStatPill(
                label = "TEXT & KEYS",
                value = formatMb(totalTextBytes),
                tint = VaultEmerald,
                modifier = Modifier.weight(1f)
              )
            }
            Text(
              text = buildString {
                append("Chunked AES-256-GCM streaming (512 KB chunks) keeps RAM tiny for large videos & files.")
                if (availableFreeBytes > 0L && availableFreeBytes != Long.MAX_VALUE) {
                  val freeGb = availableFreeBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
                  append(String.format(Locale.US, " Free device space: %.2f GB.", freeGb))
                }
              },
              style = MaterialTheme.typography.bodySmall,
              color = TextTertiary
            )
          }
        }
      }

      // Data Saver toggle
      item(key = "data_saver") {
        ObsidianGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(Icons.Rounded.DataSaverOn, contentDescription = null, tint = VaultEmerald, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
              Text("Data Saver Mode", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
              Text(
                "Disable auto-download on mobile data; keep text messages instant",
                style = MaterialTheme.typography.bodySmall,
                color = TextTertiary
              )
            }
            Switch(
              checked = dataSaverEnabled,
              onCheckedChange = onToggleDataSaver,
              colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = VaultEmerald),
              modifier = Modifier.testTag("data_saver_switch")
            )
          }
        }
      }

      // Image Quality toggle (Original up to 50 MB vs Compressed WebP)
      item(key = "image_quality") {
        ObsidianGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(Icons.Rounded.HighQuality, contentDescription = null, tint = palette.accent, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
              Text(
                if (sendOriginalImages) "Original / High Quality Images" else "Compressed Images (Data Saver)",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary
              )
              Text(
                if (sendOriginalImages) "Stream original photos up to 50 MB with no recompression"
                else "Downsample & compress outgoing photos to lightweight WebP",
                style = MaterialTheme.typography.bodySmall,
                color = TextTertiary
              )
            }
            Switch(
              checked = sendOriginalImages,
              onCheckedChange = onToggleSendOriginalImages,
              colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = palette.accent),
              modifier = Modifier.testTag("send_original_images_switch")
            )
          }
        }
      }

      // Max Video / Audio / File Size Limit selector (100 MB, 500 MB, 1 GB)
      item(key = "max_media_limit") {
        ObsidianGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Rounded.SdStorage, contentDescription = null, tint = VaultAmber, modifier = Modifier.size(22.dp))
              Spacer(modifier = Modifier.width(10.dp))
              Column {
                Text("Max Video / Audio / File Size", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text(
                  "Current limit: ${maxMediaLimit.label} · Personal Vault checks free disk space (512 MB buffer)",
                  style = MaterialTheme.typography.bodySmall,
                  color = TextTertiary
                )
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              MediaSizeLimit.entries.forEach { limit ->
                val selected = maxMediaLimit == limit
                FilterChip(
                  selected = selected,
                  onClick = { onSelectMaxMediaLimit(limit) },
                  label = { Text(limit.label, maxLines = 1) },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = palette.accent.copy(alpha = 0.22f),
                    selectedLabelColor = palette.accent,
                    labelColor = TextSecondary
                  ),
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("media_limit_${limit.mb}")
                )
              }
            }
          }
        }
      }

      // Encrypted Local Backup (.vault)
      item(key = "local_backup") {
        ObsidianGlassCard(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(20.dp),
          accentBorder = VaultEmerald.copy(alpha = 0.35f)
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Rounded.FolderZip, contentDescription = null, tint = VaultEmerald, modifier = Modifier.size(20.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Encrypted Local Backup (.vault)", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            }
            Text(
              text = "Zero cloud server. Exports chats, contacts, nicknames, bucket lists, vibration patterns & settings inside a PBKDF2-HMAC-SHA256 + AES-256-GCM password-protected file.",
              style = MaterialTheme.typography.bodySmall,
              color = TextTertiary
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              Button(
                enabled = !backupBusy,
                onClick = {
                  val dateStamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                  val fileName = "vaultchat_backup_$dateStamp.vault"
                  onSuppressAutoLock()
                  if (pickerHost != null) {
                    pickerHost.launchCreateDocument(
                      suggestedFileName = fileName,
                      mimeType = "application/octet-stream",
                      onUriSelected = { uri -> pendingExportUri = uri },
                      onFailure = onShowToast
                    )
                  } else {
                    onShowToast("IllegalStateException: SafeMediaPickerHost is not mounted at app root")
                  }
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = ObsidianVoid),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .testTag("backup_export_button")
              ) {
                Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Export", maxLines = 1)
              }
              OutlinedButton(
                enabled = !backupBusy,
                onClick = {
                  onSuppressAutoLock()
                  restoreBackupPicker.launch("*/*", "Select .vault backup")
                },
                border = BorderStroke(1.dp, VaultEmerald.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .testTag("backup_restore_button")
              ) {
                Icon(Icons.Rounded.Restore, contentDescription = null, tint = VaultEmerald, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Restore", color = VaultEmerald, maxLines = 1)
              }
            }
          }
        }
      }

      // Per-chat storage breakdown header
      item(key = "per_chat_header") {
        Text(
          text = "Per-Chat Storage (${summaries.size})",
          style = MaterialTheme.typography.titleMedium,
          color = TextPrimary,
          modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
        )
      }

      if (summaries.isEmpty()) {
        item(key = "per_chat_empty") {
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = palette.surface.copy(alpha = 0.6f),
            border = BorderStroke(0.75.dp, palette.glassBorder),
            modifier = Modifier.fillMaxWidth()
          ) {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
              contentAlignment = Alignment.Center
            ) {
              Text("No chats stored on device yet.", color = TextTertiary, style = MaterialTheme.typography.bodyMedium)
            }
          }
        }
      } else {
        items(summaries, key = { it.contactId }) { summary ->
          ObsidianGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = summary.alias,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  Text(
                    text = "${summary.messageCount} msgs · ${summary.mediaCount} media blobs (${formatMb(summary.mediaBytes)})",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = TextSecondary
                  )
                }
                VaultBadge(label = formatMb(summary.totalBytes), tint = if (summary.mediaBytes > 0L) VaultAmber else palette.accent)
              }
              if (summary.mediaCount > 0) {
                OutlinedButton(
                  onClick = { pendingClearTarget = summary },
                  border = BorderStroke(1.dp, VaultCrimson.copy(alpha = 0.55f)),
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("clear_media_${summary.contactId}")
                ) {
                  Icon(Icons.Rounded.CleaningServices, contentDescription = null, tint = VaultCrimson, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Clear Media Only (Keep Text)", color = VaultCrimson, style = MaterialTheme.typography.labelMedium)
                }
              }
            }
          }
        }
      }
    }
  }

  // Confirm Clear Media Only
  pendingClearTarget?.let { target ->
    AlertDialog(
      onDismissRequest = { pendingClearTarget = null },
      containerColor = palette.surfaceElevated,
      title = { Text("Clear media for ${target.alias}?", color = TextPrimary) },
      text = {
        Text(
          "This shreds ${target.mediaCount} encrypted media blob(s) (${formatMb(target.mediaBytes)}) from storage while keeping all text messages intact.",
          color = TextSecondary
        )
      },
      confirmButton = {
        TextButton(onClick = {
          pendingClearTarget = null
          onClearChatMediaOnly(target.contactId, target.alias)
        }) {
          Text("Clear Media", color = VaultCrimson)
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingClearTarget = null }) {
          Text("Cancel", color = TextSecondary)
        }
      }
    )
  }

  // Export Backup Password Dialog
  pendingExportUri?.let { uri ->
    BackupPasswordDialog(
      title = "Protect .vault Backup",
      description = "Choose a strong password (min 6 characters). Without it, this backup cannot be decrypted on any device.",
      confirmLabel = "Encrypt & Export",
      minLength = 6,
      onDismiss = { pendingExportUri = null },
      onConfirm = { pw ->
        pendingExportUri = null
        backupBusy = true
        onExportBackup(uri, pw) { backupBusy = false }
      }
    )
  }

  // Restore Backup Password Dialog
  pendingRestoreUri?.let { uri ->
    BackupPasswordDialog(
      title = "Decrypt & Restore .vault",
      description = "Enter the password used when this backup was created. Restored items are re-encrypted under this device's hardware Keystore key.",
      confirmLabel = "Restore Backup",
      minLength = 1,
      onDismiss = { pendingRestoreUri = null },
      onConfirm = { pw ->
        pendingRestoreUri = null
        backupBusy = true
        onRestoreBackup(uri, pw) { backupBusy = false }
      }
    )
  }
}

@Composable
private fun StorageStatPill(
  label: String,
  value: String,
  tint: androidx.compose.ui.graphics.Color,
  modifier: Modifier = Modifier
) {
  val palette = VaultTheme.palette
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = palette.voidBg.copy(alpha = 0.55f),
    border = BorderStroke(0.75.dp, tint.copy(alpha = 0.35f)),
    modifier = modifier
  ) {
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
      Text(label, style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily), color = TextTertiary)
      Spacer(modifier = Modifier.height(2.dp))
      Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold), color = tint)
    }
  }
}

@Composable
private fun BackupPasswordDialog(
  title: String,
  description: String,
  confirmLabel: String,
  minLength: Int,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit
) {
  val palette = VaultTheme.palette
  var password by remember { mutableStateOf("") }
  var error by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = palette.surfaceElevated,
    icon = { Icon(Icons.Rounded.EnhancedEncryption, contentDescription = null, tint = VaultEmerald) },
    title = { Text(title, color = TextPrimary) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        OutlinedTextField(
          value = password,
          onValueChange = {
            password = it
            error = null
          },
          label = { Text("Backup password") },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
          isError = error != null,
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
            .testTag("backup_password_input")
        )
        if (error != null) {
          Text(error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = VaultCrimson)
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          if (password.length < minLength) {
            error = "Password must be at least $minLength character(s)"
          } else {
            onConfirm(password)
          }
        },
        modifier = Modifier.testTag("backup_password_confirm")
      ) {
        Text(confirmLabel, color = palette.accent)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel", color = TextSecondary)
      }
    }
  )
}

private fun formatMb(bytes: Long): String {
  val mb = bytes.toDouble() / (1024.0 * 1024.0)
  return when {
    bytes <= 0L -> "0.0 MB"
    mb < 0.01 -> "<0.01 MB"
    mb < 10.0 -> String.format(Locale.US, "%.2f MB", mb)
    else -> String.format(Locale.US, "%.1f MB", mb)
  }
}
