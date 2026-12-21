package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.model.VaultContact
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VaultEmerald
import com.example.ui.theme.VaultTheme

/**
 * Symmetric Safety Number & QR Key Verification dialog.
 * Both devices derive the exact same 60-digit number and QR payload from sorted peer IDs
 * and SHA-256 key fingerprints so users can visually confirm no MITM key swap occurred.
 */
@Composable
fun SafetyNumberDialog(
  contact: VaultContact,
  myVaultId: String,
  safetyNumber: String,
  onToggleVerified: (Boolean) -> Unit,
  onCopied: () -> Unit,
  onDismiss: () -> Unit
) {
  val palette = VaultTheme.palette
  val context = LocalContext.current

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = palette.surfaceElevated,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Rounded.VerifiedUser,
          contentDescription = null,
          tint = if (contact.verified) VaultEmerald else palette.accent,
          modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text("Verify Safety Number", color = TextPrimary)
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        Text(
          text = "Compare this QR code or 60-digit number with ${contact.alias} in person. Both phones must match identically.",
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
          textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(14.dp))

        VaultQrPreview(
          payload = "VC-SN|$safetyNumber|${listOf(myVaultId, contact.vaultId).sorted().joinToString("|")}",
          modifier = Modifier.size(188.dp)
        )

        Spacer(modifier = Modifier.height(14.dp))

        Surface(
          shape = RoundedCornerShape(14.dp),
          color = palette.voidBg.copy(alpha = 0.72f),
          border = BorderStroke(0.75.dp, palette.glassBorder),
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = safetyNumber,
            style = MaterialTheme.typography.titleSmall.copy(
              fontFamily = JetBrainsMonoFamily,
              fontWeight = FontWeight.SemiBold
            ),
            color = if (contact.verified) VaultEmerald else palette.accent,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(14.dp)
          )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
          text = "${contact.vaultId} · ${if (contact.verified) "VERIFIED" else "UNVERIFIED"}",
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
          color = if (contact.verified) VaultEmerald else TextTertiary
        )

        Spacer(modifier = Modifier.height(14.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          OutlinedButton(
            onClick = {
              val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
              cm.setPrimaryClip(ClipData.newPlainText("VaultChat Safety Number", safetyNumber))
              onCopied()
            },
            border = BorderStroke(1.dp, palette.glassBorder),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("safety_copy_button")
          ) {
            Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Copy", color = TextPrimary)
          }

          Button(
            onClick = { onToggleVerified(!contact.verified) },
            colors = ButtonDefaults.buttonColors(
              containerColor = if (contact.verified) palette.surface else VaultEmerald,
              contentColor = if (contact.verified) TextPrimary else ObsidianVoid
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .weight(1.3f)
              .height(48.dp)
              .testTag("safety_verify_toggle")
          ) {
            Text(
              if (contact.verified) "Clear Verified" else "Mark Verified",
              style = MaterialTheme.typography.labelLarge
            )
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) {
        Text("Done", color = palette.accent)
      }
    }
  )
}
