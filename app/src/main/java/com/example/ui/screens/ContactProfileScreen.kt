package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.example.core.media.rememberSafeMediaPicker
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.security.VaultHaptics
import com.example.data.transport.PeerP2pState
import com.example.data.transport.TransportConnectionState
import com.example.domain.model.AttachmentFileMeta
import com.example.domain.model.ChatMessage
import com.example.domain.model.ChatThemeConfig
import com.example.domain.model.MessageType
import com.example.domain.model.VaultContact
import com.example.domain.model.VibrationPattern
import com.example.ui.components.ChatWallpaperThemeDialog
import com.example.ui.components.ObsidianGlassCard
import com.example.ui.components.VaultAvatar
import com.example.ui.components.VaultBadge
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VaultAmber
import com.example.ui.theme.VaultEmerald
import com.example.ui.theme.VaultTheme
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun ContactProfileScreen(
  contact: VaultContact?,
  messages: List<ChatMessage>,
  chatTheme: ChatThemeConfig,
  playingMessageId: String?,
  connectionState: TransportConnectionState = TransportConnectionState.LOCAL_ONLY,
  peerP2pState: PeerP2pState = PeerP2pState.OFFLINE_STANDBY,
  onConnectP2p: () -> Unit = {},
  loadDecryptedBitmap: suspend (ChatMessage) -> Bitmap?,
  onBack: () -> Unit,
  onUpdateAlias: (String) -> Unit,
  onOpenSafetyNumber: () -> Unit,
  onSaveChatTheme: (ChatThemeConfig, Boolean, Uri?) -> Unit,
  onToggleAudioPlay: (ChatMessage) -> Unit,
  onToggleStar: (String) -> Unit = {},
  onUpdateVibration: (VibrationPattern) -> Unit = {},
  onSuppressAutoLock: () -> Unit,
  onShowToast: (String) -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = VaultTheme.palette
  val context = LocalContext.current
  var selectedMediaTab by remember { mutableIntStateOf(0) } // 0 Media, 1 Files, 2 Audio, 3 Memories
  var showNicknameDialog by remember { mutableStateOf(false) }
  var showWallpaperDialog by remember { mutableStateOf(false) }
  var pendingWallpaperUri by remember { mutableStateOf<Uri?>(null) }

  val wallpaperPicker = rememberSafeMediaPicker(
    onUriSelected = { uri -> pendingWallpaperUri = uri },
    onFailure = onShowToast
  )

  val sharedMedia = remember(messages) {
    messages.filter {
      !it.isDeleted && !it.isConsumed && !it.isViewOnce &&
        (it.type == MessageType.PHOTO || it.type == MessageType.VIDEO)
    }.asReversed()
  }
  val sharedFiles = remember(messages) {
    messages.filter { !it.isDeleted && it.type == MessageType.FILE }.asReversed()
  }
  val sharedAudio = remember(messages) {
    messages.filter {
      !it.isDeleted && !it.isConsumed && !it.isViewOnce &&
        (it.type == MessageType.VOICE || it.type == MessageType.AUDIO)
    }.asReversed()
  }
  val starredMemoriesByDate = remember(messages) {
    val starred = messages.filter { !it.isDeleted && it.isStarred }.sortedByDescending { it.createdAt }
    groupMessagesByDateLabel(starred)
  }
  val starredTotal = remember(starredMemoriesByDate) {
    starredMemoriesByDate.sumOf { it.second.size }
  }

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
        IconButton(onClick = onBack, modifier = Modifier.testTag("profile_back_button")) {
          Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = "Contact Profile",
          style = MaterialTheme.typography.titleLarge,
          color = TextPrimary,
          modifier = Modifier.weight(1f)
        )
        val badgeTint = if (connectionState.isLive) VaultEmerald else VaultAmber
        Surface(
          shape = CircleShape,
          color = badgeTint.copy(alpha = 0.12f),
          border = BorderStroke(0.75.dp, badgeTint.copy(alpha = 0.42f)),
          modifier = Modifier
            .padding(end = 8.dp)
            .testTag("profile_connection_badge")
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Box(
              modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(badgeTint)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
              text = connectionState.badgeLabel,
              style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.SemiBold
              ),
              color = badgeTint
            )
          }
        }
      }
    }

    if (contact == null) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("Contact not found", color = TextSecondary)
      }
      return@Column
    }

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      // Identity Header Card
      item(key = "profile_header") {
        ObsidianGlassCard(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(22.dp),
          accentBorder = palette.accent.copy(alpha = 0.4f)
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            VaultAvatar(alias = contact.alias, vaultId = contact.vaultId, size = 78.dp)
            Spacer(modifier = Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                text = contact.alias,
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              if (contact.verified) {
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                  Icons.Rounded.VerifiedUser,
                  contentDescription = "Verified contact",
                  tint = VaultEmerald,
                  modifier = Modifier.size(18.dp)
                )
              }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
              onClick = {
                runCatching {
                  val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                  cm?.setPrimaryClip(ClipData.newPlainText("Vault ID", contact.vaultId))
                  onShowToast("Vault ID copied")
                }.onFailure { onShowToast("Could not copy Vault ID") }
              },
              shape = CircleShape,
              color = palette.voidBg.copy(alpha = 0.65f),
              border = BorderStroke(0.75.dp, palette.glassBorder),
              modifier = Modifier.testTag("profile_copy_id")
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  text = contact.vaultId,
                  style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                  color = palette.accent
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                  Icons.Rounded.ContentCopy,
                  contentDescription = "Copy Vault ID",
                  tint = TextSecondary,
                  modifier = Modifier.size(14.dp)
                )
              }
            }
            Spacer(modifier = Modifier.height(8.dp))
            val pColor = when (peerP2pState) {
              PeerP2pState.P2P_DIRECT -> VaultEmerald
              PeerP2pState.CONNECTING, PeerP2pState.NAT_FAILED -> VaultAmber
              PeerP2pState.OFFLINE_STANDBY -> TextTertiary
            }
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier
                .clickable(enabled = !peerP2pState.isDirectOpen) { onConnectP2p() }
                .testTag("profile_peer_p2p_state")
            ) {
              Box(
                modifier = Modifier
                  .size(7.dp)
                  .clip(CircleShape)
                  .background(pColor)
              )
              Text(
                text = peerP2pState.label,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = pColor
              )
              if (!peerP2pState.isDirectOpen && peerP2pState != PeerP2pState.CONNECTING) {
                Surface(
                  onClick = onConnectP2p,
                  shape = CircleShape,
                  color = palette.accent.copy(alpha = 0.14f),
                  border = BorderStroke(0.75.dp, palette.accent.copy(alpha = 0.45f)),
                  modifier = Modifier.testTag("profile_connect_p2p_button")
                ) {
                  Text(
                    text = "Connect P2P",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.accent,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                  )
                }
              }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              Button(
                onClick = { showNicknameDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = ObsidianVoid),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .testTag("profile_edit_nickname_button")
              ) {
                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Set Nickname", maxLines = 1)
              }
              Surface(
                onClick = onOpenSafetyNumber,
                shape = RoundedCornerShape(14.dp),
                color = palette.voidBg.copy(alpha = 0.6f),
                border = BorderStroke(1.dp, VaultEmerald.copy(alpha = 0.5f)),
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .testTag("profile_verify_button")
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.Center
                ) {
                  Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = VaultEmerald, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Safety Key", color = VaultEmerald, style = MaterialTheme.typography.labelLarge)
                }
              }
            }
          }
        }
      }

      // Chat Customization shortcut
      item(key = "profile_customization") {
        Surface(
          onClick = { showWallpaperDialog = true },
          shape = RoundedCornerShape(18.dp),
          color = palette.surface.copy(alpha = 0.9f),
          border = BorderStroke(0.75.dp, palette.glassBorder),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("profile_chat_customization")
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Box(
              modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Color(chatTheme.bubbleAccentHex).copy(alpha = 0.18f)),
              contentAlignment = Alignment.Center
            ) {
              Icon(
                Icons.Rounded.Palette,
                contentDescription = null,
                tint = Color(chatTheme.bubbleAccentHex),
                modifier = Modifier.size(20.dp)
              )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text("Chat Customization", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
              Text(
                "${chatTheme.wallpaper.label} wallpaper · ${chatTheme.bubbleStyle.label} bubbles",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
              )
            }
            VaultBadge(label = "EDIT", tint = Color(chatTheme.bubbleAccentHex))
          }
        }
      }

      // Custom Notification Vibration Pattern selector with live tactile preview
      item(key = "profile_vibration") {
        ObsidianGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                Icons.Rounded.Vibration,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(20.dp)
              )
              Spacer(modifier = Modifier.width(8.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text("Notification Vibration", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text("Tap any pattern to feel a live tactile preview", style = MaterialTheme.typography.bodySmall, color = TextTertiary)
              }
            }
            val rows = VibrationPattern.entries.chunked(2)
            rows.forEach { pair ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                pair.forEach { pattern ->
                  val selected = contact.vibrationPattern == pattern
                  Surface(
                    onClick = {
                      VaultHaptics.preview(context, pattern)
                      onUpdateVibration(pattern)
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) palette.accent.copy(alpha = 0.18f) else palette.voidBg.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, if (selected) palette.accent else palette.glassBorder),
                    modifier = Modifier
                      .weight(1f)
                      .height(48.dp)
                      .testTag("vibration_pattern_${pattern.id.lowercase()}")
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.Center,
                      modifier = Modifier.padding(horizontal = 8.dp)
                    ) {
                      Text(
                        text = pattern.label,
                        style = MaterialTheme.typography.labelLarge.copy(
                          fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) palette.accent else TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                    }
                  }
                }
                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
              }
            }
          }
        }
      }

      // Shared Media Tabs Header
      item(key = "shared_media_tabs") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "Shared Media",
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
            modifier = Modifier.padding(horizontal = 4.dp)
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            val tabs = listOf(
              Triple(0, "Media ${sharedMedia.size}", Icons.Rounded.Image),
              Triple(1, "Files ${sharedFiles.size}", Icons.Rounded.Description),
              Triple(2, "Audio ${sharedAudio.size}", Icons.Rounded.AudioFile),
              Triple(3, "Mem. $starredTotal", Icons.Rounded.Star)
            )
            tabs.forEach { (idx, label, icon) ->
              val selected = selectedMediaTab == idx
              val activeTint = if (idx == 3) VaultAmber else palette.accent
              Surface(
                onClick = { selectedMediaTab = idx },
                shape = RoundedCornerShape(12.dp),
                color = if (selected) activeTint.copy(alpha = 0.18f) else palette.surface.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, if (selected) activeTint else palette.glassBorder),
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .testTag("shared_tab_$idx")
              ) {
                Column(
                  verticalArrangement = Arrangement.Center,
                  horizontalAlignment = Alignment.CenterHorizontally,
                  modifier = Modifier.padding(horizontal = 2.dp)
                ) {
                  Icon(
                    icon,
                    contentDescription = if (idx == 3) "Memories" else label,
                    tint = if (selected) activeTint else TextSecondary,
                    modifier = Modifier.size(16.dp)
                  )
                  Text(
                    text = if (idx == 3) "Memories" else label.substringBefore(" "),
                    style = MaterialTheme.typography.labelSmall.copy(
                      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (selected) activeTint else TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                }
              }
            }
          }
        }
      }

      when (selectedMediaTab) {
        0 -> {
          if (sharedMedia.isEmpty()) {
            item(key = "empty_media") {
              SharedEmptyCard("No shared photos or videos yet.")
            }
          } else {
            val rows = sharedMedia.chunked(3)
            items(rows.size, key = { "media_row_$it" }) { rowIdx ->
              val row = rows[rowIdx]
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                row.forEach { msg ->
                  SharedMediaThumbCell(
                    message = msg,
                    loadDecryptedBitmap = loadDecryptedBitmap,
                    modifier = Modifier.weight(1f)
                  )
                }
                repeat(3 - row.size) {
                  Spacer(modifier = Modifier.weight(1f))
                }
              }
            }
          }
        }

        1 -> {
          if (sharedFiles.isEmpty()) {
            item(key = "empty_files") {
              SharedEmptyCard("No shared documents or files yet.")
            }
          } else {
            items(sharedFiles, key = { it.id }) { msg ->
              val meta = remember(msg.decryptedBody, msg.mediaMimeType) {
                AttachmentFileMeta.fromJsonOrFallback(msg.decryptedBody, msg.mediaMimeType)
              }
              val dateLabel = remember(msg.createdAt) {
                SimpleDateFormat("MMM d · HH:mm", Locale.getDefault()).format(Date(msg.createdAt))
              }
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = palette.surface.copy(alpha = 0.85f),
                border = BorderStroke(0.75.dp, palette.glassBorder),
                modifier = Modifier.fillMaxWidth()
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Box(
                    modifier = Modifier
                      .size(40.dp)
                      .clip(RoundedCornerShape(10.dp))
                      .background(palette.accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                  ) {
                    Icon(Icons.Rounded.Description, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                  }
                  Spacer(modifier = Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(meta.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                      "${meta.formattedSize()} · $dateLabel",
                      style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                      color = TextTertiary
                    )
                  }
                }
              }
            }
          }
        }

        2 -> {
          if (sharedAudio.isEmpty()) {
            item(key = "empty_audio") {
              SharedEmptyCard("No voice notes or audio files yet.")
            }
          } else {
            items(sharedAudio, key = { it.id }) { msg ->
              val isPlaying = playingMessageId == msg.id
              val label = remember(msg.type, msg.decryptedBody, msg.mediaMimeType) {
                if (msg.type == MessageType.AUDIO) {
                  AttachmentFileMeta.fromJsonOrFallback(msg.decryptedBody, msg.mediaMimeType).name
                } else {
                  val sec = (msg.mediaDurationMs / 1000L).coerceAtLeast(1L)
                  "Voice note · 0:${sec.toString().padStart(2, '0')}"
                }
              }
              val dateLabel = remember(msg.createdAt) {
                SimpleDateFormat("MMM d · HH:mm", Locale.getDefault()).format(Date(msg.createdAt))
              }
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = palette.surface.copy(alpha = 0.85f),
                border = BorderStroke(0.75.dp, if (isPlaying) palette.accent else palette.glassBorder),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { onToggleAudioPlay(msg) }
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Surface(
                    shape = CircleShape,
                    color = palette.accent.copy(alpha = 0.18f),
                    modifier = Modifier.size(40.dp)
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Icon(
                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause audio" else "Play audio",
                        tint = palette.accent,
                        modifier = Modifier.size(20.dp)
                      )
                    }
                  }
                  Spacer(modifier = Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                      dateLabel,
                      style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                      color = TextTertiary
                    )
                  }
                  Icon(
                    if (msg.type == MessageType.VOICE) Icons.Rounded.Mic else Icons.Rounded.AudioFile,
                    contentDescription = null,
                    tint = TextTertiary,
                    modifier = Modifier.size(18.dp)
                  )
                }
              }
            }
          }
        }

        3 -> {
          if (starredMemoriesByDate.isEmpty()) {
            item(key = "empty_memories") {
              SharedEmptyCard("No starred memories yet. Long-press any message or photo in chat to star it privately.")
            }
          } else {
            starredMemoriesByDate.forEach { (dateLabel, groupItems) ->
              item(key = "mem_header_$dateLabel") {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = null,
                    tint = VaultAmber,
                    modifier = Modifier.size(14.dp)
                  )
                  Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = VaultAmber
                  )
                  Text(
                    text = "· ${groupItems.size}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = TextTertiary
                  )
                }
              }
              items(groupItems, key = { "mem_${it.id}" }) { msg ->
                MemoryStarredCard(
                  message = msg,
                  contactAlias = contact.alias,
                  loadDecryptedBitmap = loadDecryptedBitmap,
                  onUnstar = { onToggleStar(msg.id) }
                )
              }
            }
          }
        }
      }
    }
  }

  if (showNicknameDialog && contact != null) {
    var draftAlias by remember(contact.alias) { mutableStateOf(contact.alias) }
    AlertDialog(
      onDismissRequest = { showNicknameDialog = false },
      containerColor = palette.surfaceElevated,
      title = { Text("Set Custom Nickname", color = TextPrimary) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            "Replaces ${contact.vaultId} in your Chats list and chat header. Stored encrypted locally.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
          )
          OutlinedTextField(
            value = draftAlias,
            onValueChange = { draftAlias = it.take(40) },
            label = { Text("Nickname") },
            singleLine = true,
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
              .testTag("profile_nickname_input")
          )
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            showNicknameDialog = false
            onUpdateAlias(draftAlias)
          },
          modifier = Modifier.testTag("profile_nickname_save")
        ) {
          Text("Save", color = palette.accent)
        }
      },
      dismissButton = {
        TextButton(onClick = { showNicknameDialog = false }) {
          Text("Cancel", color = TextSecondary)
        }
      }
    )
  }

  if (showWallpaperDialog) {
    ChatWallpaperThemeDialog(
      currentConfig = chatTheme,
      pendingPhotoUri = pendingWallpaperUri,
      onPickGalleryPhoto = {
        onSuppressAutoLock()
        wallpaperPicker.launch("image/*", "gallery picker")
      },
      onApply = { cfg, shareBoth ->
        onSaveChatTheme(cfg, shareBoth, pendingWallpaperUri)
        pendingWallpaperUri = null
        showWallpaperDialog = false
      },
      onDismiss = {
        pendingWallpaperUri = null
        showWallpaperDialog = false
      }
    )
  }
}

@Composable
private fun SharedMediaThumbCell(
  message: ChatMessage,
  loadDecryptedBitmap: suspend (ChatMessage) -> Bitmap?,
  modifier: Modifier = Modifier
) {
  val palette = VaultTheme.palette
  val bitmap by produceState<Bitmap?>(initialValue = null, message.id) {
    if (message.type == MessageType.PHOTO) {
      value = loadDecryptedBitmap(message)
    }
  }
  Box(
    modifier = modifier
      .aspectRatio(1f)
      .clip(RoundedCornerShape(12.dp))
      .background(palette.surface.copy(alpha = 0.85f)),
    contentAlignment = Alignment.Center
  ) {
    if (message.type == MessageType.PHOTO && bitmap != null) {
      Image(
        bitmap = bitmap!!.asImageBitmap(),
        contentDescription = "Shared encrypted photo",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
      )
    } else if (message.type == MessageType.VIDEO) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Rounded.Videocam, contentDescription = "Shared video", tint = palette.accent, modifier = Modifier.size(26.dp))
        Text("VIDEO", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily), color = TextSecondary)
      }
    } else {
      Icon(Icons.Rounded.Image, contentDescription = null, tint = TextTertiary, modifier = Modifier.size(22.dp))
    }
  }
}

@Composable
private fun SharedEmptyCard(message: String) {
  val palette = VaultTheme.palette
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = palette.surface.copy(alpha = 0.6f),
    border = BorderStroke(0.75.dp, palette.glassBorder),
    modifier = Modifier.fillMaxWidth()
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 28.dp, horizontal = 16.dp),
      contentAlignment = Alignment.Center
    ) {
      Text(message, style = MaterialTheme.typography.bodyMedium, color = TextTertiary)
    }
  }
}

private fun groupMessagesByDateLabel(messages: List<ChatMessage>): List<Pair<String, List<ChatMessage>>> {
  if (messages.isEmpty()) return emptyList()
  val todayCal = Calendar.getInstance()
  val yesterdayCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
  val msgCal = Calendar.getInstance()
  val dateFmt = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())

  val linked = linkedMapOf<String, MutableList<ChatMessage>>()
  for (msg in messages) {
    msgCal.timeInMillis = msg.createdAt
    val label = when {
      msgCal.get(Calendar.YEAR) == todayCal.get(Calendar.YEAR) &&
        msgCal.get(Calendar.DAY_OF_YEAR) == todayCal.get(Calendar.DAY_OF_YEAR) -> "Today"
      msgCal.get(Calendar.YEAR) == yesterdayCal.get(Calendar.YEAR) &&
        msgCal.get(Calendar.DAY_OF_YEAR) == yesterdayCal.get(Calendar.DAY_OF_YEAR) -> "Yesterday"
      else -> dateFmt.format(Date(msg.createdAt))
    }
    linked.getOrPut(label) { mutableListOf() }.add(msg)
  }
  return linked.entries.map { it.key to it.value }
}

@Composable
private fun MemoryStarredCard(
  message: ChatMessage,
  contactAlias: String,
  loadDecryptedBitmap: suspend (ChatMessage) -> Bitmap?,
  onUnstar: () -> Unit
) {
  val palette = VaultTheme.palette
  val timeLabel = remember(message.createdAt) {
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.createdAt))
  }
  val bitmap by produceState<Bitmap?>(initialValue = null, message.id) {
    if (message.type == MessageType.PHOTO && !message.isConsumed && !message.isViewOnce) {
      value = loadDecryptedBitmap(message)
    }
  }
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = palette.surface.copy(alpha = 0.88f),
    border = BorderStroke(0.75.dp, VaultAmber.copy(alpha = 0.35f)),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("memory_card_${message.id}")
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      if (message.type == MessageType.PHOTO && bitmap != null) {
        Image(
          bitmap = bitmap!!.asImageBitmap(),
          contentDescription = "Starred encrypted photo",
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .size(56.dp)
            .clip(RoundedCornerShape(10.dp))
        )
        Spacer(modifier = Modifier.width(12.dp))
      }
      Column(modifier = Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = if (message.isOutgoing) "You" else contactAlias,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = palette.accent
          )
          Text(
            text = timeLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
            color = TextTertiary
          )
        }
        Spacer(modifier = Modifier.height(3.dp))
        val preview = when (message.type) {
          MessageType.PHOTO -> "Encrypted photo"
          MessageType.VIDEO -> "Encrypted video"
          MessageType.VOICE -> "Voice note · ${(message.mediaDurationMs / 1000L).coerceAtLeast(1L)}s"
          MessageType.AUDIO -> AttachmentFileMeta.fromJsonOrFallback(message.decryptedBody, message.mediaMimeType).name
          MessageType.FILE -> AttachmentFileMeta.fromJsonOrFallback(message.decryptedBody, message.mediaMimeType).name
          else -> message.decryptedBody
        }
        Text(
          text = preview,
          style = MaterialTheme.typography.bodyMedium,
          color = TextPrimary,
          maxLines = 4,
          overflow = TextOverflow.Ellipsis
        )
      }
      IconButton(
        onClick = onUnstar,
        modifier = Modifier.testTag("memory_unstar_${message.id}")
      ) {
        Icon(
          imageVector = Icons.Rounded.Star,
          contentDescription = "Remove from Memories",
          tint = VaultAmber,
          modifier = Modifier.size(20.dp)
        )
      }
    }
  }
}
