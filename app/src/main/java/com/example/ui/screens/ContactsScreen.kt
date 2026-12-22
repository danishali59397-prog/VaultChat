package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.VaultContact
import com.example.ui.components.ObsidianGlassCard
import com.example.ui.components.VaultAvatar
import com.example.ui.components.VaultBadge
import com.example.ui.components.VaultQrPreview
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianGlassBorder
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VaultCrimson
import com.example.ui.theme.VaultCyan
import com.example.ui.theme.VaultEmerald

@Composable
fun ContactsScreen(
  myVaultId: String,
  myFingerprint: String,
  inviteCode: String,
  contacts: List<VaultContact>,
  onAddContact: (String, String, Boolean, (Result<VaultContact>) -> Unit) -> Unit,
  onToggleMutualAccepted: (String, Boolean) -> Unit,
  onVerifyPeer: (VaultContact) -> Unit,
  onDeleteContact: (String) -> Unit,
  onOpenChat: (String) -> Unit,
  onShowToast: (String) -> Unit,
  isValidVaultId: (String) -> Boolean,
  normalizeVaultId: (String) -> String = { it.trim().uppercase() },
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val copiedText = stringResource(R.string.contacts_copied)
  val idErrorText = stringResource(R.string.contacts_id_error)
  val idExistsText = stringResource(R.string.contacts_id_exists)
  var inputVaultId by remember { mutableStateOf("") }
  var inputAlias by remember { mutableStateOf("") }
  var markMutualAccepted by remember { mutableStateOf(false) }
  var formError by remember { mutableStateOf<String?>(null) }
  var isAdding by remember { mutableStateOf(false) }
  var showQrModal by remember { mutableStateOf(false) }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("contacts_list"),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    item(key = "header") {
      Text(
        text = stringResource(R.string.contacts_title),
        style = MaterialTheme.typography.displaySmall,
        color = TextPrimary,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
      )
    }

    // Anonymous Identity Card
    item(key = "my_identity") {
      ObsidianGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        accentBorder = VaultCyan.copy(alpha = 0.42f)
      ) {
        Column(modifier = Modifier.padding(18.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Text(
              text = stringResource(R.string.contacts_your_id),
              style = MaterialTheme.typography.labelLarge,
              color = TextSecondary
            )
            VaultBadge(
              label = "NO PHONE/EMAIL",
              tint = VaultEmerald
            )
          }

          Spacer(modifier = Modifier.height(10.dp))

          Text(
            text = myVaultId.ifEmpty { "VC-0000-0000" },
            style = MaterialTheme.typography.headlineMedium.copy(
              fontFamily = JetBrainsMonoFamily,
              fontWeight = FontWeight.Bold
            ),
            color = VaultCyan
          )

          Spacer(modifier = Modifier.height(6.dp))

          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.Fingerprint,
              contentDescription = null,
              tint = TextTertiary,
              modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = myFingerprint,
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
              color = TextTertiary
            )
          }

          Spacer(modifier = Modifier.height(6.dp))

          if (inviteCode.isNotBlank()) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = ObsidianSurfaceElevated.copy(alpha = 0.7f),
              border = BorderStroke(0.75.dp, ObsidianGlassBorder),
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Column {
                  Text(
                    text = "SHAREABLE INVITE CODE",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary
                  )
                  Text(
                    text = inviteCode,
                    style = MaterialTheme.typography.labelLarge.copy(
                      fontFamily = JetBrainsMonoFamily,
                      fontWeight = FontWeight.SemiBold
                    ),
                    color = VaultEmerald
                  )
                }
                IconButton(
                  onClick = {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                      type = "text/plain"
                      putExtra(
                        Intent.EXTRA_TEXT,
                        "Connect with me on VaultChat (E2EE, zero phone/email)\nVault ID: $myVaultId\nInvite Code: $inviteCode"
                      )
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share VaultChat Invite"))
                  },
                  modifier = Modifier.testTag("share_invite_button")
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = "Share Vault ID and invite code",
                    tint = VaultEmerald,
                    modifier = Modifier.size(20.dp)
                  )
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(14.dp))

          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
              onClick = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Vault ID", myVaultId))
                onShowToast(copiedText)
              },
              colors = ButtonDefaults.buttonColors(
                containerColor = VaultCyan,
                contentColor = ObsidianVoid
              ),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("copy_vault_id_button")
            ) {
              Icon(
                imageVector = Icons.Rounded.ContentCopy,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(stringResource(R.string.contacts_copy_id), style = MaterialTheme.typography.labelLarge)
            }

            OutlinedButton(
              onClick = { showQrModal = true },
              border = BorderStroke(1.dp, VaultCyan.copy(alpha = 0.45f)),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("show_qr_button")
            ) {
              Icon(
                imageVector = Icons.Rounded.QrCode2,
                contentDescription = null,
                tint = VaultCyan,
                modifier = Modifier.size(18.dp)
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                stringResource(R.string.contacts_scan_qr),
                style = MaterialTheme.typography.labelLarge,
                color = VaultCyan
              )
            }
          }
        }
      }
    }

    // Add Peer Card
    item(key = "add_peer_form") {
      ObsidianGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp)
      ) {
        Column(modifier = Modifier.padding(18.dp)) {
          Text(
            text = stringResource(R.string.contacts_add_title),
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary
          )

          Spacer(modifier = Modifier.height(12.dp))

          val fieldColors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = VaultCyan,
            unfocusedBorderColor = ObsidianGlassBorder,
            focusedLabelColor = VaultCyan,
            unfocusedLabelColor = TextTertiary,
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            cursorColor = VaultCyan
          )

          OutlinedTextField(
            value = inputVaultId,
            onValueChange = {
              inputVaultId = it.uppercase()
              formError = null
            },
            label = { Text(stringResource(R.string.contacts_id_hint)) },
            singleLine = true,
            isError = formError != null,
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFamily),
            colors = fieldColors,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("add_peer_id_input")
          )

          Spacer(modifier = Modifier.height(10.dp))

          OutlinedTextField(
            value = inputAlias,
            onValueChange = { inputAlias = it },
            label = { Text(stringResource(R.string.contacts_alias_hint)) },
            singleLine = true,
            colors = fieldColors,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("add_peer_alias_input")
          )

          if (formError != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = formError.orEmpty(),
              style = MaterialTheme.typography.bodySmall,
              color = VaultCrimson
            )
          }

          Spacer(modifier = Modifier.height(6.dp))

          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clickable { markMutualAccepted = !markMutualAccepted },
            verticalAlignment = Alignment.CenterVertically
          ) {
            Checkbox(
              checked = markMutualAccepted,
              onCheckedChange = { markMutualAccepted = it },
              colors = CheckboxDefaults.colors(checkedColor = VaultEmerald, uncheckedColor = TextTertiary)
            )
            Text(
              text = "Mutual saved & accepted (allows encrypted statuses)",
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary
            )
          }

          Spacer(modifier = Modifier.height(10.dp))

          Button(
            enabled = !isAdding,
            onClick = {
              val cleanId = normalizeVaultId(inputVaultId)
              if (!isValidVaultId(cleanId)) {
                formError = idErrorText
                return@Button
              }
              inputVaultId = cleanId
              formError = null
              isAdding = true
              onAddContact(cleanId, inputAlias, markMutualAccepted) { result ->
                isAdding = false
                if (result.isSuccess) {
                  val created = result.getOrThrow()
                  inputVaultId = ""
                  inputAlias = ""
                  markMutualAccepted = false
                  formError = null
                  onOpenChat(created.vaultId)
                } else {
                  formError = result.exceptionOrNull()?.message?.takeIf { it.isNotBlank() } ?: idExistsText
                }
              }
            },
            colors = ButtonDefaults.buttonColors(
              containerColor = VaultCyan.copy(alpha = 0.16f),
              contentColor = VaultCyan
            ),
            border = BorderStroke(1.dp, VaultCyan.copy(alpha = 0.48f)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("add_peer_submit_button")
          ) {
            Icon(
              imageVector = Icons.Rounded.PersonAdd,
              contentDescription = null,
              modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              if (isAdding) "Looking up Vault ID…" else stringResource(R.string.contacts_add_button),
              style = MaterialTheme.typography.labelLarge
            )
          }
        }
      }
    }

    // Section Label
    item(key = "directory_title") {
      Text(
        text = stringResource(R.string.contacts_directory),
        style = MaterialTheme.typography.titleMedium,
        color = TextSecondary,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
      )
    }

    if (contacts.isEmpty()) {
      item(key = "empty_peers") {
        ObsidianGlassCard(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(16.dp)
        ) {
          Text(
            text = stringResource(R.string.contacts_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = TextTertiary,
            textAlign = TextAlign.Center,
            modifier = Modifier
              .fillMaxWidth()
              .padding(24.dp)
          )
        }
      }
    } else {
      items(
        items = contacts,
        key = { it.vaultId }
      ) { peer ->
        ObsidianGlassCard(
          modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenChat(peer.vaultId) }
            .testTag("peer_card_${peer.vaultId}"),
          shape = RoundedCornerShape(18.dp)
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            VaultAvatar(alias = peer.alias, vaultId = peer.vaultId, size = 46.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                  text = peer.alias,
                  style = MaterialTheme.typography.titleMedium,
                  color = TextPrimary
                )
                if (peer.verified) {
                  Spacer(modifier = Modifier.width(5.dp))
                  Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = stringResource(R.string.contacts_verified),
                    tint = VaultCyan,
                    modifier = Modifier.size(14.dp)
                  )
                }
              }
              Text(
                text = peer.vaultId,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                color = VaultCyan.copy(alpha = 0.85f)
              )
              Text(
                text = peer.fingerprint,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = TextTertiary
              )
              Spacer(modifier = Modifier.height(6.dp))
              Surface(
                onClick = { onToggleMutualAccepted(peer.vaultId, !peer.isMutualSavedAndAccepted) },
                shape = RoundedCornerShape(8.dp),
                color = if (peer.isMutualSavedAndAccepted) {
                  VaultEmerald.copy(alpha = 0.16f)
                } else {
                  ObsidianSurfaceElevated
                },
                border = BorderStroke(
                  0.75.dp,
                  if (peer.isMutualSavedAndAccepted) VaultEmerald.copy(alpha = 0.6f) else ObsidianGlassBorder
                ),
                modifier = Modifier.testTag("peer_mutual_toggle_${peer.vaultId}")
              ) {
                Text(
                  text = if (peer.isMutualSavedAndAccepted) "MUTUAL · ACCEPTED" else "TAP TO ACCEPT MUTUAL",
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                  color = if (peer.isMutualSavedAndAccepted) VaultEmerald else TextTertiary,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
              }
            }
            IconButton(
              onClick = { onVerifyPeer(peer) },
              modifier = Modifier.testTag("peer_verify_${peer.vaultId}")
            ) {
              Icon(
                imageVector = Icons.Rounded.VerifiedUser,
                contentDescription = "Verify safety number for ${peer.alias}",
                tint = if (peer.verified) VaultEmerald else TextSecondary,
                modifier = Modifier.size(20.dp)
              )
            }
            IconButton(
              onClick = { onOpenChat(peer.vaultId) },
              modifier = Modifier.testTag("peer_chat_${peer.vaultId}")
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.Chat,
                contentDescription = stringResource(R.string.contacts_start_chat),
                tint = VaultCyan,
                modifier = Modifier.size(20.dp)
              )
            }
            IconButton(
              onClick = { onDeleteContact(peer.vaultId) },
              modifier = Modifier.testTag("peer_delete_${peer.vaultId}")
            ) {
              Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = stringResource(R.string.contacts_delete),
                tint = TextTertiary,
                modifier = Modifier.size(20.dp)
              )
            }
          }
        }
      }
    }
  }

  if (showQrModal) {
    AlertDialog(
      onDismissRequest = { showQrModal = false },
      containerColor = ObsidianSurfaceElevated,
      title = {
        Text(stringResource(R.string.contacts_qr_label), color = TextPrimary)
      },
      text = {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.fillMaxWidth()
        ) {
          VaultQrPreview(
            payload = "$myVaultId|$inviteCode|$myFingerprint",
            modifier = Modifier.size(216.dp)
          )
          Spacer(modifier = Modifier.height(14.dp))
          Text(
            text = myVaultId,
            style = MaterialTheme.typography.titleMedium.copy(
              fontFamily = JetBrainsMonoFamily,
              fontWeight = FontWeight.Bold
            ),
            color = VaultCyan
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = stringResource(R.string.contacts_qr_hint),
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            textAlign = TextAlign.Center
          )
        }
      },
      confirmButton = {
        TextButton(onClick = { showQrModal = false }) {
          Text("Done", color = VaultCyan)
        }
      }
    )
  }
}
