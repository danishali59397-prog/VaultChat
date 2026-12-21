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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import com.example.domain.model.StatusPrivacyMode
import com.example.domain.model.VaultContact
import com.example.domain.model.VaultStatusUpdate
import com.example.ui.theme.BubbleAccentPreset
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VaultAmber
import com.example.ui.theme.VaultCrimson
import com.example.ui.theme.VaultEmerald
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
  mutualContacts: List<VaultContact>,
  defaultPrivacyMode: StatusPrivacyMode,
  defaultExcludedIds: Set<String>,
  defaultIncludedIds: Set<String>,
  onDismiss: () -> Unit,
  onPost: (String, String, StatusPrivacyMode, Set<String>) -> Unit
) {
  val palette = VaultTheme.palette
  var text by remember { mutableStateOf("") }
  var selectedAccent by remember { mutableStateOf(palette.accentPreset) }
  var selectedMode by remember { mutableStateOf(defaultPrivacyMode) }
  var excludedIds by remember { mutableStateOf(defaultExcludedIds) }
  var includedIds by remember { mutableStateOf(defaultIncludedIds) }

  val mutualIds = remember(mutualContacts) { mutualContacts.map { it.vaultId }.toSet() }
  val activeSelection = when (selectedMode) {
    StatusPrivacyMode.ONLY_MY_CONTACTS -> emptySet()
    StatusPrivacyMode.MY_CONTACTS_EXCEPT -> excludedIds.intersect(mutualIds)
    StatusPrivacyMode.ONLY_SHARE_WITH -> includedIds.intersect(mutualIds)
  }
  val recipientCount = when (selectedMode) {
    StatusPrivacyMode.ONLY_MY_CONTACTS -> mutualIds.size
    StatusPrivacyMode.MY_CONTACTS_EXCEPT -> (mutualIds - activeSelection).size
    StatusPrivacyMode.ONLY_SHARE_WITH -> activeSelection.size
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = palette.surfaceElevated,
    title = { Text("Post 24h Encrypted Status", color = TextPrimary) },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 460.dp)
          .verticalScroll(rememberScrollState())
      ) {
        Text(
          text = "Each status gets its own unique AES-256-GCM key, restricted to mutual saved & accepted contacts, and auto-expires after 24 hours.",
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary
        )
        Spacer(modifier = Modifier.height(10.dp))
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
        Spacer(modifier = Modifier.height(10.dp))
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

        Spacer(modifier = Modifier.height(14.dp))
        Text(
          text = "STATUS PRIVACY",
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
          color = palette.accent
        )
        Spacer(modifier = Modifier.height(6.dp))

        StatusPrivacyModeSelector(
          selectedMode = selectedMode,
          mutualContacts = mutualContacts,
          excludedIds = excludedIds,
          includedIds = includedIds,
          onSelectMode = { selectedMode = it },
          onToggleExcluded = { id ->
            excludedIds = if (id in excludedIds) excludedIds - id else excludedIds + id
          },
          onToggleIncluded = { id ->
            includedIds = if (id in includedIds) includedIds - id else includedIds + id
          }
        )

        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text = "Audience: $recipientCount mutual ${if (recipientCount == 1) "contact" else "contacts"} · Per-status AES-256-GCM",
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
          color = VaultEmerald
        )
      }
    },
    confirmButton = {
      TextButton(
        enabled = text.isNotBlank(),
        onClick = { onPost(text, selectedAccent.id, selectedMode, activeSelection) },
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
fun StatusPrivacyEditorDialog(
  mutualContacts: List<VaultContact>,
  initialMode: StatusPrivacyMode,
  initialExcludedIds: Set<String>,
  initialIncludedIds: Set<String>,
  onDismiss: () -> Unit,
  onSave: (StatusPrivacyMode, Set<String>, Set<String>) -> Unit
) {
  val palette = VaultTheme.palette
  var mode by remember { mutableStateOf(initialMode) }
  var excludedIds by remember { mutableStateOf(initialExcludedIds) }
  var includedIds by remember { mutableStateOf(initialIncludedIds) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = palette.surfaceElevated,
    title = { Text("Default Status Privacy", color = TextPrimary) },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 420.dp)
          .verticalScroll(rememberScrollState())
      ) {
        Text(
          text = "Non-mutual or unaccepted contacts can never view your encrypted statuses.",
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary
        )
        Spacer(modifier = Modifier.height(10.dp))
        StatusPrivacyModeSelector(
          selectedMode = mode,
          mutualContacts = mutualContacts,
          excludedIds = excludedIds,
          includedIds = includedIds,
          onSelectMode = { mode = it },
          onToggleExcluded = { id ->
            excludedIds = if (id in excludedIds) excludedIds - id else excludedIds + id
          },
          onToggleIncluded = { id ->
            includedIds = if (id in includedIds) includedIds - id else includedIds + id
          }
        )
      }
    },
    confirmButton = {
      TextButton(
        onClick = { onSave(mode, excludedIds, includedIds) },
        modifier = Modifier.testTag("status_privacy_save_button")
      ) {
        Text("Save", color = palette.accent)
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
private fun StatusPrivacyModeSelector(
  selectedMode: StatusPrivacyMode,
  mutualContacts: List<VaultContact>,
  excludedIds: Set<String>,
  includedIds: Set<String>,
  onSelectMode: (StatusPrivacyMode) -> Unit,
  onToggleExcluded: (String) -> Unit,
  onToggleIncluded: (String) -> Unit
) {
  val palette = VaultTheme.palette
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    StatusPrivacyMode.entries.forEach { mode ->
      val selected = mode == selectedMode
      Surface(
        onClick = { onSelectMode(mode) },
        shape = RoundedCornerShape(12.dp),
        color = if (selected) palette.accent.copy(alpha = 0.14f) else palette.voidBg.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, if (selected) palette.accent else palette.glassBorder),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("status_mode_${mode.id}")
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(
            imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (selected) palette.accent else TextTertiary,
            modifier = Modifier.size(18.dp)
          )
          Spacer(modifier = Modifier.width(10.dp))
          Column {
            Text(mode.label, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(mode.description, style = MaterialTheme.typography.bodySmall, color = TextTertiary)
          }
        }
      }
    }

    if (selectedMode != StatusPrivacyMode.ONLY_MY_CONTACTS) {
      Spacer(modifier = Modifier.height(6.dp))
      val label = if (selectedMode == StatusPrivacyMode.MY_CONTACTS_EXCEPT) {
        "Select mutual contacts to EXCLUDE:"
      } else {
        "Select mutual contacts to SHARE WITH:"
      }
      Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
      Spacer(modifier = Modifier.height(4.dp))

      if (mutualContacts.isEmpty()) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = palette.voidBg.copy(alpha = 0.45f),
          border = BorderStroke(0.75.dp, palette.glassBorder),
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = "No mutual accepted contacts yet. Confirm mutual status on a peer in Contacts.",
            style = MaterialTheme.typography.bodySmall,
            color = TextTertiary,
            modifier = Modifier.padding(10.dp)
          )
        }
      } else {
        val activeSet = if (selectedMode == StatusPrivacyMode.MY_CONTACTS_EXCEPT) excludedIds else includedIds
        mutualContacts.forEach { contact ->
          val checked = contact.vaultId in activeSet
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .clickable {
                if (selectedMode == StatusPrivacyMode.MY_CONTACTS_EXCEPT) {
                  onToggleExcluded(contact.vaultId)
                } else {
                  onToggleIncluded(contact.vaultId)
                }
              }
              .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Checkbox(
              checked = checked,
              onCheckedChange = {
                if (selectedMode == StatusPrivacyMode.MY_CONTACTS_EXCEPT) {
                  onToggleExcluded(contact.vaultId)
                } else {
                  onToggleIncluded(contact.vaultId)
                }
              },
              colors = CheckboxDefaults.colors(
                checkedColor = if (selectedMode == StatusPrivacyMode.MY_CONTACTS_EXCEPT) VaultCrimson else palette.accent,
                uncheckedColor = TextTertiary
              )
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(contact.alias, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
              Text(
                contact.vaultId,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = TextTertiary
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun StatusViewerDialog(
  status: VaultStatusUpdate,
  onDismiss: () -> Unit,
  onDelete: () -> Unit
) {
  val accent = BubbleAccentPreset.fromId(status.accentKey).color
  val hoursLeft = ((status.expiresAt - System.currentTimeMillis()) / 3_600_000L).coerceAtLeast(1L)
  val privacyBadgeText = when (status.privacyMode) {
    StatusPrivacyMode.ONLY_MY_CONTACTS -> "Mutual contacts only"
    StatusPrivacyMode.MY_CONTACTS_EXCEPT -> "Except ${status.audienceVaultIds.size}"
    StatusPrivacyMode.ONLY_SHARE_WITH -> "Only ${status.sharedRecipientCount}"
  }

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
                text = "Expires in ${hoursLeft}h · $privacyBadgeText",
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
          Spacer(modifier = Modifier.height(12.dp))
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            VaultBadge(
              label = if (status.usesPerStatusKey) "UNIQUE AES-256-GCM KEY" else "AES-256-GCM",
              icon = Icons.Rounded.Key,
              tint = VaultEmerald
            )
            VaultBadge(
              label = if (status.isMine) "${status.sharedRecipientCount} MUTUAL" else "MUTUAL ONLY",
              icon = Icons.Rounded.Shield,
              tint = accent
            )
          }
        }
      }
    }
  }
}
