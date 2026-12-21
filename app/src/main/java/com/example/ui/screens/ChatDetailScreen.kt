package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.LooksOne
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.domain.model.AutoDestructTimer
import com.example.domain.model.BuiltInSticker
import com.example.domain.model.ChatMessage
import com.example.domain.model.DeliveryState
import com.example.domain.model.MessageType
import com.example.domain.model.ReactionCatalog
import com.example.domain.model.SoundEmoji
import com.example.domain.model.StickerBorderStyle
import com.example.domain.model.TransportMode
import com.example.domain.model.VaultContact
import com.example.domain.model.VoiceSpeed
import com.example.ui.components.BuiltInStickerArt
import com.example.ui.components.ObsidianBackdrop
import com.example.ui.components.ObsidianGlassCard
import com.example.ui.components.SoundEmojiBar
import com.example.ui.components.StickerCreatorDialog
import com.example.ui.components.StickerPickerPanel
import com.example.ui.components.VaultAvatar
import com.example.ui.components.VaultBadge
import com.example.ui.components.ViewOnceMediaDialog
import com.example.ui.components.WaveformStrip
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VaultAmber
import com.example.ui.theme.VaultCrimson
import com.example.ui.theme.VaultEmerald
import com.example.ui.theme.VaultSlateBlue
import com.example.ui.theme.VaultTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ChatDetailScreen(
  contact: VaultContact?,
  messages: List<ChatMessage>,
  isRecordingVoice: Boolean,
  isVoiceLocked: Boolean,
  recordingWaveform: List<Float>,
  recordingElapsedSec: Int,
  playingMessageId: String?,
  voiceSpeed: VoiceSpeed,
  silentSoundEmojis: Boolean,
  loadDecryptedBitmap: suspend (ChatMessage) -> Bitmap?,
  onBack: () -> Unit,
  onSuppressAutoLock: () -> Unit,
  onSaveDraft: (String) -> Unit,
  onSendText: (String, String?, String?) -> Unit,
  onScheduleText: (String, Long, String?, String?) -> Unit,
  onToggleReaction: (String, String) -> Unit,
  onTogglePin: (String) -> Unit,
  onToggleStar: (String) -> Unit,
  onToggleHidden: (Boolean) -> Unit,
  onSendSoundEmoji: (SoundEmoji) -> Unit,
  onReplaySoundEmoji: (SoundEmoji) -> Unit,
  onSendBuiltInSticker: (BuiltInSticker) -> Unit,
  onCreateCustomSticker: (Uri, StickerBorderStyle, (Boolean) -> Unit) -> Unit,
  onSendMedia: (Uri, Boolean, Boolean) -> Unit,
  onShredViewOnce: (String) -> Unit,
  onToggleVoiceRecord: (Boolean) -> Unit,
  onLockVoiceRecord: () -> Unit,
  onCancelVoiceRecord: () -> Unit,
  onCycleVoiceSpeed: () -> Unit,
  onToggleVoicePlay: (ChatMessage) -> Unit,
  onUpdateTimer: (AutoDestructTimer) -> Unit,
  onUpdateTransport: (TransportMode) -> Unit,
  onSimulateIncoming: () -> Unit,
  onDeleteThread: () -> Unit,
  onShowToast: (String) -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = VaultTheme.palette
  val context = LocalContext.current
  val micDeniedMessage = stringResource(R.string.chat_mic_denied)
  val scope = rememberCoroutineScope()
  val listState = rememberLazyListState()

  var draftText by remember { mutableStateOf("") }
  var draftRestored by remember { mutableStateOf(false) }
  var replyTarget by remember { mutableStateOf<ChatMessage?>(null) }
  var actionTarget by remember { mutableStateOf<ChatMessage?>(null) }
  var showScheduleDialog by remember { mutableStateOf(false) }
  var showStarredDialog by remember { mutableStateOf(false) }

  var inspectCiphertext by remember { mutableStateOf(false) }
  var showTimerMenu by remember { mutableStateOf(false) }
  var showOverflowMenu by remember { mutableStateOf(false) }
  var showDeleteDialog by remember { mutableStateOf(false) }

  var showSoundBar by remember { mutableStateOf(false) }
  var showStickerPicker by remember { mutableStateOf(false) }
  var viewOnceArmed by remember { mutableStateOf(false) }
  var pendingStickerUri by remember { mutableStateOf<Uri?>(null) }
  var activeViewOnceMessage by remember { mutableStateOf<ChatMessage?>(null) }

  // Restore encrypted draft once per chat open
  LaunchedEffect(contact?.vaultId) {
    if (!draftRestored && contact != null) {
      if (contact.draftText.isNotEmpty() && draftText.isEmpty()) {
        draftText = contact.draftText
      }
      draftRestored = true
    }
  }

  val pinnedMessage by remember(messages) {
    derivedStateOf { messages.lastOrNull { it.isPinned } }
  }
  val starredMessages by remember(messages) {
    derivedStateOf { messages.filter { it.isStarred } }
  }

  val isNearBottom by remember {
    derivedStateOf {
      val info = listState.layoutInfo
      val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
      val total = info.totalItemsCount
      total == 0 || lastVisible >= total - 2
    }
  }
  var lastSeenMessageCount by remember { mutableIntStateOf(messages.size) }
  var showNewMessagePill by remember { mutableStateOf(false) }
  var initialScrollDone by remember { mutableStateOf(false) }

  LaunchedEffect(messages.size, initialScrollDone) {
    if (!initialScrollDone && messages.isNotEmpty()) {
      listState.scrollToItem(messages.lastIndex)
      initialScrollDone = true
      lastSeenMessageCount = messages.size
      return@LaunchedEffect
    }
    if (messages.size > lastSeenMessageCount) {
      val newest = messages.lastOrNull()
      if (isNearBottom || newest?.isOutgoing == true) {
        listState.animateScrollToItem(messages.lastIndex)
        showNewMessagePill = false
      } else {
        showNewMessagePill = true
      }
    }
    lastSeenMessageCount = messages.size
  }

  LaunchedEffect(isNearBottom) {
    if (isNearBottom) showNewMessagePill = false
  }

  val mediaPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      val mime = context.contentResolver.getType(uri).orEmpty()
      val isVideo = mime.startsWith("video/")
      onSendMedia(uri, isVideo, viewOnceArmed)
      viewOnceArmed = false
    }
  }

  val stickerPhotoPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) pendingStickerUri = uri
  }

  val micPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    if (granted) onToggleVoiceRecord(viewOnceArmed) else onShowToast(micDeniedMessage)
  }

  val hasTimedMessages by remember(messages) {
    derivedStateOf { messages.any { it.expiresAt != null } }
  }
  val nowTick by produceState(initialValue = System.currentTimeMillis(), hasTimedMessages) {
    while (hasTimedMessages) {
      value = System.currentTimeMillis()
      delay(1_000L)
    }
  }

  ObsidianBackdrop(modifier = modifier.fillMaxSize()) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.statusBars)
        .navigationBarsPadding()
        .imePadding()
    ) {
      // Top Glass Header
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
          IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.chat_back), tint = TextPrimary)
          }

          if (contact != null) {
            VaultAvatar(alias = contact.alias, vaultId = contact.vaultId, size = 38.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = contact.alias,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                Text(
                  text = contact.vaultId,
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                  color = TextSecondary
                )
                Text(
                  text = if (contact.transportPreference == TransportMode.DIRECT_P2P) "· P2P" else "· RELAY",
                  style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.SemiBold
                  ),
                  color = if (contact.transportPreference == TransportMode.DIRECT_P2P) palette.accent else VaultSlateBlue
                )
              }
            }
          } else {
            Spacer(modifier = Modifier.weight(1f))
          }

          IconButton(onClick = { inspectCiphertext = !inspectCiphertext }, modifier = Modifier.testTag("chat_cipher_toggle")) {
            Icon(
              Icons.Rounded.Code,
              contentDescription = stringResource(R.string.chat_ciphertext_toggle),
              tint = if (inspectCiphertext) palette.accent else TextSecondary,
              modifier = Modifier.size(21.dp)
            )
          }

          Box {
            IconButton(onClick = { showTimerMenu = true }, modifier = Modifier.testTag("chat_timer_button")) {
              Icon(
                Icons.Rounded.Timer,
                contentDescription = stringResource(R.string.chat_timer_label),
                tint = if (contact?.autoDestruct != AutoDestructTimer.OFF) VaultAmber else TextSecondary,
                modifier = Modifier.size(21.dp)
              )
            }
            DropdownMenu(
              expanded = showTimerMenu,
              onDismissRequest = { showTimerMenu = false },
              containerColor = palette.surfaceElevated
            ) {
              AutoDestructTimer.entries.forEach { timer ->
                val selected = contact?.autoDestruct == timer
                DropdownMenuItem(
                  text = {
                    Text(
                      text = "Burn: ${timer.label}",
                      color = if (selected) palette.accent else TextPrimary,
                      fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                    )
                  },
                  onClick = {
                    showTimerMenu = false
                    onUpdateTimer(timer)
                  }
                )
              }
            }
          }

          Box {
            IconButton(onClick = { showOverflowMenu = true }, modifier = Modifier.testTag("chat_overflow_button")) {
              Icon(Icons.Rounded.MoreVert, contentDescription = "Chat options", tint = TextSecondary, modifier = Modifier.size(21.dp))
            }
            DropdownMenu(
              expanded = showOverflowMenu,
              onDismissRequest = { showOverflowMenu = false },
              containerColor = palette.surfaceElevated
            ) {
              DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.Star, contentDescription = null, tint = VaultAmber) },
                text = { Text("Starred Messages (${starredMessages.size})", color = TextPrimary) },
                onClick = {
                  showOverflowMenu = false
                  showStarredDialog = true
                }
              )
              DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = palette.accent) },
                text = {
                  Text(
                    if (contact?.isHidden == true) "Restore to Main Inbox" else "Move to Chat Vault",
                    color = TextPrimary
                  )
                },
                onClick = {
                  showOverflowMenu = false
                  val hideNow = contact?.isHidden != true
                  onToggleHidden(hideNow)
                  if (hideNow) onBack()
                }
              )
              DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.SwapHoriz, contentDescription = null, tint = palette.accent) },
                text = {
                  val next = if (contact?.transportPreference == TransportMode.DIRECT_P2P) {
                    "Switch to Blind Relay"
                  } else "Switch to Direct P2P"
                  Text(next, color = TextPrimary)
                },
                onClick = {
                  showOverflowMenu = false
                  val nextMode = if (contact?.transportPreference == TransportMode.DIRECT_P2P) {
                    TransportMode.BLIND_RELAY
                  } else TransportMode.DIRECT_P2P
                  onUpdateTransport(nextMode)
                }
              )
              DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.Shield, contentDescription = null, tint = VaultEmerald) },
                text = { Text(stringResource(R.string.chat_simulate_incoming), color = TextPrimary) },
                onClick = {
                  showOverflowMenu = false
                  onSimulateIncoming()
                }
              )
              DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = VaultCrimson) },
                text = { Text(stringResource(R.string.chat_delete_thread), color = VaultCrimson) },
                onClick = {
                  showOverflowMenu = false
                  showDeleteDialog = true
                }
              )
            }
          }
        }
      }

      // Pinned Message Banner
      pinnedMessage?.let { pinned ->
        Surface(
          color = palette.surfaceElevated.copy(alpha = 0.85f),
          border = BorderStroke(0.5.dp, palette.accent.copy(alpha = 0.35f)),
          modifier = Modifier
            .fillMaxWidth()
            .clickable {
              val idx = messages.indexOfFirst { it.id == pinned.id }
              if (idx >= 0) {
                scope.launch { listState.animateScrollToItem(idx + 1) } // +1 for banner item
              }
            }
            .testTag("pinned_message_banner")
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(Icons.Rounded.PushPin, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = pinned.decryptedBody,
              style = MaterialTheme.typography.bodySmall,
              color = TextPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { onTogglePin(pinned.id) }) {
              Icon(Icons.Rounded.Close, contentDescription = "Unpin message", tint = TextTertiary, modifier = Modifier.size(16.dp))
            }
          }
        }
      }

      // Messages Area
      Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        LazyColumn(
          state = listState,
          modifier = Modifier
            .fillMaxSize()
            .testTag("chat_messages_list"),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          item(key = "e2ee_banner", contentType = "banner") {
            ObsidianGlassCard(
              modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
              shape = RoundedCornerShape(16.dp),
              accentBorder = palette.accent.copy(alpha = 0.25f)
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.Top
              ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = palette.accent, modifier = Modifier.padding(top = 2.dp).size(16.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                  text = stringResource(R.string.chat_e2ee_banner),
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary
                )
              }
            }
          }

          items(
            items = messages,
            key = { it.id },
            contentType = { it.type.name }
          ) { message ->
            MessageBubble(
              message = message,
              showCiphertext = inspectCiphertext,
              isPlayingVoice = playingMessageId == message.id,
              voiceSpeed = voiceSpeed,
              nowMs = nowTick,
              loadDecryptedBitmap = loadDecryptedBitmap,
              onSwipeReply = { replyTarget = message },
              onLongPress = { actionTarget = message },
              onReactionTap = { emoji -> onToggleReaction(message.id, emoji) },
              onReplaySoundEmoji = onReplaySoundEmoji,
              onOpenViewOnce = { activeViewOnceMessage = message },
              onToggleVoicePlay = { onToggleVoicePlay(message) },
              onCycleVoiceSpeed = onCycleVoiceSpeed
            )
          }
        }

        androidx.compose.animation.AnimatedVisibility(
          visible = showNewMessagePill,
          enter = fadeIn() + slideInVertically(spring()) { it / 2 },
          exit = fadeOut() + slideOutVertically { it / 2 },
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 14.dp)
        ) {
          Surface(
            onClick = {
              scope.launch {
                if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
                showNewMessagePill = false
              }
            },
            shape = CircleShape,
            color = palette.surfaceElevated,
            border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.6f)),
            shadowElevation = 6.dp,
            modifier = Modifier.testTag("chat_new_message_pill")
          ) {
            Text(
              text = stringResource(R.string.chat_new_message_pill),
              style = MaterialTheme.typography.labelLarge,
              color = palette.accent,
              modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
            )
          }
        }
      }

      AnimatedVisibility(visible = showSoundBar) {
        SoundEmojiBar(silentModeEnabled = silentSoundEmojis, onSelectEmoji = onSendSoundEmoji)
      }

      AnimatedVisibility(visible = showStickerPicker) {
        StickerPickerPanel(
          onSendBuiltInSticker = onSendBuiltInSticker,
          onCreateFromPhotoClick = {
            onSuppressAutoLock()
            stickerPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
          }
        )
      }

      // Live Waveform Voice Recording Strip
      AnimatedVisibility(visible = isRecordingVoice) {
        Surface(
          color = VaultCrimson.copy(alpha = 0.14f),
          border = BorderStroke(0.5.dp, VaultCrimson.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            IconButton(onClick = onCancelVoiceRecord, modifier = Modifier.testTag("voice_cancel_button")) {
              Icon(Icons.Rounded.Close, contentDescription = "Cancel recording", tint = TextSecondary, modifier = Modifier.size(20.dp))
            }
            Text(
              text = "0:${recordingElapsedSec.toString().padStart(2, '0')}",
              style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
              color = VaultCrimson
            )
            Spacer(modifier = Modifier.width(8.dp))
            WaveformStrip(samples = recordingWaveform, activeColor = VaultCrimson, isActive = true, modifier = Modifier.weight(1f))
            Spacer(modifier = Modifier.width(6.dp))
            IconButton(onClick = onLockVoiceRecord, modifier = Modifier.testTag("voice_lock_button")) {
              Icon(
                imageVector = if (isVoiceLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                contentDescription = stringResource(R.string.voice_lock_desc),
                tint = if (isVoiceLocked) palette.accent else TextSecondary,
                modifier = Modifier.size(20.dp)
              )
            }
            if (viewOnceArmed) VaultBadge(label = "1×", tint = VaultAmber)
          }
        }
      }

      // Swipe-to-Reply Preview Strip
      replyTarget?.let { target ->
        Surface(
          color = palette.surfaceElevated.copy(alpha = 0.92f),
          border = BorderStroke(0.5.dp, palette.accent.copy(alpha = 0.4f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = if (target.isOutgoing) "Replying to you" else "Replying to ${contact?.alias ?: "peer"}",
                style = MaterialTheme.typography.labelSmall,
                color = palette.accent
              )
              Text(
                text = target.decryptedBody,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
            IconButton(onClick = { replyTarget = null }) {
              Icon(Icons.Rounded.Close, contentDescription = "Cancel reply", tint = TextTertiary, modifier = Modifier.size(18.dp))
            }
          }
        }
      }

      // Bottom Obsidian Glass Composer
      Surface(
        color = palette.surface.copy(alpha = 0.95f),
        border = BorderStroke(0.5.dp, palette.glassBorder),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
          ) {
            IconButton(
              onClick = {
                showSoundBar = !showSoundBar
                if (showSoundBar) showStickerPicker = false
              },
              modifier = Modifier.testTag("chat_sound_emoji_toggle")
            ) {
              Icon(
                Icons.Rounded.MusicNote,
                contentDescription = stringResource(R.string.sound_emoji_toggle_desc),
                tint = if (showSoundBar) palette.accent else TextSecondary,
                modifier = Modifier.size(20.dp)
              )
            }
            IconButton(
              onClick = {
                showStickerPicker = !showStickerPicker
                if (showStickerPicker) showSoundBar = false
              },
              modifier = Modifier.testTag("chat_sticker_toggle")
            ) {
              Icon(
                Icons.Rounded.AutoAwesome,
                contentDescription = stringResource(R.string.sticker_toggle_desc),
                tint = if (showStickerPicker) palette.accent else TextSecondary,
                modifier = Modifier.size(20.dp)
              )
            }
            IconButton(
              onClick = {
                onSuppressAutoLock()
                mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
              },
              modifier = Modifier.testTag("chat_attach_media_button")
            ) {
              Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = stringResource(R.string.chat_attach_media), tint = TextSecondary, modifier = Modifier.size(20.dp))
            }
            // Schedule encrypted message trigger
            IconButton(
              enabled = draftText.isNotBlank(),
              onClick = { showScheduleDialog = true },
              modifier = Modifier.testTag("chat_schedule_button")
            ) {
              Icon(
                Icons.Rounded.Schedule,
                contentDescription = "Schedule encrypted message",
                tint = if (draftText.isNotBlank()) palette.accent else TextTertiary.copy(alpha = 0.5f),
                modifier = Modifier.size(20.dp)
              )
            }
            Spacer(modifier = Modifier.weight(1f))
            Surface(
              onClick = { viewOnceArmed = !viewOnceArmed },
              shape = CircleShape,
              color = if (viewOnceArmed) VaultAmber.copy(alpha = 0.2f) else Color.Transparent,
              border = BorderStroke(1.dp, if (viewOnceArmed) VaultAmber else palette.glassBorder),
              modifier = Modifier
                .height(36.dp)
                .padding(end = 4.dp)
                .testTag("chat_view_once_toggle")
            ) {
              Row(modifier = Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  Icons.Rounded.LooksOne,
                  contentDescription = stringResource(R.string.view_once_toggle_desc),
                  tint = if (viewOnceArmed) VaultAmber else TextTertiary,
                  modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = if (viewOnceArmed) "VIEW ONCE" else "ONCE",
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.SemiBold),
                  color = if (viewOnceArmed) VaultAmber else TextTertiary
                )
              }
            }
          }

          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(start = 10.dp, end = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.Bottom
          ) {
            Surface(
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp, max = 148.dp),
              shape = RoundedCornerShape(22.dp),
              color = palette.surfaceElevated.copy(alpha = 0.85f),
              border = BorderStroke(1.dp, palette.glassBorder)
            ) {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart
              ) {
                if (draftText.isEmpty()) {
                  Text(
                    text = stringResource(R.string.chat_input_placeholder),
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextTertiary
                  )
                }
                BasicTextField(
                  value = draftText,
                  onValueChange = { next ->
                    draftText = next
                    onSaveDraft(next)
                  },
                  textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextPrimary),
                  cursorBrush = SolidColor(palette.accent),
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("chat_message_input")
                )
              }
            }

            Spacer(modifier = Modifier.width(6.dp))

            if (draftText.isNotBlank()) {
              Surface(
                onClick = {
                  val payload = draftText
                  val rId = replyTarget?.id
                  val rText = replyTarget?.decryptedBody?.take(80)
                  draftText = ""
                  replyTarget = null
                  onSendText(payload, rId, rText)
                },
                shape = CircleShape,
                color = palette.accent,
                modifier = Modifier
                  .size(48.dp)
                  .testTag("chat_send_button")
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = stringResource(R.string.chat_send), tint = ObsidianVoid, modifier = Modifier.size(21.dp))
                }
              }
            } else {
              Surface(
                onClick = {
                  if (isRecordingVoice) {
                    val once = viewOnceArmed
                    viewOnceArmed = false
                    onToggleVoiceRecord(once)
                  } else {
                    val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    if (hasMic) onToggleVoiceRecord(viewOnceArmed) else {
                      onSuppressAutoLock()
                      micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                  }
                },
                shape = CircleShape,
                color = if (isRecordingVoice) VaultCrimson else palette.surfaceElevated,
                border = BorderStroke(1.dp, if (isRecordingVoice) VaultCrimson else palette.accent.copy(alpha = 0.45f)),
                modifier = Modifier
                  .size(48.dp)
                  .testTag("chat_voice_button")
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = if (isRecordingVoice) Icons.Rounded.Stop else Icons.Rounded.Mic,
                    contentDescription = if (isRecordingVoice) stringResource(R.string.chat_stop_voice) else stringResource(R.string.chat_record_voice),
                    tint = if (isRecordingVoice) ObsidianVoid else palette.accent,
                    modifier = Modifier.size(21.dp)
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  // Long-press Reactions / Reply / Pin / Star Modal
  actionTarget?.let { msg ->
    AlertDialog(
      onDismissRequest = { actionTarget = null },
      containerColor = palette.surfaceElevated,
      title = {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          ReactionCatalog.quickReactions.forEach { emoji ->
            Surface(
              onClick = {
                actionTarget = null
                onToggleReaction(msg.id, emoji)
              },
              shape = CircleShape,
              color = if (msg.reactions.contains(emoji)) palette.accent.copy(alpha = 0.25f) else Color.Transparent,
              modifier = Modifier
                .size(42.dp)
                .testTag("reaction_pick_$emoji")
            ) {
              Box(contentAlignment = Alignment.Center) {
                Text(emoji, fontSize = 20.sp)
              }
            }
          }
        }
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          TextButton(
            onClick = {
              actionTarget = null
              replyTarget = msg
            },
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(10.dp))
              Text("Reply", color = TextPrimary)
            }
          }
          TextButton(
            onClick = {
              actionTarget = null
              onTogglePin(msg.id)
            },
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Rounded.PushPin, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(10.dp))
              Text(if (msg.isPinned) "Unpin Message" else "Pin Message", color = TextPrimary)
            }
          }
          TextButton(
            onClick = {
              actionTarget = null
              onToggleStar(msg.id)
            },
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
              Icon(
                if (msg.isStarred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                contentDescription = null,
                tint = VaultAmber,
                modifier = Modifier.size(18.dp)
              )
              Spacer(modifier = Modifier.width(10.dp))
              Text(if (msg.isStarred) "Remove Star" else "Star Message", color = TextPrimary)
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { actionTarget = null }) {
          Text("Close", color = TextSecondary)
        }
      }
    )
  }

  // Schedule Encrypted Message Dialog
  if (showScheduleDialog) {
    val options = listOf(
      "In 1 minute" to 60_000L,
      "In 15 minutes" to 15 * 60_000L,
      "In 1 hour" to 3_600_000L,
      "In 24 hours" to 24 * 3_600_000L
    )
    AlertDialog(
      onDismissRequest = { showScheduleDialog = false },
      containerColor = palette.surfaceElevated,
      title = { Text("Schedule Encrypted Message", color = TextPrimary) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            "Stored encrypted locally and dispatched automatically at your chosen time.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
          )
          options.forEach { (label, delayMs) ->
            Surface(
              onClick = {
                val payload = draftText
                val rId = replyTarget?.id
                val rText = replyTarget?.decryptedBody?.take(80)
                draftText = ""
                replyTarget = null
                showScheduleDialog = false
                onScheduleText(payload, System.currentTimeMillis() + delayMs, rId, rText)
              },
              shape = RoundedCornerShape(12.dp),
              color = palette.surface,
              border = BorderStroke(0.75.dp, palette.glassBorder),
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Text(label, color = TextPrimary, style = MaterialTheme.typography.titleSmall)
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showScheduleDialog = false }) {
          Text("Cancel", color = TextSecondary)
        }
      }
    )
  }

  // Starred Messages Dialog
  if (showStarredDialog) {
    AlertDialog(
      onDismissRequest = { showStarredDialog = false },
      containerColor = palette.surfaceElevated,
      title = { Text("Starred Messages", color = TextPrimary) },
      text = {
        if (starredMessages.isEmpty()) {
          Text("Long-press any message to star it locally.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            starredMessages.take(6).forEach { msg ->
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = palette.surface,
                border = BorderStroke(0.5.dp, palette.glassBorder),
                modifier = Modifier.fillMaxWidth()
              ) {
                Text(
                  text = msg.decryptedBody,
                  style = MaterialTheme.typography.bodySmall,
                  color = TextPrimary,
                  maxLines = 3,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.padding(10.dp)
                )
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showStarredDialog = false }) {
          Text("Done", color = palette.accent)
        }
      }
    )
  }

  pendingStickerUri?.let { uri ->
    StickerCreatorDialog(
      sourceUri = uri,
      onDismiss = { pendingStickerUri = null },
      onConfirmSend = { borderStyle ->
        onCreateCustomSticker(uri, borderStyle) {
          pendingStickerUri = null
          showStickerPicker = false
        }
      }
    )
  }

  activeViewOnceMessage?.let { msg ->
    ViewOnceMediaDialog(
      message = msg,
      loadDecryptedBitmap = loadDecryptedBitmap,
      onCloseAndShred = {
        activeViewOnceMessage = null
        onShredViewOnce(msg.id)
      }
    )
  }

  if (showDeleteDialog) {
    AlertDialog(
      onDismissRequest = { showDeleteDialog = false },
      containerColor = palette.surfaceElevated,
      title = { Text(stringResource(R.string.chat_delete_thread), color = TextPrimary) },
      text = {
        Text(
          "All encrypted messages and media blobs for this Vault ID will be overwritten and shredded immediately.",
          color = TextSecondary
        )
      },
      confirmButton = {
        TextButton(onClick = {
          showDeleteDialog = false
          onDeleteThread()
        }) {
          Text(stringResource(R.string.settings_shred_action), color = VaultCrimson)
        }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteDialog = false }) {
          Text(stringResource(R.string.settings_cancel), color = TextSecondary)
        }
      }
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
  message: ChatMessage,
  showCiphertext: Boolean,
  isPlayingVoice: Boolean,
  voiceSpeed: VoiceSpeed,
  nowMs: Long,
  loadDecryptedBitmap: suspend (ChatMessage) -> Bitmap?,
  onSwipeReply: () -> Unit,
  onLongPress: () -> Unit,
  onReactionTap: (String) -> Unit,
  onReplaySoundEmoji: (SoundEmoji) -> Unit,
  onOpenViewOnce: () -> Unit,
  onToggleVoicePlay: () -> Unit,
  onCycleVoiceSpeed: () -> Unit
) {
  val palette = VaultTheme.palette
  val view = LocalView.current
  val scope = rememberCoroutineScope()
  val swipeOffset = remember { Animatable(0f) }

  val alignment = if (message.isOutgoing) Alignment.CenterEnd else Alignment.CenterStart
  val formattedTime = remember(message.createdAt) {
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.createdAt))
  }
  val remainingBurnText = message.expiresAt?.let { expiry ->
    val diffSec = ((expiry - nowMs) / 1000L).coerceAtLeast(0L)
    when {
      diffSec >= 3600L -> "${diffSec / 3600L}h"
      diffSec >= 60L -> "${diffSec / 60L}m"
      else -> "${diffSec}s"
    }
  }

  val swipeModifier = Modifier
    .offset { IntOffset(swipeOffset.value.roundToInt(), 0) }
    .pointerInput(message.id) {
      var fired = false
      detectHorizontalDragGestures(
        onDragStart = { fired = false },
        onDragEnd = {
          if (fired) onSwipeReply()
          scope.launch { swipeOffset.animateTo(0f, spring(stiffness = 650f)) }
        },
        onDragCancel = {
          scope.launch { swipeOffset.animateTo(0f, spring(stiffness = 650f)) }
        },
        onHorizontalDrag = { _, dragAmount ->
          val next = (swipeOffset.value + dragAmount).coerceIn(0f, 120f)
          if (next >= 82f && !fired) {
            fired = true
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
          }
          scope.launch { swipeOffset.snapTo(next) }
        }
      )
    }

  if (message.type == MessageType.STICKER) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .then(swipeModifier)
        .combinedClickable(onClick = {}, onLongClick = {
          view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
          onLongPress()
        }),
      contentAlignment = alignment
    ) {
      Column(horizontalAlignment = if (message.isOutgoing) Alignment.End else Alignment.Start) {
        if (message.stickerId != null) {
          BuiltInStickerArt(stickerId = message.stickerId, size = 128.dp)
        } else {
          EncryptedPhotoPreview(
            message = message,
            loadDecryptedBitmap = loadDecryptedBitmap,
            modifier = Modifier.size(136.dp).clip(RoundedCornerShape(22.dp))
          )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = if (showCiphertext) "AES: ${message.ciphertextPreview}" else formattedTime,
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
          color = TextTertiary
        )
      }
    }
    return
  }

  val bg = if (message.isOutgoing) palette.bubbleOutgoing else palette.bubbleIncoming
  val border = if (message.isOutgoing) palette.bubbleOutgoingBorder else palette.bubbleIncomingBorder
  val shape = if (message.isOutgoing) {
    RoundedCornerShape(topStart = 18.dp, topEnd = 6.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
  } else {
    RoundedCornerShape(topStart = 6.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
  }

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .then(swipeModifier),
    contentAlignment = alignment
  ) {
    Column(horizontalAlignment = if (message.isOutgoing) Alignment.End else Alignment.Start) {
      Column(
        modifier = Modifier
          .widthIn(max = 320.dp)
          .clip(shape)
          .background(bg)
          .border(BorderStroke(0.9.dp, border), shape)
          .combinedClickable(
            onClick = {},
            onLongClick = {
              view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
              onLongPress()
            }
          )
          .padding(horizontal = 13.dp, vertical = 10.dp)
      ) {
        // Quoted reply preview inside bubble
        if (!message.replyPreviewText.isNullOrBlank()) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = ObsidianVoid.copy(alpha = 0.45f),
            border = BorderStroke(0.75.dp, palette.accent.copy(alpha = 0.4f)),
            modifier = Modifier
              .fillMaxWidth()
              .padding(bottom = 6.dp)
          ) {
            Text(
              text = message.replyPreviewText,
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
            )
          }
        }

        when (message.type) {
          MessageType.SOUND_EMOJI -> {
            val emoji = SoundEmoji.fromId(message.soundEmojiId) ?: SoundEmoji.POP
            val bounce = remember { Animatable(1f) }
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .clickable {
                  scope.launch {
                    bounce.animateTo(1.24f, spring(stiffness = 700f))
                    bounce.animateTo(1f, spring(stiffness = 380f))
                  }
                  onReplaySoundEmoji(emoji)
                }
                .padding(vertical = 2.dp, horizontal = 4.dp)
            ) {
              Text(text = emoji.glyph, fontSize = 36.sp, modifier = Modifier.scale(bounce.value))
              Spacer(modifier = Modifier.width(12.dp))
              Column {
                Text(emoji.label, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Replay sound", tint = palette.accent, modifier = Modifier.size(13.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Tap to play", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily), color = palette.accent)
                }
              }
            }
          }
          MessageType.PHOTO -> {
            if (message.isConsumed) ConsumedMediaChip("Photo opened · shredded")
            else if (message.isViewOnce) ViewOnceCapsule("View-Once Photo", "Tap to decrypt once & shred", onOpenViewOnce)
            else EncryptedPhotoPreview(message, loadDecryptedBitmap)
          }
          MessageType.VIDEO -> {
            if (message.isConsumed) ConsumedMediaChip("Video opened · shredded")
            else if (message.isViewOnce) ViewOnceCapsule("View-Once Video", "Tap to open once & shred", onOpenViewOnce)
            else {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .background(ObsidianVoid.copy(alpha = 0.6f))
                  .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Icon(Icons.Rounded.Videocam, contentDescription = null, tint = palette.accent, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                  Text("Encrypted Video Blob", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                  Text(
                    text = "AES-256-GCM · ${message.mediaMimeType ?: "video/mp4"}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = TextTertiary
                  )
                }
              }
            }
          }
          MessageType.VOICE -> {
            if (message.isConsumed) ConsumedMediaChip("Voice note listened · shredded")
            else {
              val durationSec = (message.mediaDurationMs / 1000L).coerceAtLeast(1L)
              Row(modifier = Modifier.widthIn(min = 216.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                  onClick = onToggleVoicePlay,
                  shape = CircleShape,
                  color = if (message.isViewOnce) VaultAmber.copy(alpha = 0.22f) else palette.accent.copy(alpha = 0.18f),
                  modifier = Modifier.size(44.dp)
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = if (isPlayingVoice) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                      contentDescription = if (isPlayingVoice) stringResource(R.string.chat_voice_pause) else stringResource(R.string.chat_voice_play),
                      tint = if (message.isViewOnce) VaultAmber else palette.accent,
                      modifier = Modifier.size(22.dp)
                    )
                  }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                  WaveformStrip(
                    samples = message.waveformSamples,
                    activeColor = if (message.isViewOnce) VaultAmber else palette.accent,
                    isActive = isPlayingVoice
                  )
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("0:${durationSec.toString().padStart(2, '0')}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily), color = TextSecondary)
                    if (message.isViewOnce) {
                      Text("1× LISTEN", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily), color = VaultAmber)
                    }
                  }
                }
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                  onClick = onCycleVoiceSpeed,
                  shape = RoundedCornerShape(8.dp),
                  color = ObsidianVoid.copy(alpha = 0.65f),
                  border = BorderStroke(0.75.dp, palette.accent.copy(alpha = 0.45f)),
                  modifier = Modifier.height(34.dp).testTag("voice_speed_chip")
                ) {
                  Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(
                      voiceSpeed.label,
                      style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
                      color = palette.accent
                    )
                  }
                }
              }
            }
          }
          MessageType.TEXT -> {
            Text(
              text = message.decryptedBody,
              style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 22.sp),
              color = TextPrimary
            )
          }
          MessageType.STICKER -> Unit
        }

        if (showCiphertext) {
          Spacer(modifier = Modifier.height(6.dp))
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = ObsidianVoid.copy(alpha = 0.6f),
            border = BorderStroke(0.5.dp, palette.accent.copy(alpha = 0.3f))
          ) {
            Text(
              text = "AES-GCM: ${message.ciphertextPreview}",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
              color = palette.accent.copy(alpha = 0.85f),
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
          }
        }

        Spacer(modifier = Modifier.height(5.dp))

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
          if (message.isPinned) {
            Icon(Icons.Rounded.PushPin, contentDescription = "Pinned", tint = palette.accent, modifier = Modifier.size(11.dp))
          }
          if (message.isStarred) {
            Icon(Icons.Rounded.Star, contentDescription = "Starred", tint = VaultAmber, modifier = Modifier.size(12.dp))
          }
          if (message.isScheduledPending) {
            Icon(Icons.Rounded.Schedule, contentDescription = "Scheduled", tint = VaultAmber, modifier = Modifier.size(12.dp))
            Text(
              text = "SCHEDULED $formattedTime",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
              color = VaultAmber
            )
          } else {
            Text(
              text = formattedTime,
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
              color = TextTertiary
            )
          }
          if (remainingBurnText != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Rounded.Timer, contentDescription = null, tint = VaultAmber.copy(alpha = 0.9f), modifier = Modifier.size(11.dp))
              Spacer(modifier = Modifier.width(2.dp))
              Text(remainingBurnText, style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily), color = VaultAmber.copy(alpha = 0.9f))
            }
          }
          if (message.isOutgoing && !message.isScheduledPending) {
            Text(
              text = when (message.deliveryState) {
                DeliveryState.P2P_DELIVERED -> "P2P"
                DeliveryState.RELAYED_PURGED -> "RELAY PURGED"
                DeliveryState.SEALED_LOCAL -> "SEALED"
              },
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
              color = when (message.deliveryState) {
                DeliveryState.P2P_DELIVERED -> palette.accent.copy(alpha = 0.85f)
                DeliveryState.RELAYED_PURGED -> VaultEmerald.copy(alpha = 0.85f)
                DeliveryState.SEALED_LOCAL -> TextTertiary
              }
            )
          }
        }
      }

      // Floating Emoji Reactions row
      if (message.reactions.isNotEmpty()) {
        Row(
          modifier = Modifier.padding(top = 3.dp, start = 6.dp, end = 6.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          message.reactions.forEach { emoji ->
            Surface(
              onClick = { onReactionTap(emoji) },
              shape = CircleShape,
              color = palette.surfaceElevated,
              border = BorderStroke(0.75.dp, palette.accent.copy(alpha = 0.45f))
            ) {
              Text(
                text = emoji,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ViewOnceCapsule(label: String, subtitle: String, onClick: () -> Unit) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(14.dp),
    color = VaultAmber.copy(alpha = 0.14f),
    border = BorderStroke(1.dp, VaultAmber.copy(alpha = 0.55f)),
    modifier = Modifier.fillMaxWidth()
  ) {
    Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
      Icon(Icons.Rounded.LooksOne, contentDescription = null, tint = VaultAmber, modifier = Modifier.size(24.dp))
      Spacer(modifier = Modifier.width(10.dp))
      Column {
        Text(label, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = VaultAmber)
      }
    }
  }
}

@Composable
private fun ConsumedMediaChip(label: String) {
  Row(
    modifier = Modifier
      .clip(RoundedCornerShape(10.dp))
      .background(ObsidianVoid.copy(alpha = 0.5f))
      .padding(horizontal = 10.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Icon(Icons.Rounded.Lock, contentDescription = null, tint = TextTertiary, modifier = Modifier.size(14.dp))
    Spacer(modifier = Modifier.width(6.dp))
    Text(label, style = MaterialTheme.typography.bodySmall, color = TextTertiary)
  }
}

@Composable
private fun EncryptedPhotoPreview(
  message: ChatMessage,
  loadDecryptedBitmap: suspend (ChatMessage) -> Bitmap?,
  modifier: Modifier = Modifier
) {
  val bitmap by produceState<Bitmap?>(initialValue = null, message.id) {
    value = loadDecryptedBitmap(message)
  }
  val bmp = bitmap
  if (bmp != null) {
    Image(
      bitmap = bmp.asImageBitmap(),
      contentDescription = "Decrypted encrypted image",
      contentScale = ContentScale.Crop,
      modifier = modifier
        .fillMaxWidth()
        .heightIn(min = 120.dp, max = 240.dp)
        .clip(RoundedCornerShape(12.dp))
    )
  } else {
    Box(
      modifier = modifier
        .fillMaxWidth()
        .height(100.dp)
        .clip(RoundedCornerShape(12.dp))
        .background(ObsidianVoid.copy(alpha = 0.6f)),
      contentAlignment = Alignment.Center
    ) {
      VaultBadge(label = "DECRYPTING AES-GCM…", tint = VaultTheme.palette.accent)
    }
  }
}
