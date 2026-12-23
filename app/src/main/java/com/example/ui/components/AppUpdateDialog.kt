package com.example.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.update.AppUpdateDialogState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VaultCrimson
import com.example.ui.theme.VaultEmerald
import com.example.ui.theme.VaultTheme
import java.util.Locale

@Composable
fun AppUpdateDialog(
  state: AppUpdateDialogState,
  onLater: () -> Unit,
  onUpdateNow: () -> Unit,
  onInstallReady: () -> Unit
) {
  if (state is AppUpdateDialogState.Hidden) return
  val palette = VaultTheme.palette
  val info = when (state) {
    is AppUpdateDialogState.Available -> state.info
    is AppUpdateDialogState.Downloading -> state.info
    is AppUpdateDialogState.ReadyToInstall -> state.info
    is AppUpdateDialogState.Error -> state.info
    AppUpdateDialogState.Hidden -> return
  }

  AlertDialog(
    onDismissRequest = {
      if (state !is AppUpdateDialogState.Downloading) onLater()
    },
    containerColor = palette.surfaceElevated,
    icon = {
      Icon(
        imageVector = Icons.Rounded.SystemUpdate,
        contentDescription = null,
        tint = when (state) {
          is AppUpdateDialogState.Error -> VaultCrimson
          is AppUpdateDialogState.ReadyToInstall -> VaultEmerald
          else -> palette.accent
        },
        modifier = Modifier.size(26.dp)
      )
    },
    title = {
      Text(
        text = "Update Available (v${info.versionName})",
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        color = TextPrimary
      )
    },
    text = {
      Column(modifier = Modifier.fillMaxWidth()) {
        Text(
          text = info.changelog,
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary
        )
        when (state) {
          is AppUpdateDialogState.Downloading -> {
            Spacer(modifier = Modifier.height(16.dp))
            if (state.totalBytes > 0L) {
              LinearProgressIndicator(
                progress = { (state.progressPercent / 100f).coerceIn(0f, 1f) },
                color = palette.accent,
                trackColor = palette.voidBg.copy(alpha = 0.65f),
                modifier = Modifier
                  .fillMaxWidth()
                  .height(8.dp)
                  .clip(RoundedCornerShape(4.dp))
                  .testTag("update_dialog_progress")
              )
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                text = "Downloading… ${state.progressPercent}% (${formatMb(state.downloadedBytes)} / ${formatMb(state.totalBytes)})",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = TextTertiary
              )
            } else {
              LinearProgressIndicator(
                color = palette.accent,
                trackColor = palette.voidBg.copy(alpha = 0.65f),
                modifier = Modifier
                  .fillMaxWidth()
                  .height(8.dp)
                  .clip(RoundedCornerShape(4.dp))
                  .testTag("update_dialog_progress")
              )
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                text = "Downloading… ${formatMb(state.downloadedBytes)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = TextTertiary
              )
            }
          }

          is AppUpdateDialogState.ReadyToInstall -> {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
              text = if (state.awaitingPermission) {
                "Update downloaded. Allow \"Install unknown apps\" for VaultChat, then return to finish installing."
              } else {
                "Update downloaded and ready to install."
              },
              style = MaterialTheme.typography.bodySmall,
              color = VaultEmerald
            )
          }

          is AppUpdateDialogState.Error -> {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
              text = state.message,
              style = MaterialTheme.typography.bodySmall,
              color = VaultCrimson
            )
          }

          else -> Unit
        }
      }
    },
    confirmButton = {
      when (state) {
        is AppUpdateDialogState.Available -> Button(
          onClick = onUpdateNow,
          colors = ButtonDefaults.buttonColors(
            containerColor = palette.accent,
            contentColor = ObsidianVoid
          ),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.testTag("update_dialog_confirm")
        ) {
          Text("Update Now", fontWeight = FontWeight.SemiBold)
        }

        is AppUpdateDialogState.Downloading -> Button(
          onClick = {},
          enabled = false,
          colors = ButtonDefaults.buttonColors(
            containerColor = palette.accent.copy(alpha = 0.45f),
            contentColor = ObsidianVoid
          ),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.testTag("update_dialog_confirm")
        ) {
          Text("Downloading…")
        }

        is AppUpdateDialogState.ReadyToInstall -> Button(
          onClick = onInstallReady,
          colors = ButtonDefaults.buttonColors(
            containerColor = VaultEmerald,
            contentColor = ObsidianVoid
          ),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.testTag("update_dialog_confirm")
        ) {
          Text(
            if (state.awaitingPermission) "Allow & Install" else "Install Now",
            fontWeight = FontWeight.SemiBold
          )
        }

        is AppUpdateDialogState.Error -> Button(
          onClick = onUpdateNow,
          colors = ButtonDefaults.buttonColors(
            containerColor = palette.accent,
            contentColor = ObsidianVoid
          ),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.testTag("update_dialog_confirm")
        ) {
          Text("Retry", fontWeight = FontWeight.SemiBold)
        }

        AppUpdateDialogState.Hidden -> Unit
      }
    },
    dismissButton = {
      TextButton(
        onClick = onLater,
        modifier = Modifier.testTag("update_dialog_later")
      ) {
        Text(
          text = if (state is AppUpdateDialogState.Downloading) "Cancel" else "Later",
          color = TextSecondary
        )
      }
    }
  )
}

private fun formatMb(bytes: Long): String {
  val mb = bytes.coerceAtLeast(0L) / (1024.0 * 1024.0)
  return String.format(Locale.US, "%.1f MB", mb)
}
