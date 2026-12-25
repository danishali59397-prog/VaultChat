package com.example.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.transport.TransportConnectionState
import com.example.domain.model.AutoDestructTimer
import com.example.domain.model.ConversationSummary
import com.example.domain.model.MessageType
import com.example.domain.model.StatusPrivacyMode
import com.example.domain.model.TransportMode
import com.example.domain.model.VaultContact
import com.example.domain.model.VaultStatusUpdate
import com.example.domain.model.VoluntaryMoodVibe
import com.example.ui.components.MoodVibeBar
import com.example.ui.components.ObsidianGlassCard
import com.example.ui.components.StatusComposerDialog
import com.example.ui.components.StatusStripRow
import com.example.ui.components.StatusViewerDialog
import com.example.ui.components.VaultAvatar
import com.example.ui.components.VaultBadge
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VaultAmber
import com.example.ui.theme.VaultEmerald
import com.example.ui.theme.VaultSlateBlue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.example.core.util.TimeFormatCache
import com.example.ui.theme.VaultTheme

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun InboxScreen(
  conversations: List<ConversationSummary>,
  contacts: List<VaultContact>,
  statuses: List<VaultStatusUpdate>,
  defaultStatusPrivacyMode: StatusPrivacyMode,
  defaultStatusExcludedIds: Set<String>,
  defaultStatusIncludedIds: Set<String>,
  transportMode: TransportMode,
  connectionState: TransportConnectionState,
  voluntaryMood: VoluntaryMoodVibe,
  onSelectVoluntaryMood: (VoluntaryMoodVibe) -> Unit,
  onOpenChat: (String) -> Unit,
  onTogglePinChat: (String, Boolean) -> Unit = { _, _ -> },
  onMoveToVault: (String) -> Unit,
  onTriggerChatVault: () -> Unit,
  onPostStatus: (String, String, StatusPrivacyMode, Set<String>) -> Unit,
  onDeleteStatus: (String) -> Unit,
  onOpenContacts: () -> Unit,
  onOpenPersonalVault: () -> Unit = {},
  isDecoySession: Boolean = false,
  onLockNow: () -> Unit,
  onRetryP2p: () -> Unit = {},
  modifier: Modifier = Modifier
) {
  val palette = VaultTheme.palette
  val view = LocalView.current
  var searchQuery by remember { mutableStateOf("") }
  var showStatusComposer by remember { mutableStateOf(false) }
  var showBackendInfoDialog by remember { mutableStateOf(false) }
  var activeStatus by remember { mutableStateOf<VaultStatusUpdate?>(null) }
  var longPressedChat by remember { mutableStateOf<ConversationSummary?>(null) }

  val listState = rememberLazyListState()
  val conversationComparator = remember {
    compareByDescending<ConversationSummary> { it.contact.isPinned }
      .thenByDescending { it.lastMessageTimestamp ?: it.contact.addedAt }
  }

  val filteredConversations by remember(conversations, searchQuery) {
    derivedStateOf {
      val q = searchQuery.trim().lowercase()
      val base = if (q.isEmpty()) conversations
      else conversations.filter {
        it.contact.alias.lowercase().contains(q) ||
          it.contact.vaultId.lowercase().contains(q)
      }
      base.sortedWith(conversationComparator)
    }
  }

  // Keep pinned chats rigidly anchored at the top when an unpinned chat receives a newer message
  val topChatId = filteredConversations.firstOrNull()?.contact?.vaultId
  val topChatTimestamp = filteredConversations.firstOrNull()?.lastMessageTimestamp
  LaunchedEffect(topChatId, topChatTimestamp) {
    if (topChatId != null && listState.firstVisibleItemIndex <= 1) {
      listState.scrollToItem(0)
    }
  }

  Box(modifier = modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize()) {
      // Header Bar — Secret long-press on "VaultChat" title unlocks hidden Chat Vault!
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column(
          modifier = Modifier
            .combinedClickable(
              onClick = {},
              onLongClick = {
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                onTriggerChatVault()
              }
            )
            .testTag("inbox_secret_header")
        ) {
          Text(
            text = stringResource(R.string.inbox_title),
            style = MaterialTheme.typography.displaySmall,
            color = TextPrimary
          )
          Spacer(modifier = Modifier.height(2.dp))
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            // Honest backend badge; skip continuous infinite pulse on low-RAM devices or backgrounded screens
            val perf = com.example.core.perf.LocalDevicePerf.current
            val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
            val dotAlpha = if (connectionState.isLive && !perf.isLowRamDevice && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)) {
              val pulse = rememberInfiniteTransition(label = "live_dot")
              pulse.animateFloat(
                initialValue = 0.35f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
                label = "live_dot_alpha"
              ).value
            } else 1f
            val badgeTint = if (connectionState.isLive) VaultEmerald else VaultAmber
            Surface(
              shape = CircleShape,
              color = badgeTint.copy(alpha = 0.12f),
              border = BorderStroke(0.75.dp, badgeTint.copy(alpha = 0.42f)),
              modifier = Modifier
                .clickable {
                  if (connectionState != TransportConnectionState.CONNECTED_E2EE) {
                    onRetryP2p()
                  }
                  showBackendInfoDialog = true
                }
                .testTag("inbox_connection_badge")
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Box(
                  modifier = Modifier
                    .size(7.dp)
                    .alpha(dotAlpha)
                    .clip(CircleShape)
                    .background(badgeTint)
                )
                Spacer(modifier = Modifier.width(6.dp))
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

            if (transportMode == TransportMode.BLIND_RELAY) {
              VaultBadge(
                label = "RELAY",
                icon = Icons.Rounded.Shield,
                tint = VaultSlateBlue
              )
            }
          }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          if (!isDecoySession) {
            IconButton(
              onClick = onOpenPersonalVault,
              modifier = Modifier.testTag("inbox_personal_vault_button")
            ) {
              Icon(
                imageVector = Icons.Rounded.EnhancedEncryption,
                contentDescription = "Open Personal Vault",
                tint = TextSecondary,
                modifier = Modifier.size(21.dp)
              )
            }
          }
          IconButton(
            onClick = onLockNow,
            modifier = Modifier.testTag("inbox_lock_button")
          ) {
            Icon(
              imageVector = Icons.Rounded.Lock,
              contentDescription = stringResource(R.string.settings_lock_now),
              tint = TextSecondary,
              modifier = Modifier.size(22.dp)
            )
          }
        }
      }

      // Zero-tracking assurance micro-strip
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Icon(
          imageVector = Icons.Rounded.LockClock,
          contentDescription = null,
          tint = VaultEmerald.copy(alpha = 0.85f),
          modifier = Modifier.size(13.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = stringResource(R.string.inbox_zero_tracking),
          style = MaterialTheme.typography.bodySmall,
          color = TextTertiary
        )
      }

      // Encrypted 24-Hour Status Updates (visible only to saved Vault IDs)
      StatusStripRow(
        statuses = statuses,
        onAddStatus = { showStatusComposer = true },
        onViewStatus = { activeStatus = it }
      )

      // Voluntary one-tap Mood Vibe Bar (NOT automatic presence/last-seen)
      MoodVibeBar(
        activeMood = voluntaryMood,
        onSelectMood = onSelectVoluntaryMood,
        modifier = Modifier.padding(bottom = 6.dp)
      )

      // Search Input
      if (conversations.isNotEmpty() || searchQuery.isNotEmpty()) {
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .height(48.dp),
          shape = RoundedCornerShape(14.dp),
          color = palette.surfaceElevated.copy(alpha = 0.72f),
          border = BorderStroke(1.dp, palette.glassBorder)
        ) {
          Row(
            modifier = Modifier
              .fillMaxSize()
              .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(
              imageVector = Icons.Rounded.Search,
              contentDescription = null,
              tint = TextTertiary,
              modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(modifier = Modifier.weight(1f)) {
              if (searchQuery.isEmpty()) {
                Text(
                  text = stringResource(R.string.inbox_search_hint),
                  style = MaterialTheme.typography.bodyMedium,
                  color = TextTertiary
                )
              }
              BasicTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("inbox_search_input")
              )
            }
            if (searchQuery.isNotEmpty()) {
              IconButton(
                onClick = { searchQuery = "" },
                modifier = Modifier.testTag("inbox_search_clear")
              ) {
                Icon(
                  imageVector = Icons.Rounded.Close,
                  contentDescription = "Clear search",
                  tint = TextTertiary,
                  modifier = Modifier.size(18.dp)
                )
              }
            }
          }
        }
      }

      if (filteredConversations.isEmpty()) {
        EmptyInboxView(
          onAddContact = onOpenContacts,
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp)
        )
      } else {
        LazyColumn(
          state = listState,
          modifier = Modifier
            .fillMaxSize()
            .testTag("inbox_list"),
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 112.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          items(
            items = filteredConversations,
            key = { it.contact.vaultId },
            contentType = { "conversation_row" }
          ) { summary ->
            ConversationCard(
              summary = summary,
              onClick = { onOpenChat(summary.contact.vaultId) },
              onLongClick = {
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                longPressedChat = summary
              },
              modifier = Modifier.testTag("conversation_${summary.contact.vaultId}")
            )
          }
        }
      }
    }

    FloatingActionButton(
      onClick = onOpenContacts,
      containerColor = palette.accent,
      contentColor = ObsidianVoid,
      shape = CircleShape,
      modifier = Modifier
        .align(Alignment.BottomEnd)
        .padding(end = 22.dp, bottom = 92.dp)
        .testTag("inbox_fab_new_chat")
    ) {
      Icon(
        imageVector = Icons.Rounded.Add,
        contentDescription = stringResource(R.string.inbox_fab_new_chat),
        modifier = Modifier.size(26.dp)
      )
    }
  }

  if (showBackendInfoDialog) {
    AlertDialog(
      onDismissRequest = { showBackendInfoDialog = false },
      containerColor = palette.surfaceElevated,
      title = {
        Text(
          when (connectionState) {
            TransportConnectionState.CONNECTED_E2EE -> "P2P Direct Connected"
            TransportConnectionState.RELAY_STANDBY -> "Relay Online"
            TransportConnectionState.CONNECTING -> "Connecting…"
            TransportConnectionState.LOCAL_ONLY -> "Local-Only Mode"
          },
          color = TextPrimary
        )
      },
      text = {
        Text(
          text = when (connectionState) {
            TransportConnectionState.CONNECTED_E2EE ->
              "At least one live encrypted WebRTC DataChannel is open directly phone-to-phone. Text, control events, and large videos/files stream directly without touching Firebase."
            TransportConnectionState.RELAY_STANDBY ->
              "Firebase is standing by strictly for temporary encrypted signaling and sealed-sender offline text fallback (no online/last-seen tracking). Media and large files stay encrypted in your local queue until a direct P2P link opens."
            TransportConnectionState.CONNECTING ->
              "Establishing an anonymous session with the signaling directory. Messages sent right now stay safely encrypted locally and dispatch automatically once connected."
            TransportConnectionState.LOCAL_ONLY ->
              "Currently offline or local-only. All messages stay encrypted on this device with AndroidKeyStore AES-256-GCM and sync automatically once back online."
          },
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary
        )
      },
      confirmButton = {
        TextButton(onClick = { showBackendInfoDialog = false }) {
          Text("Got it", color = palette.accent)
        }
      }
    )
  }

  if (showStatusComposer) {
    val mutualContacts = remember(contacts) { contacts.filter { it.isMutualSavedAndAccepted } }
    StatusComposerDialog(
      mutualContacts = mutualContacts,
      defaultPrivacyMode = defaultStatusPrivacyMode,
      defaultExcludedIds = defaultStatusExcludedIds,
      defaultIncludedIds = defaultStatusIncludedIds,
      onDismiss = { showStatusComposer = false },
      onPost = { text, accentKey, mode, selectedIds ->
        showStatusComposer = false
        onPostStatus(text, accentKey, mode, selectedIds)
      }
    )
  }

  activeStatus?.let { st ->
    StatusViewerDialog(
      status = st,
      onDismiss = { activeStatus = null },
      onDelete = {
        activeStatus = null
        onDeleteStatus(st.id)
      }
    )
  }

  longPressedChat?.let { target ->
    val isPinned = target.contact.isPinned
    AlertDialog(
      onDismissRequest = { longPressedChat = null },
      containerColor = palette.surfaceElevated,
      title = { Text(target.contact.alias, color = TextPrimary) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Manage this encrypted chat in your Inbox.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
          )
          Surface(
            onClick = {
              longPressedChat = null
              onTogglePinChat(target.contact.vaultId, !isPinned)
            },
            shape = RoundedCornerShape(12.dp),
            color = palette.voidBg.copy(alpha = 0.6f),
            border = BorderStroke(1.dp, if (isPinned) VaultAmber.copy(alpha = 0.6f) else palette.glassBorder),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("toggle_pin_chat_action")
          ) {
            Row(
              modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(
                imageVector = Icons.Rounded.PushPin,
                contentDescription = null,
                tint = if (isPinned) VaultAmber else palette.accent,
                modifier = Modifier.size(18.dp)
              )
              Spacer(modifier = Modifier.width(10.dp))
              Text(
                text = if (isPinned) "Unpin chat from top" else "Pin chat to top",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary
              )
            }
          }
          Surface(
            onClick = {
              longPressedChat = null
              onMoveToVault(target.contact.vaultId)
            },
            shape = RoundedCornerShape(12.dp),
            color = palette.voidBg.copy(alpha = 0.6f),
            border = BorderStroke(1.dp, palette.glassBorder),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("move_to_vault_confirm")
          ) {
            Row(
              modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(18.dp)
              )
              Spacer(modifier = Modifier.width(10.dp))
              Text(
                text = "Move to hidden Chat Vault",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary
              )
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { longPressedChat = null }) {
          Text("Close", color = TextSecondary)
        }
      }
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationCard(
  summary: ConversationSummary,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = VaultTheme.palette
  val formattedTime = remember(summary.lastMessageTimestamp) {
    summary.lastMessageTimestamp?.let { formatShortLocalTime(it) } ?: ""
  }
  val hasDraft = summary.contact.draftText.isNotBlank()

  ObsidianGlassCard(
    modifier = modifier
      .fillMaxWidth()
      .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    shape = RoundedCornerShape(18.dp),
    accentBorder = if (summary.unreadCount > 0) palette.accent.copy(alpha = 0.45f) else palette.glassBorder
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      VaultAvatar(
        alias = summary.contact.alias,
        vaultId = summary.contact.vaultId,
        size = 48.dp
      )

      Spacer(modifier = Modifier.width(12.dp))

      Column(modifier = Modifier.weight(1f)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
          ) {
            Text(
              text = summary.contact.alias,
              style = MaterialTheme.typography.titleMedium,
              color = TextPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            if (summary.contact.verified) {
              Spacer(modifier = Modifier.width(5.dp))
              Icon(
                imageVector = Icons.Rounded.VerifiedUser,
                contentDescription = stringResource(R.string.contacts_verified),
                tint = palette.accent,
                modifier = Modifier.size(14.dp)
              )
            }
          }

          Row(verticalAlignment = Alignment.CenterVertically) {
            if (summary.contact.isPinned) {
              Icon(
                imageVector = Icons.Rounded.PushPin,
                contentDescription = "Pinned chat",
                tint = palette.accent,
                modifier = Modifier.size(14.dp).testTag("pinned_badge_${summary.contact.vaultId}")
              )
              Spacer(modifier = Modifier.width(5.dp))
            }
            if (formattedTime.isNotEmpty()) {
              Text(
                text = formattedTime,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = TextTertiary
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(3.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically
        ) {
          if (!hasDraft) {
            when (summary.lastMessageType) {
              MessageType.PHOTO -> {
                Icon(Icons.Rounded.Photo, contentDescription = null, tint = palette.accent, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
              }
              MessageType.VIDEO -> {
                Icon(Icons.Rounded.Videocam, contentDescription = null, tint = palette.accent, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
              }
              MessageType.VOICE -> {
                Icon(Icons.Rounded.Mic, contentDescription = null, tint = palette.accent, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
              }
              else -> Unit
            }
          }

          if (hasDraft) {
            Text(
              text = "Draft: ",
              style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
              color = VaultAmber
            )
            Text(
              text = summary.contact.draftText.replace('\n', ' '),
              style = MaterialTheme.typography.bodyMedium,
              color = VaultAmber.copy(alpha = 0.88f),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f)
            )
          } else {
            Text(
              text = summary.lastMessagePreview ?: summary.contact.vaultId,
              style = MaterialTheme.typography.bodyMedium,
              color = if (summary.unreadCount > 0) TextPrimary else TextSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f)
            )
          }

          if (summary.unreadCount > 0) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
              modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(palette.accent),
              contentAlignment = Alignment.Center
            ) {
              Text(
                text = summary.unreadCount.toString(),
                style = MaterialTheme.typography.labelSmall.copy(
                  fontFamily = JetBrainsMonoFamily,
                  fontWeight = FontWeight.Bold
                ),
                color = ObsidianVoid
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Text(
            text = summary.contact.vaultId,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
            color = TextTertiary
          )
          if (summary.contact.autoDestruct != AutoDestructTimer.OFF) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Rounded.Timer,
                contentDescription = null,
                tint = VaultAmber.copy(alpha = 0.9f),
                modifier = Modifier.size(11.dp)
              )
              Spacer(modifier = Modifier.width(3.dp))
              Text(
                text = summary.contact.autoDestruct.shortLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = VaultAmber.copy(alpha = 0.9f)
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun EmptyInboxView(
  onAddContact: () -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = VaultTheme.palette
  Column(
    modifier = modifier,
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    Image(
      painter = painterResource(id = R.drawable.img_vault_empty),
      contentDescription = stringResource(R.string.inbox_empty_title),
      contentScale = ContentScale.Fit,
      modifier = Modifier
        .size(144.dp)
        .clip(RoundedCornerShape(28.dp))
    )
    Spacer(modifier = Modifier.height(18.dp))
    Text(
      text = stringResource(R.string.inbox_empty_title),
      style = MaterialTheme.typography.headlineMedium,
      color = TextPrimary
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
      text = stringResource(R.string.inbox_empty_subtitle),
      style = MaterialTheme.typography.bodyMedium,
      color = TextSecondary,
      textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(20.dp))
    Button(
      onClick = onAddContact,
      colors = ButtonDefaults.buttonColors(
        containerColor = palette.accent,
        contentColor = ObsidianVoid
      ),
      shape = RoundedCornerShape(14.dp),
      modifier = Modifier
        .height(48.dp)
        .testTag("empty_inbox_add_button")
    ) {
      Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.width(8.dp))
      Text(stringResource(R.string.inbox_empty_action), style = MaterialTheme.typography.labelLarge)
    }
  }
}

private fun formatShortLocalTime(timestampMs: Long): String =
  TimeFormatCache.formatShortTime(timestampMs)
