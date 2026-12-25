package com.example.ui.screens

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.view.HapticFeedbackConstants
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.ime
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.LooksOne
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.core.media.rememberSafeMediaPicker
import com.example.core.perf.LocalDevicePerf
import com.example.data.transport.P2pTransferProgress
import com.example.data.transport.PeerP2pState
import com.example.ui.VoicePreviewState
import com.example.domain.model.AttachmentFileMeta
import com.example.domain.model.AutoDestructTimer
import com.example.domain.model.BuiltInSticker
import com.example.domain.model.ChatBubbleStyle
import com.example.domain.model.ChatMessage
import com.example.domain.model.ChatThemeConfig
import com.example.domain.model.DeliveryState
import com.example.domain.model.MastiCard
import com.example.domain.model.MastiDeckCatalog
import com.example.domain.model.MessageType
import com.example.domain.model.ParticleBurstStyle
import com.example.domain.model.PendingMediaUpload
import com.example.domain.model.RapidFirePoll
import com.example.domain.model.ReactionCatalog
import com.example.domain.model.SecretNotePayload
import com.example.domain.model.SoundEmoji
import com.example.domain.model.StickerBorderStyle
import com.example.domain.model.TransportMode
import com.example.domain.model.VaultContact
import com.example.domain.model.VoiceChangerPreset
import com.example.domain.model.VoiceSpeed
import com.example.domain.model.VoluntaryMoodVibe
import com.example.domain.model.detectBurstStyle
import com.example.ui.components.BuiltInStickerArt
import com.example.ui.components.ChatWallpaperLayer
import com.example.ui.components.ChatWallpaperThemeDialog
import com.example.ui.components.decorativeBubbleBackdrop
import com.example.ui.components.decorativeBubbleCornerAccent
import com.example.ui.components.decorativeBubbleShape
import com.example.ui.components.gradientLuxeBrush
import com.example.ui.components.MastiCardBubble
import com.example.ui.components.MastiDeckDialog
import com.example.ui.components.MoodVibeBar
import com.example.ui.components.ObsidianGlassCard
import com.example.ui.components.ParticleBurstOverlay
import com.example.ui.components.QuickDoodleDialog
import com.example.ui.components.RapidFirePollBubble
import com.example.ui.components.SecretScratchNoteBubble
import com.example.ui.components.SharedBucketListDialog
import com.example.ui.components.SoundEmojiBar
import com.example.ui.components.StickerCreatorDialog
import com.example.ui.components.StickerPickerPanel
import com.example.ui.components.ThemeEventPill
import com.example.ui.components.VaultAvatar
import com.example.ui.components.VaultBadge
import com.example.ui.components.ViewOnceMediaDialog
import com.example.ui.components.VoiceWaveformSeekbar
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.core.util.TimeFormatCache
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Immutable
private sealed interface ChatListRow {
  val key: String
  val contentType: String

  @Immutable
  data class MessageRow(
    val message: ChatMessage,
    val isFirstInGroup: Boolean,
    val isLastInGroup: Boolean,
    val formattedTime: String
  ) : ChatListRow {
    override val key: String get() = message.id
    override val contentType: String get() = message.type.name
  }

  @Immutable
  data class DateHeaderRow(
    override val key: String,
    val label: String
  ) : ChatListRow {
    override val contentType: String get() = "date_header"
  }
}

private const val GROUP_MAX_GAP_MS = 5L * 60L * 1000L

private fun dayBucketKey(timestampMs: Long, cal: Calendar): Int {
  cal.timeInMillis = timestampMs
  return cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
}

private fun formatDateDividerLabel(timestampMs: Long, dayKey: Int, todayKey: Int, yesterdayKey: Int): String =
  when (dayKey) {
    todayKey -> "Today"
    yesterdayKey -> "Yesterday"
    else -> TimeFormatCache.formatFullDate(timestampMs)
  }

private fun buildReversedChatRows(messages: List<ChatMessage>): List<ChatListRow> {
  if (messages.isEmpty()) return emptyList()
  // Deduplicate by message ID strictly BEFORE grouping/mapping so LazyColumn keys are guaranteed 100% unique.
  val uniqueMessages = ArrayList<ChatMessage>(messages.size)
  val seenIds = HashSet<String>(messages.size * 2)
  for (i in messages.indices) {
    val msg = messages[i]
    if (seenIds.add(msg.id)) {
      uniqueMessages.add(msg)
    }
  }
  if (uniqueMessages.isEmpty()) return emptyList()

  val cal = Calendar.getInstance()
  val nowMs = System.currentTimeMillis()
  val todayKey = dayBucketKey(nowMs, cal)
  cal.timeInMillis = nowMs
  cal.add(Calendar.DAY_OF_YEAR, -1)
  val yesterdayKey = cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)

  val chronological = ArrayList<ChatListRow>(uniqueMessages.size + 8)
  val seenDateKeys = HashSet<Int>(8)
  var prevDayKey = Int.MIN_VALUE
  var prevMsg: ChatMessage? = null

  for (i in uniqueMessages.indices) {
    val msg = uniqueMessages[i]
    val dayKey = dayBucketKey(msg.createdAt, cal)
    if (dayKey != prevDayKey) {
      if (seenDateKeys.add(dayKey)) {
        chronological.add(
          ChatListRow.DateHeaderRow(
            key = "date_$dayKey",
            label = formatDateDividerLabel(msg.createdAt, dayKey, todayKey, yesterdayKey)
          )
        )
      }
      prevDayKey = dayKey
      prevMsg = null
    }
    val nextMsg = uniqueMessages.getOrNull(i + 1)
    val nextDayKey = if (nextMsg != null) dayBucketKey(nextMsg.createdAt, cal) else Int.MIN_VALUE

    val isSystem = msg.type == MessageType.THEME_EVENT
    val prevSameGroup = prevMsg != null &&
      !isSystem &&
      prevMsg.type != MessageType.THEME_EVENT &&
      prevMsg.isOutgoing == msg.isOutgoing &&
      (msg.createdAt - prevMsg.createdAt) in 0L..GROUP_MAX_GAP_MS
    val nextSameGroup = nextMsg != null &&
      !isSystem &&
      nextDayKey == dayKey &&
      nextMsg.type != MessageType.THEME_EVENT &&
      nextMsg.isOutgoing == msg.isOutgoing &&
      (nextMsg.createdAt - msg.createdAt) in 0L..GROUP_MAX_GAP_MS

    chronological.add(
      ChatListRow.MessageRow(
        message = msg,
        isFirstInGroup = !prevSameGroup,
        isLastInGroup = !nextSameGroup,
        formattedTime = TimeFormatCache.formatShortTime(msg.createdAt)
      )
    )
    prevMsg = msg
  }
  return chronological.asReversed()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(
  contact: VaultContact?,
  fallbackPeerId: String = "",
  allContacts: List<VaultContact> = emptyList(),
  messages: List<ChatMessage>,
  isLoadingMessages: Boolean = false,
  pendingUploads: List<PendingMediaUpload> = emptyList(),
  hasOlderMessages: Boolean,
  chatTheme: ChatThemeConfig,
  customStickers: List<ChatMessage>,
  voluntaryMood: VoluntaryMoodVibe,
  isRecordingVoice: Boolean,
  isVoiceLocked: Boolean,
  isRecordingPaused: Boolean = false,
  voicePreview: VoicePreviewState? = null,
  recordingWaveform: List<Float>,
  recordingElapsedSec: Int,
  playingMessageId: String?,
  playbackProgress: Float = 0f,
  voiceSpeed: VoiceSpeed,
  silentSoundEmojis: Boolean,
  sendOriginalImages: Boolean = false,
  maxMediaLimitLabel: String = "500 MB",
  onToggleSendOriginalImages: (Boolean) -> Unit = {},
  isOnline: Boolean = true,
  peerP2pState: PeerP2pState = PeerP2pState.OFFLINE_STANDBY,
  p2pTransferProgress: Map<String, P2pTransferProgress> = emptyMap(),
  onConnectP2p: () -> Unit = {},
  loadDecryptedBitmap: suspend (ChatMessage) -> Bitmap?,
  loadFullImageBitmap: suspend (ChatMessage) -> Bitmap? = loadDecryptedBitmap,
  onDecryptMediaToTempFile: suspend (ChatMessage, ((Float) -> Unit)?) -> Result<File> = { _, _ -> Result.failure(IllegalStateException("Media viewer unavailable")) },
  onShredTempPreviewFile: (File?) -> Unit = {},
  loadWallpaperBitmap: suspend (String?) -> Bitmap?,
  onLoadOlderMessages: () -> Unit,
  onOpenSafetyNumber: () -> Unit,
  onOpenContactProfile: () -> Unit,
  onSaveChatTheme: (ChatThemeConfig, Boolean, Uri?) -> Unit,
  onSelectVoluntaryMood: (VoluntaryMoodVibe) -> Unit,
  onSendMastiCard: (MastiCard) -> Unit,
  onSendRapidFirePoll: (RapidFirePoll) -> Unit,
  onVoteRapidFirePoll: (String, Int) -> Unit,
  onSendSecretNote: (String) -> Unit,
  onRevealSecretNote: (String) -> Unit,
  onResendCustomSticker: (ChatMessage) -> Unit,
  onBack: () -> Unit,
  onSuppressAutoLock: () -> Unit,
  onSaveDraft: (String) -> Unit,
  onSendText: (String, String?, String?, Boolean) -> Unit,
  onScheduleText: (String, Long, String?, String?) -> Unit,
  onEditMessage: (String, String) -> Unit,
  onDeleteMessageForMe: (String) -> Unit = {},
  onDeleteMessageForEveryone: (String) -> Unit,
  onBatchDeleteMessagesForMe: (List<String>) -> Unit = {},
  onBatchDeleteMessages: (List<String>) -> Unit = {},
  onBatchStarMessages: (List<String>, Boolean) -> Unit = { _, _ -> },
  onForwardMessages: (String, String, List<ChatMessage>) -> Unit = { _, _, _ -> },
  onSendDoodleBytes: (ByteArray) -> Unit = {},
  onAddBucketItem: (String) -> Unit = {},
  onToggleBucketItem: (String) -> Unit = {},
  onDeleteBucketItem: (String) -> Unit = {},
  onToggleReaction: (String, String) -> Unit,
  onTogglePin: (String) -> Unit,
  onToggleStar: (String) -> Unit,
  onToggleHidden: (Boolean) -> Unit,
  onSendSoundEmoji: (SoundEmoji) -> Unit,
  onReplaySoundEmoji: (SoundEmoji) -> Unit,
  onSendBuiltInSticker: (BuiltInSticker) -> Unit,
  onCreateCustomSticker: (Uri, StickerBorderStyle, (Boolean) -> Unit) -> Unit,
  onSendMedia: (Uri, Boolean, Boolean) -> Unit,
  onSendCameraPhoto: (Bitmap, Boolean) -> Unit,
  onSendAudio: (Uri, Boolean) -> Unit,
  onSendFile: (Uri) -> Unit,
  onShredViewOnce: (String) -> Unit,
  onToggleVoiceRecord: (Boolean) -> Unit,
  onLockVoiceRecord: () -> Unit,
  onPauseOrResumeVoiceRecord: () -> Unit = {},
  onStopVoiceForPreview: (Boolean) -> Unit = {},
  onTogglePreviewPlay: () -> Unit = {},
  onSeekPreview: (Float) -> Unit = {},
  onSendVoicePreview: () -> Unit = {},
  onDiscardVoicePreview: () -> Unit = {},
  onCancelVoiceRecord: () -> Unit,
  onCycleVoiceSpeed: () -> Unit,
  bubbleVoicePresetOverrides: Map<String, VoiceChangerPreset> = emptyMap(),
  onSelectPreviewVoicePreset: (VoiceChangerPreset) -> Unit = {},
  onCycleBubbleVoicePreset: (ChatMessage) -> Unit = {},
  onToggleVoicePlay: (ChatMessage) -> Unit,
  onSeekVoiceMessage: (String, Float) -> Unit = { _, _ -> },
  onUpdateTimer: (AutoDestructTimer) -> Unit,
  onUpdateTransport: (TransportMode) -> Unit,
  onSimulateIncoming: () -> Unit,
  onDeleteThread: () -> Unit,
  onShowToast: (String) -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = VaultTheme.palette
  val perf = LocalDevicePerf.current
  val context = LocalContext.current
  val micDeniedMessage = stringResource(R.string.chat_mic_denied)
  val scope = rememberCoroutineScope()
  val chatKey = remember(contact?.vaultId, fallbackPeerId) {
    (contact?.vaultId ?: fallbackPeerId).uppercase()
  }
  val listState = remember(chatKey) { androidx.compose.foundation.lazy.LazyListState(firstVisibleItemIndex = 0) }

  val draftFieldState = remember(contact?.vaultId) { mutableStateOf(TextFieldValue("")) }
  var draftRestored by remember(contact?.vaultId) { mutableStateOf(false) }
  var replyTarget by remember { mutableStateOf<ChatMessage?>(null) }
  var highlightedMessageId by remember { mutableStateOf<String?>(null) }
  var actionTarget by remember { mutableStateOf<ChatMessage?>(null) }
  var showScheduleDialog by remember { mutableStateOf(false) }
  var showStarredDialog by remember { mutableStateOf(false) }
  var showWallpaperDialog by remember { mutableStateOf(false) }
  var showMastiDeck by remember { mutableStateOf(false) }
  var showMoodStrip by remember { mutableStateOf(false) }
  var showAttachmentSheet by remember { mutableStateOf(false) }
  var showDoodleDialog by remember { mutableStateOf(false) }
  var showBucketListDialog by remember { mutableStateOf(false) }
  var showSendOptionsMenu by remember { mutableStateOf(false) }
  var showForwardDialog by remember { mutableStateOf(false) }
  var showBatchDeleteDialog by remember { mutableStateOf(false) }
  var selectedMessageIds by remember { mutableStateOf<Set<String>>(emptySet()) }
  var editingTarget by remember { mutableStateOf<ChatMessage?>(null) }
  var pendingWallpaperUri by remember { mutableStateOf<Uri?>(null) }

  BackHandler(enabled = selectedMessageIds.isNotEmpty()) {
    selectedMessageIds = emptySet()
  }

  var burstStyle by remember { mutableStateOf<ParticleBurstStyle?>(null) }
  var burstToken by remember { mutableIntStateOf(0) }

  var inspectCiphertext by remember { mutableStateOf(false) }
  var showTimerMenu by remember { mutableStateOf(false) }
  var showOverflowMenu by remember { mutableStateOf(false) }
  var showDeleteDialog by remember { mutableStateOf(false) }

  var showSoundBar by remember { mutableStateOf(false) }
  var showStickerPicker by remember { mutableStateOf(false) }
  var viewOnceArmed by remember { mutableStateOf(false) }
  var pendingStickerUri by remember { mutableStateOf<Uri?>(null) }
  var activeViewOnceMessage by remember { mutableStateOf<ChatMessage?>(null) }
  var activeMediaViewerMessage by remember { mutableStateOf<ChatMessage?>(null) }
  var pendingScrollToUserSend by remember(chatKey) { mutableStateOf(false) }
  // Captures (anchorRowKey, firstVisibleItemScrollOffset) before prepending older pages so the viewport stays frozen
  var pendingScrollAnchor by remember(chatKey) { mutableStateOf<Pair<String, Int>?>(null) }

  // Buffer non-urgent background emissions (ACKs, polls) while the user is actively scrolling/flinging
  // so LazyColumn never freezes or swaps rows mid-gesture.
  var displayedMessages by remember(chatKey) { mutableStateOf(messages) }
  var pendingBufferedMessages by remember(chatKey) { mutableStateOf<List<ChatMessage>?>(null) }

  LaunchedEffect(messages, pendingScrollToUserSend, pendingScrollAnchor) {
    val isScrolling = listState.isScrollInProgress
    val prevLast = displayedMessages.lastOrNull()
    val nextLast = messages.lastOrNull()
    val hasNewTailMessage = nextLast != null &&
      nextLast.id != prevLast?.id &&
      nextLast.createdAt >= (prevLast?.createdAt ?: 0L)
    val mustApplyImmediately = !isScrolling ||
      displayedMessages.isEmpty() ||
      pendingScrollToUserSend ||
      pendingScrollAnchor != null ||
      hasNewTailMessage
    if (mustApplyImmediately) {
      pendingBufferedMessages = null
      displayedMessages = messages
    } else {
      pendingBufferedMessages = messages
    }
  }

  LaunchedEffect(listState, chatKey) {
    snapshotFlow { listState.isScrollInProgress }
      .collect { scrolling ->
        if (!scrolling) {
          val buffered = pendingBufferedMessages
          if (buffered != null) {
            pendingBufferedMessages = null
            displayedMessages = buffered
          }
        }
      }
  }

  val showLoadOlder = hasOlderMessages && displayedMessages.isNotEmpty()

  // In-chat encrypted search state (filtered strictly on Dispatchers.Default)
  var showSearchBar by remember { mutableStateOf(false) }
  var searchQuery by remember { mutableStateOf("") }
  var searchMatchIndex by remember { mutableIntStateOf(0) }

  // Slide-up-to-lock drag hint state
  val micLockOffsetY = remember { Animatable(0f) }
  val density = LocalDensity.current
  val view = LocalView.current
  val lockSlideThresholdPx = with(density) { 64.dp.toPx() }
  var pendingMicDragHint by remember { mutableStateOf(false) }

  val searchMatches by produceState<List<Int>>(initialValue = emptyList(), searchQuery, displayedMessages) {
    val q = searchQuery.trim()
    if (q.isEmpty()) {
      value = emptyList()
      searchMatchIndex = 0
    } else {
      val computed = withContext(Dispatchers.Default) {
        displayedMessages.mapIndexedNotNull { idx, msg ->
          if (!msg.isDeleted && msg.type == MessageType.TEXT &&
            msg.decryptedBody.contains(q, ignoreCase = true)
          ) idx else null
        }
      }
      value = computed
      searchMatchIndex = if (computed.isEmpty()) 0 else computed.lastIndex
    }
  }

  val activeSearchMessageId = remember(searchMatches, searchMatchIndex, displayedMessages) {
    val listIdx = searchMatches.getOrNull(searchMatchIndex) ?: return@remember null
    displayedMessages.getOrNull(listIdx)?.id
  }

  // Seed initial rows synchronously on Frame 1 when cached messages exist (zero blank flash),
  // then offload every subsequent rebuild off the Main thread onto Dispatchers.Default.
  val initialRowsPair = remember(chatKey) { displayedMessages to buildReversedChatRows(displayedMessages) }
  val rowsState by produceState(initialValue = initialRowsPair, key1 = displayedMessages) {
    if (displayedMessages === value.first) return@produceState
    val target = displayedMessages
    val built = withContext(Dispatchers.Default) {
      buildReversedChatRows(target)
    }
    value = target to built
  }
  val reversedRows = rowsState.second
  val msgIdToRowIndex = remember(reversedRows) {
    val map = HashMap<String, Int>(reversedRows.size)
    reversedRows.forEachIndexed { idx, row ->
      if (row is ChatListRow.MessageRow) map[row.message.id] = idx
    }
    map
  }
  val reversedPendingUploads = remember(pendingUploads) { pendingUploads.asReversed() }
  val reversedIndexForMsg: (Int) -> Int = { msgIdx ->
    val targetId = displayedMessages.getOrNull(msgIdx)?.id
    val rowIdx = if (targetId != null) msgIdToRowIndex[targetId] else null
    // +1 accounts for fixed CHAT_BOTTOM_ANCHOR at index 0
    ((rowIdx ?: (displayedMessages.lastIndex - msgIdx)) + pendingUploads.size + 1).coerceAtLeast(1)
  }

  val jumpToSearchMatch: (Int) -> Unit = { targetMatchPos ->
    if (searchMatches.isNotEmpty()) {
      val safePos = ((targetMatchPos % searchMatches.size) + searchMatches.size) % searchMatches.size
      searchMatchIndex = safePos
      val msgIdx = searchMatches[safePos]
      scope.launch { listState.animateScrollToItem(reversedIndexForMsg(msgIdx)) }
    }
  }

  LaunchedEffect(searchMatches) {
    if (showSearchBar && searchQuery.isNotBlank() && searchMatches.isNotEmpty()) {
      val msgIdx = searchMatches[searchMatchIndex.coerceIn(0, searchMatches.lastIndex)]
      listState.animateScrollToItem(reversedIndexForMsg(msgIdx))
    } else if (searchMatches.isEmpty()) {
      searchMatchIndex = 0
    }
  }

  LaunchedEffect(displayedMessages) {
    val hasActiveTarget = selectedMessageIds.isNotEmpty() ||
      replyTarget != null ||
      actionTarget != null ||
      editingTarget != null ||
      activeViewOnceMessage != null ||
      activeMediaViewerMessage != null
    if (!hasActiveTarget) return@LaunchedEffect

    val snapshot = displayedMessages
    val activeIds = withContext(Dispatchers.Default) {
      snapshot.mapTo(mutableSetOf()) { it.id }
    }
    if (selectedMessageIds.isNotEmpty()) {
      val pruned = selectedMessageIds.intersect(activeIds)
      if (pruned.size != selectedMessageIds.size) {
        selectedMessageIds = pruned
        if (pruned.isEmpty()) showBatchDeleteDialog = false
      }
    }
    if (replyTarget != null && replyTarget?.id !in activeIds) {
      replyTarget = null
    }
    if (actionTarget != null && actionTarget?.id !in activeIds) {
      actionTarget = null
    }
    if (editingTarget != null && editingTarget?.id !in activeIds) {
      editingTarget = null
    }
    if (activeViewOnceMessage != null && activeViewOnceMessage?.id !in activeIds) {
      activeViewOnceMessage = null
    }
    if (activeMediaViewerMessage != null && activeMediaViewerMessage?.id !in activeIds) {
      activeMediaViewerMessage = null
    }
  }

  val triggerBurst: (ParticleBurstStyle) -> Unit = { style ->
    burstStyle = style
    burstToken += 1
  }

  val wallpaperBitmap by produceState<Bitmap?>(initialValue = null, chatTheme.galleryBlobName) {
    value = loadWallpaperBitmap(chatTheme.galleryBlobName)
  }

  // Restore encrypted draft once per chat open with cursor placed cleanly at the end
  LaunchedEffect(contact?.vaultId, contact?.draftText) {
    if (!draftRestored && contact != null) {
      if (contact.draftText.isNotEmpty() && draftFieldState.value.text.isEmpty()) {
        draftFieldState.value = TextFieldValue(
          text = contact.draftText,
          selection = TextRange(contact.draftText.length)
        )
      }
      draftRestored = true
    }
  }

  LaunchedEffect(highlightedMessageId) {
    if (highlightedMessageId != null) {
      delay(1_400L)
      highlightedMessageId = null
    }
  }

  val pinnedMessage by remember(displayedMessages) {
    derivedStateOf { displayedMessages.lastOrNull { it.isPinned } }
  }
  val starredMessages by remember(displayedMessages) {
    derivedStateOf { displayedMessages.filter { it.isStarred } }
  }

  val isScrolledUp by remember {
    derivedStateOf {
      // Index 0 is the fixed CHAT_BOTTOM_ANCHOR, index 1 is the newest message
      listState.firstVisibleItemIndex > 1
    }
  }
  val isPinnedAtBottom by remember {
    derivedStateOf {
      listState.firstVisibleItemIndex == 0 ||
        (listState.firstVisibleItemIndex == 1 && listState.firstVisibleItemScrollOffset == 0)
    }
  }
  var lastSeenMessageCount by remember(chatKey) { mutableIntStateOf(displayedMessages.size) }
  var lastSeenNewestId by remember(chatKey) { mutableStateOf(displayedMessages.lastOrNull()?.id) }
  var showNewMessagePill by remember(chatKey) { mutableStateOf(false) }
  var unreadSinceScrollUp by remember(chatKey) { mutableIntStateOf(0) }
  var prevPendingUploadsSize by remember(chatKey) { mutableIntStateOf(pendingUploads.size) }
  val imeBottomPx = WindowInsets.ime.getBottom(density)
  var wasImeOpen by remember(chatKey) { mutableStateOf(false) }

  // Keep index 0 anchored above the composer/reply strip ONLY when literally pinned at bottom and idle
  LaunchedEffect(replyTarget?.id) {
    if (isPinnedAtBottom && !listState.isScrollInProgress) {
      listState.scrollToItem(0)
      showNewMessagePill = false
      unreadSinceScrollUp = 0
    }
  }

  // Keep newest message anchored on IME open/close ONLY when literally pinned at bottom and idle
  LaunchedEffect(imeBottomPx > 0) {
    val imeOpen = imeBottomPx > 0
    if (wasImeOpen != imeOpen && isPinnedAtBottom && !listState.isScrollInProgress) {
      listState.scrollToItem(0)
      showNewMessagePill = false
      unreadSinceScrollUp = 0
    }
    wasImeOpen = imeOpen
  }

  val newestMessageId = displayedMessages.lastOrNull()?.id
  val newestRowIsCommitted = newestMessageId != null && msgIdToRowIndex[newestMessageId] != null

  // Never include reversedRows in keys so status transitions (Sending -> Encrypted -> Delivered) never trigger scrolls
  LaunchedEffect(displayedMessages.size, newestMessageId, newestRowIsCommitted) {
    val newest = displayedMessages.lastOrNull()
    val delta = (displayedMessages.size - lastSeenMessageCount).coerceAtLeast(0)
    val anchor = pendingScrollAnchor

    if (anchor != null && delta > 0) {
      val (anchorKey, anchorOffset) = anchor
      if (anchorKey.isNotBlank()) {
        val matchingRows = if (rowsState.first === displayedMessages) {
          rowsState.second
        } else {
          withContext(Dispatchers.Default) { buildReversedChatRows(displayedMessages) }
        }
        val rowIdx = matchingRows.indexOfFirst { it.key == anchorKey }
        if (rowIdx >= 0) {
          // +1 accounts for fixed CHAT_BOTTOM_ANCHOR at index 0
          val targetIdx = (rowIdx + pendingUploads.size + 1).coerceAtLeast(1)
          if (listState.firstVisibleItemIndex != targetIdx || listState.firstVisibleItemScrollOffset != anchorOffset) {
            listState.scrollToItem(
              index = targetIdx,
              scrollOffset = anchorOffset
            )
          }
        }
      }
      pendingScrollAnchor = null
      lastSeenMessageCount = displayedMessages.size
      lastSeenNewestId = newest?.id
      return@LaunchedEffect
    }

    val newestIsNew = newest != null && (
      lastSeenNewestId == null ||
        (newest.id != lastSeenNewestId && displayedMessages.any { it.id == lastSeenNewestId })
      )
    val isPrependOnly = delta > 0 && !newestIsNew
    if (!isPrependOnly && newestIsNew) {
      // Wait for produceState to commit the new row before scrolling to index 0
      if (!newestRowIsCommitted) return@LaunchedEffect
      val isNearBottom = listState.firstVisibleItemIndex <= 2
      if (pendingScrollToUserSend || newest.isOutgoing || isNearBottom) {
        pendingScrollToUserSend = false
        listState.scrollToItem(0)
        showNewMessagePill = false
        unreadSinceScrollUp = 0
      } else {
        unreadSinceScrollUp += 1
        showNewMessagePill = true
      }
    }
    lastSeenMessageCount = displayedMessages.size
    lastSeenNewestId = newest?.id
  }

  LaunchedEffect(pendingUploads.size) {
    if (pendingUploads.size > prevPendingUploadsSize) {
      listState.scrollToItem(0)
      showNewMessagePill = false
      unreadSinceScrollUp = 0
    }
    prevPendingUploadsSize = pendingUploads.size
  }

  LaunchedEffect(isScrolledUp) {
    if (!isScrolledUp) {
      showNewMessagePill = false
      unreadSinceScrollUp = 0
    }
  }

  val mediaPicker = rememberSafeMediaPicker(
    onUriSelected = { uri ->
      val mime = context.contentResolver.getType(uri).orEmpty()
      val isVideo = mime.startsWith("video/")
      onSendMedia(uri, isVideo, viewOnceArmed)
      viewOnceArmed = false
    },
    onFailure = onShowToast
  )

  val videoPicker = rememberSafeMediaPicker(
    onUriSelected = { uri ->
      onSendMedia(uri, true, viewOnceArmed)
      viewOnceArmed = false
    },
    onFailure = onShowToast
  )

  val audioFilePicker = rememberSafeMediaPicker(
    onUriSelected = { uri ->
      onSendAudio(uri, viewOnceArmed)
      viewOnceArmed = false
    },
    onFailure = onShowToast
  )

  val anyFilePicker = rememberSafeMediaPicker(
    onUriSelected = { uri -> onSendFile(uri) },
    onFailure = onShowToast
  )

  val cameraCaptureLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.TakePicturePreview()
  ) { bitmap ->
    if (bitmap != null) {
      onSendCameraPhoto(bitmap, viewOnceArmed)
      viewOnceArmed = false
    }
  }

  val cameraPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    if (granted) {
      runCatching {
        onSuppressAutoLock()
        cameraCaptureLauncher.launch(null)
      }.onFailure {
        onShowToast("Camera unavailable on this device")
      }
    } else {
      onShowToast("Camera permission denied")
    }
  }

  val stickerPhotoPicker = rememberSafeMediaPicker(
    onUriSelected = { uri -> pendingStickerUri = uri },
    onFailure = onShowToast
  )

  val micPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    if (granted) onToggleVoiceRecord(viewOnceArmed) else onShowToast(micDeniedMessage)
  }

  val hasTimedMessages by remember(displayedMessages) {
    derivedStateOf { displayedMessages.any { it.expiresAt != null } }
  }
  val nowTick by produceState(initialValue = System.currentTimeMillis(), hasTimedMessages) {
    while (hasTimedMessages) {
      value = System.currentTimeMillis()
      delay(1_000L)
    }
  }

  val wallpaperPicker = rememberSafeMediaPicker(
    onUriSelected = { uri -> pendingWallpaperUri = uri },
    onFailure = onShowToast
  )

  Box(modifier = modifier.fillMaxSize()) {
    ChatWallpaperLayer(
      config = chatTheme,
      wallpaperBitmap = wallpaperBitmap
    )
    Column(
      modifier = Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.statusBars)
        .navigationBarsPadding()
        .imePadding()
    ) {
      // Top Glass Header (switches cleanly into Multi-Select contextual toolbar)
      Surface(
        color = if (selectedMessageIds.isNotEmpty()) palette.surfaceElevated else palette.surface.copy(alpha = 0.9f),
        border = BorderStroke(0.5.dp, if (selectedMessageIds.isNotEmpty()) palette.accent.copy(alpha = 0.5f) else palette.glassBorder),
        modifier = Modifier.fillMaxWidth()
      ) {
        if (selectedMessageIds.isNotEmpty()) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 6.dp, vertical = 8.dp)
              .testTag("chat_multiselect_toolbar"),
            verticalAlignment = Alignment.CenterVertically
          ) {
            IconButton(onClick = { selectedMessageIds = emptySet() }, modifier = Modifier.testTag("multiselect_close")) {
              Icon(Icons.Rounded.Close, contentDescription = "Exit selection", tint = TextPrimary)
            }
            Text(
              text = "${selectedMessageIds.size} selected",
              style = MaterialTheme.typography.titleMedium,
              color = palette.accent,
              modifier = Modifier.weight(1f)
            )
            IconButton(
              onClick = {
                val chosen = displayedMessages.filter { it.id in selectedMessageIds }
                  .sortedBy { it.createdAt }
                  .joinToString("\n") { it.decryptedBody }
                runCatching {
                  val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                  cm?.setPrimaryClip(ClipData.newPlainText("VaultChat", chosen))
                  onShowToast("Copied ${selectedMessageIds.size} message(s)")
                }.onFailure { onShowToast("Could not copy messages") }
                selectedMessageIds = emptySet()
              },
              modifier = Modifier.testTag("multiselect_copy")
            ) {
              Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy selected", tint = TextPrimary)
            }
            IconButton(
              onClick = {
                val ids = selectedMessageIds.toList()
                val allStarred = displayedMessages.filter { it.id in selectedMessageIds }.all { it.isStarred }
                onBatchStarMessages(ids, !allStarred)
                selectedMessageIds = emptySet()
              },
              modifier = Modifier.testTag("multiselect_star")
            ) {
              Icon(Icons.Rounded.Star, contentDescription = "Star selected", tint = VaultAmber)
            }
            IconButton(
              onClick = { showForwardDialog = true },
              modifier = Modifier.testTag("multiselect_forward")
            ) {
              Icon(Icons.AutoMirrored.Rounded.Forward, contentDescription = "Forward selected", tint = palette.accent)
            }
            IconButton(
              onClick = { showBatchDeleteDialog = true },
              modifier = Modifier.testTag("multiselect_delete")
            ) {
              Icon(Icons.Rounded.DeleteForever, contentDescription = "Delete selected", tint = VaultCrimson)
            }
          }
        } else {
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
            Row(
              modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onOpenContactProfile)
                .padding(vertical = 2.dp, horizontal = 2.dp)
                .testTag("chat_header_profile"),
              verticalAlignment = Alignment.CenterVertically
            ) {
              VaultAvatar(alias = contact.alias, vaultId = contact.vaultId, size = 38.dp)
              Spacer(modifier = Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text(
                    text = contact.alias,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                  )
                  if (contact.verified) {
                    Spacer(modifier = Modifier.width(5.dp))
                    Icon(
                      imageVector = Icons.Rounded.VerifiedUser,
                      contentDescription = "Safety number verified",
                      tint = VaultEmerald,
                      modifier = Modifier.size(14.dp)
                    )
                  }
                }
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  Text(
                    text = contact.vaultId,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = TextSecondary
                  )
                  val p2pColor = when (peerP2pState) {
                    PeerP2pState.P2P_DIRECT -> VaultEmerald
                    PeerP2pState.CONNECTING, PeerP2pState.NAT_FAILED -> VaultAmber
                    PeerP2pState.OFFLINE_STANDBY -> TextTertiary
                  }
                  Text(
                    text = "· ${peerP2pState.label}",
                    style = MaterialTheme.typography.labelSmall.copy(
                      fontFamily = JetBrainsMonoFamily,
                      fontWeight = FontWeight.SemiBold
                    ),
                    color = p2pColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable(enabled = !peerP2pState.isDirectOpen) {
                      onConnectP2p()
                    }
                  )
                }
              }
            }
          } else if (fallbackPeerId.isNotBlank()) {
            val p2pColor = when (peerP2pState) {
              PeerP2pState.P2P_DIRECT -> VaultEmerald
              PeerP2pState.CONNECTING, PeerP2pState.NAT_FAILED -> VaultAmber
              PeerP2pState.OFFLINE_STANDBY -> TextTertiary
            }
            Row(
              modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .padding(vertical = 2.dp, horizontal = 2.dp)
                .testTag("chat_header_fallback"),
              verticalAlignment = Alignment.CenterVertically
            ) {
              VaultAvatar(alias = fallbackPeerId, vaultId = fallbackPeerId, size = 38.dp)
              Spacer(modifier = Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = fallbackPeerId,
                  style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                  color = TextPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                Text(
                  text = peerP2pState.label,
                  style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.SemiBold
                  ),
                  color = p2pColor,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.clickable(enabled = !peerP2pState.isDirectOpen) {
                    onConnectP2p()
                  }
                )
              }
            }
          } else {
            Spacer(modifier = Modifier.weight(1f))
          }

          IconButton(
            onClick = {
              showSearchBar = !showSearchBar
              if (!showSearchBar) searchQuery = ""
            },
            modifier = Modifier.testTag("chat_search_toggle")
          ) {
            Icon(
              Icons.Rounded.Search,
              contentDescription = "Search chat messages",
              tint = if (showSearchBar) palette.accent else TextSecondary,
              modifier = Modifier.size(21.dp)
            )
          }

          IconButton(onClick = { inspectCiphertext = !inspectCiphertext }, modifier = Modifier.testTag("chat_cipher_toggle")) {
            Icon(
              Icons.Rounded.Code,
              contentDescription = stringResource(R.string.chat_ciphertext_toggle),
              tint = if (inspectCiphertext) palette.accent else TextSecondary,
              modifier = Modifier.size(21.dp)
            )
          }

          IconButton(onClick = { showTimerMenu = true }, modifier = Modifier.testTag("chat_timer_button")) {
            Icon(
              Icons.Rounded.Timer,
              contentDescription = stringResource(R.string.chat_timer_label),
              tint = if (contact != null && contact.autoDestruct != AutoDestructTimer.OFF) VaultAmber else TextSecondary,
              modifier = Modifier.size(21.dp)
            )
          }
          if (showTimerMenu) {
            val timerSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
              onDismissRequest = { showTimerMenu = false },
              sheetState = timerSheetState,
              containerColor = palette.surfaceElevated,
              dragHandle = null
            ) {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 20.dp, vertical = 18.dp)
                  .navigationBarsPadding()
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Timer,
                    contentDescription = null,
                    tint = if (contact != null && contact.autoDestruct != AutoDestructTimer.OFF) VaultAmber else VaultEmerald,
                    modifier = Modifier.size(22.dp)
                  )
                  Spacer(modifier = Modifier.width(10.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = "Disappearing Messages",
                      style = MaterialTheme.typography.titleMedium,
                      color = TextPrimary
                    )
                    Text(
                      text = "Applies only to this chat with ${contact?.alias ?: fallbackPeerId}",
                      style = MaterialTheme.typography.bodySmall,
                      color = TextTertiary
                    )
                  }
                }
                Spacer(modifier = Modifier.height(14.dp))
                AutoDestructTimer.quickChoices.forEach { timer ->
                  val selected = (contact?.autoDestruct ?: AutoDestructTimer.OFF) == timer
                  val optionDesc = when (timer) {
                    AutoDestructTimer.OFF -> "Keep all messages forever and clear active countdowns"
                    AutoDestructTimer.THIRTY_SEC -> "Auto-delete new messages 30 seconds after sending"
                    AutoDestructTimer.ONE_HOUR -> "Auto-delete new messages 1 hour after sending"
                    AutoDestructTimer.TWENTY_FOUR_HOURS -> "Auto-delete new messages 24 hours after sending"
                    else -> "Auto-delete new messages after ${timer.label}"
                  }
                  Surface(
                    onClick = {
                      showTimerMenu = false
                      onUpdateTimer(timer)
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) {
                      (if (timer == AutoDestructTimer.OFF) VaultEmerald else VaultAmber).copy(alpha = 0.14f)
                    } else {
                      palette.voidBg.copy(alpha = 0.5f)
                    },
                    border = BorderStroke(
                      width = 1.dp,
                      color = if (selected) {
                        if (timer == AutoDestructTimer.OFF) VaultEmerald else VaultAmber
                      } else {
                        palette.glassBorder
                      }
                    ),
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(vertical = 4.dp)
                      .testTag("chat_timer_option_${timer.name.lowercase()}")
                  ) {
                    Row(
                      modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                      verticalAlignment = Alignment.CenterVertically
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = if (timer == AutoDestructTimer.OFF) "Off (Keep Forever)" else timer.label,
                          style = MaterialTheme.typography.titleSmall,
                          color = if (selected) {
                            if (timer == AutoDestructTimer.OFF) VaultEmerald else VaultAmber
                          } else TextPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                          text = optionDesc,
                          style = MaterialTheme.typography.bodySmall,
                          color = TextTertiary
                        )
                      }
                      if (selected) {
                        Icon(
                          imageVector = Icons.Rounded.CheckCircle,
                          contentDescription = "Selected",
                          tint = if (timer == AutoDestructTimer.OFF) VaultEmerald else VaultAmber,
                          modifier = Modifier.size(20.dp)
                        )
                      }
                    }
                  }
                }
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
                leadingIcon = { Icon(Icons.Rounded.Palette, contentDescription = null, tint = Color(chatTheme.bubbleAccentHex)) },
                text = { Text("Chat Wallpaper & Theme", color = TextPrimary) },
                onClick = {
                  showOverflowMenu = false
                  showWallpaperDialog = true
                }
              )
              DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.Checklist, contentDescription = null, tint = VaultEmerald) },
                text = {
                  val bCount = contact?.bucketList?.size ?: 0
                  Text("Shared Bucket List ($bCount)", color = TextPrimary)
                },
                onClick = {
                  showOverflowMenu = false
                  showBucketListDialog = true
                }
              )
              DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.Style, contentDescription = null, tint = VaultAmber) },
                text = { Text("Masti / Vibe Deck", color = TextPrimary) },
                onClick = {
                  showOverflowMenu = false
                  showMastiDeck = true
                }
              )
              DropdownMenuItem(
                leadingIcon = { Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = VaultEmerald) },
                text = { Text("Verify Safety Number", color = TextPrimary) },
                onClick = {
                  showOverflowMenu = false
                  onOpenSafetyNumber()
                }
              )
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
                leadingIcon = { Icon(Icons.Rounded.SwapHoriz, contentDescription = null, tint = VaultEmerald) },
                text = {
                  Text(
                    if (peerP2pState.isDirectOpen) "P2P Direct Connected" else "Connect / Retry P2P Direct",
                    color = TextPrimary
                  )
                },
                onClick = {
                  showOverflowMenu = false
                  onConnectP2p()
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
      }

      // Active direct P2P chunked file transfer banner
      val activeTransfer = p2pTransferProgress.values.firstOrNull {
        contact != null && it.peerVaultId.equals(contact.vaultId, ignoreCase = true)
      }
      AnimatedVisibility(visible = activeTransfer != null) {
        activeTransfer?.let { prog ->
          val pct = (prog.fraction * 100f).roundToInt().coerceIn(0, 100)
          Surface(
            color = VaultEmerald.copy(alpha = 0.14f),
            border = BorderStroke(0.5.dp, VaultEmerald.copy(alpha = 0.45f)),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("chat_p2p_transfer_banner")
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  text = if (prog.isIncoming) "Receiving via P2P Direct… $pct%" else "Streaming via P2P Direct… $pct%",
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                  color = VaultEmerald
                )
                Text(
                  text = "${prog.bytesTransferred / 1024L} / ${(prog.totalBytes / 1024L).coerceAtLeast(1L)} KB",
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                  color = TextSecondary
                )
              }
            }
          }
        }
      }

      // Offline encrypted outbox banner
      AnimatedVisibility(visible = !isOnline) {
        Surface(
          color = VaultAmber.copy(alpha = 0.14f),
          border = BorderStroke(0.5.dp, VaultAmber.copy(alpha = 0.45f)),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("chat_offline_banner")
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = VaultAmber, modifier = Modifier.size(15.dp))
            Text(
              text = "Offline · encrypted messages queue & auto-send on reconnect",
              style = MaterialTheme.typography.labelSmall,
              color = VaultAmber,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
      }

      // Collapsible Encrypted In-Chat Search Bar
      AnimatedVisibility(visible = showSearchBar) {
        Surface(
          color = palette.surfaceElevated.copy(alpha = 0.94f),
          border = BorderStroke(0.5.dp, palette.accent.copy(alpha = 0.35f)),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("chat_search_bar")
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Box(modifier = Modifier.weight(1f)) {
              if (searchQuery.isEmpty()) {
                Text(
                  text = "Search encrypted chat…",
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
                  .testTag("chat_search_input")
              )
            }
            if (searchQuery.isNotBlank()) {
              Text(
                text = if (searchMatches.isEmpty()) "0" else "${searchMatchIndex + 1} / ${searchMatches.size}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = if (searchMatches.isEmpty()) VaultCrimson else palette.accent,
                modifier = Modifier.padding(horizontal = 6.dp)
              )
              IconButton(
                enabled = searchMatches.isNotEmpty(),
                onClick = { jumpToSearchMatch(searchMatchIndex - 1) },
                modifier = Modifier.testTag("chat_search_prev")
              ) {
                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Previous match", tint = TextPrimary)
              }
              IconButton(
                enabled = searchMatches.isNotEmpty(),
                onClick = { jumpToSearchMatch(searchMatchIndex + 1) },
                modifier = Modifier.testTag("chat_search_next")
              ) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Next match", tint = TextPrimary)
              }
            }
            IconButton(
              onClick = {
                searchQuery = ""
                showSearchBar = false
              },
              modifier = Modifier.testTag("chat_search_close")
            ) {
              Icon(Icons.Rounded.Close, contentDescription = "Close search", tint = TextSecondary, modifier = Modifier.size(18.dp))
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
              val idx = displayedMessages.indexOfFirst { it.id == pinned.id }
              if (idx >= 0) {
                scope.launch { listState.animateScrollToItem(reversedIndexForMsg(idx)) }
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
              text = replyPreviewTextFor(pinned),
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
        if (displayedMessages.isEmpty() && pendingUploads.isEmpty() && isLoadingMessages) {
          Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
          ) {
            CircularProgressIndicator(
              color = palette.accent,
              strokeWidth = 2.dp,
              modifier = Modifier.size(24.dp)
            )
          }
        } else {
        val pendingAccentColor = remember(chatTheme.bubbleAccentHex) { Color(chatTheme.bubbleAccentHex) }
        val pendingCorner = remember(chatTheme.bubbleStyle) { chatTheme.bubbleStyle.cornerDp.dp }
        LazyColumn(
          state = listState,
          reverseLayout = true,
          modifier = Modifier
            .fillMaxSize()
            .testTag("chat_messages_list"),
          contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
          verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
          // Permanent index-0 bottom anchor so new messages inserted at index 1 never shift Compose's key anchor
          item(key = "CHAT_BOTTOM_ANCHOR", contentType = "bottom_anchor") {
            Spacer(modifier = Modifier.height(1.dp))
          }

          // Index 1..pendingUploads.size: newest pending media bubbles directly above input bar & keyboard
          items(
            items = reversedPendingUploads,
            key = { it.id },
            contentType = { "pending_media" }
          ) { upload ->
            Box(modifier = Modifier.padding(top = 8.dp)) {
              PendingMediaUploadBubble(
                upload = upload,
                accentColor = pendingAccentColor,
                corner = pendingCorner
              )
            }
          }

          items(
            items = reversedRows,
            key = { it.key },
            contentType = { it.contentType }
          ) { row ->
            when (row) {
              is ChatListRow.DateHeaderRow -> {
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 4.dp),
                  contentAlignment = Alignment.Center
                ) {
                  Surface(
                    shape = CircleShape,
                    color = palette.surfaceElevated.copy(alpha = 0.84f),
                    border = BorderStroke(0.5.dp, palette.glassBorder)
                  ) {
                    Text(
                      text = row.label,
                      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                      color = TextSecondary,
                      modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                  }
                }
              }

              is ChatListRow.MessageRow -> {
                val message = row.message
                Box(
                  modifier = Modifier.padding(
                    top = if (row.isFirstInGroup) 8.dp else 2.5.dp
                  )
                ) {
                  MessageBubble(
                    message = message,
                    chatTheme = chatTheme,
                    isHighlighted = highlightedMessageId == message.id || activeSearchMessageId == message.id,
                    isSelected = message.id in selectedMessageIds,
                    isMultiSelectActive = selectedMessageIds.isNotEmpty(),
                    searchQuery = if (showSearchBar) searchQuery.trim() else "",
                    showCiphertext = inspectCiphertext,
                    isPlayingVoice = playingMessageId == message.id,
                    playbackProgress = if (playingMessageId == message.id) playbackProgress else 0f,
                    voiceSpeed = voiceSpeed,
                    voicePreset = bubbleVoicePresetOverrides[message.id] ?: message.voiceChangerPreset,
                    nowMs = nowTick,
                    loadDecryptedBitmap = loadDecryptedBitmap,
                    onToggleSelect = {
                      selectedMessageIds = if (message.id in selectedMessageIds) {
                        selectedMessageIds - message.id
                      } else {
                        selectedMessageIds + message.id
                      }
                    },
                    onSwipeReply = { replyTarget = message },
                    onDoubleTapHeart = {
                      onToggleReaction(message.id, "❤️")
                      triggerBurst(ParticleBurstStyle.HEARTS)
                    },
                    onQuoteTap = { targetId ->
                      val idx = displayedMessages.indexOfFirst { it.id == targetId }
                      if (idx >= 0) {
                        highlightedMessageId = targetId
                        scope.launch { listState.animateScrollToItem(reversedIndexForMsg(idx)) }
                      }
                    },
                    onShuffleMastiNext = { cat ->
                      pendingScrollToUserSend = true
                      onSendMastiCard(MastiDeckCatalog.randomFrom(cat))
                    },
                    onVotePoll = { opt -> onVoteRapidFirePoll(message.id, opt) },
                    onRevealSecret = {
                      onRevealSecretNote(message.id)
                      triggerBurst(ParticleBurstStyle.SPARKLES)
                    },
                    onLongPress = {
                      if (selectedMessageIds.isNotEmpty()) {
                        selectedMessageIds = selectedMessageIds + message.id
                      } else if (!message.isDeleted) {
                        actionTarget = message
                      }
                    },
                    onReactionTap = { emoji -> onToggleReaction(message.id, emoji) },
                    onReplaySoundEmoji = onReplaySoundEmoji,
                    onOpenViewOnce = { activeViewOnceMessage = message },
                    onOpenMedia = {
                      if (selectedMessageIds.isNotEmpty()) {
                        selectedMessageIds = if (message.id in selectedMessageIds) {
                          selectedMessageIds - message.id
                        } else {
                          selectedMessageIds + message.id
                        }
                      } else if (!message.isDeleted && !message.isConsumed && !message.isViewOnce) {
                        activeMediaViewerMessage = message
                      }
                    },
                    onToggleVoicePlay = { onToggleVoicePlay(message) },
                    onSeekVoice = { frac -> onSeekVoiceMessage(message.id, frac) },
                    onCycleVoiceSpeed = onCycleVoiceSpeed,
                    onCycleVoicePreset = { onCycleBubbleVoicePreset(message) }
                  )
                }
              }
            }
          }

          if (showLoadOlder) {
            item(key = "load_older_button", contentType = "loader") {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
              ) {
                Surface(
                  onClick = {
                    val firstIdx = listState.firstVisibleItemIndex
                    val firstOffset = listState.firstVisibleItemScrollOffset
                    val rowIdx = firstIdx - pendingUploads.size - 1
                    val anchorPair = if (rowIdx >= 0) {
                      reversedRows.getOrNull(rowIdx)?.key.orEmpty() to firstOffset
                    } else {
                      reversedRows.firstOrNull()?.key.orEmpty() to 0
                    }
                    pendingScrollAnchor = anchorPair
                    onLoadOlderMessages()
                  },
                  shape = CircleShape,
                  color = palette.surfaceElevated.copy(alpha = 0.85f),
                  border = BorderStroke(0.75.dp, palette.accent.copy(alpha = 0.45f)),
                  modifier = Modifier
                    .height(48.dp)
                    .testTag("chat_load_older_button")
                ) {
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 18.dp)
                  ) {
                    Text(
                      text = "Load older messages",
                      style = MaterialTheme.typography.labelLarge,
                      color = palette.accent
                    )
                  }
                }
              }
            }
          }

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
        }
        }

        androidx.compose.animation.AnimatedVisibility(
          visible = isScrolledUp || showNewMessagePill,
          enter = fadeIn(tween(150)),
          exit = fadeOut(tween(150)),
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 14.dp, bottom = 14.dp)
        ) {
          Box(contentAlignment = Alignment.TopEnd) {
            Surface(
              onClick = {
                scope.launch {
                  listState.animateScrollToItem(0)
                  showNewMessagePill = false
                  unreadSinceScrollUp = 0
                }
              },
              shape = CircleShape,
              color = palette.surfaceElevated.copy(alpha = 0.96f),
              border = BorderStroke(0.75.dp, palette.accent.copy(alpha = 0.55f)),
              shadowElevation = 6.dp,
              modifier = Modifier
                .size(48.dp)
                .testTag("chat_new_message_pill")
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Rounded.KeyboardArrowDown,
                  contentDescription = stringResource(R.string.chat_new_message_pill),
                  tint = palette.accent,
                  modifier = Modifier.size(22.dp)
                )
              }
            }
            if (unreadSinceScrollUp > 0) {
              Surface(
                shape = CircleShape,
                color = palette.accent,
                shadowElevation = 2.dp
              ) {
                Text(
                  text = if (unreadSinceScrollUp > 99) "99+" else unreadSinceScrollUp.toString(),
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                  color = ObsidianVoid,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                )
              }
            }
          }
        }
      }

      AnimatedVisibility(visible = showMoodStrip) {
        Surface(
          color = palette.surface.copy(alpha = 0.92f),
          border = BorderStroke(0.5.dp, palette.glassBorder),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(vertical = 8.dp)) {
            MoodVibeBar(
              activeMood = voluntaryMood,
              onSelectMood = onSelectVoluntaryMood
            )
          }
        }
      }

      AnimatedVisibility(visible = showSoundBar) {
        SoundEmojiBar(
          silentModeEnabled = silentSoundEmojis,
          onSelectEmoji = { emoji ->
            pendingScrollToUserSend = true
            onSendSoundEmoji(emoji)
          },
          onSendMastiCard = { card ->
            pendingScrollToUserSend = true
            onSendMastiCard(card)
          }
        )
      }

      AnimatedVisibility(visible = showStickerPicker) {
        StickerPickerPanel(
          customStickers = customStickers,
          loadDecryptedBitmap = loadDecryptedBitmap,
          onSendBuiltInSticker = { sticker ->
            pendingScrollToUserSend = true
            onSendBuiltInSticker(sticker)
          },
          onResendCustomSticker = { src ->
            pendingScrollToUserSend = true
            onResendCustomSticker(src)
          },
          onCreateFromPhotoClick = {
            onSuppressAutoLock()
            stickerPhotoPicker.launch("image/*", "photo picker")
          }
        )
      }

      // Live Waveform Voice Recording Strip (Pause/Resume, Lock, Discard, Stop-to-Preview)
      AnimatedVisibility(visible = isRecordingVoice) {
        Surface(
          color = if (isRecordingPaused) VaultAmber.copy(alpha = 0.14f) else VaultCrimson.copy(alpha = 0.14f),
          border = BorderStroke(0.5.dp, (if (isRecordingPaused) VaultAmber else VaultCrimson).copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            IconButton(onClick = onCancelVoiceRecord, modifier = Modifier.testTag("voice_cancel_button")) {
              Icon(Icons.Rounded.DeleteForever, contentDescription = "Discard recording", tint = VaultCrimson, modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onPauseOrResumeVoiceRecord, modifier = Modifier.testTag("voice_pause_resume_button")) {
              Icon(
                imageVector = if (isRecordingPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                contentDescription = if (isRecordingPaused) "Resume recording" else "Pause recording",
                tint = if (isRecordingPaused) VaultAmber else TextPrimary,
                modifier = Modifier.size(22.dp)
              )
            }
            Text(
              text = "0:${recordingElapsedSec.toString().padStart(2, '0')}",
              style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
              color = if (isRecordingPaused) VaultAmber else VaultCrimson
            )
            Spacer(modifier = Modifier.width(6.dp))
            WaveformStrip(
              samples = recordingWaveform,
              activeColor = if (isRecordingPaused) VaultAmber else VaultCrimson,
              isActive = !isRecordingPaused,
              modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(4.dp))
            IconButton(onClick = onLockVoiceRecord, modifier = Modifier.testTag("voice_lock_button")) {
              Icon(
                imageVector = if (isVoiceLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                contentDescription = stringResource(R.string.voice_lock_desc),
                tint = if (isVoiceLocked) palette.accent else TextSecondary,
                modifier = Modifier.size(18.dp)
              )
            }
            Surface(
              onClick = {
                val once = viewOnceArmed
                viewOnceArmed = false
                onStopVoiceForPreview(once)
              },
              shape = CircleShape,
              color = palette.accent,
              modifier = Modifier
                .size(40.dp)
                .testTag("voice_stop_preview_button")
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Stop, contentDescription = "Stop and preview", tint = ObsidianVoid, modifier = Modifier.size(20.dp))
              }
            }
          }
        }
      }

      // Voice Note Preview Bar (Listen, Scrub, Speed, Discard, or Send Encrypted)
      AnimatedVisibility(visible = !isRecordingVoice && voicePreview != null) {
        voicePreview?.let { preview ->
          val totalSec = (preview.durationMs / 1000L).coerceAtLeast(1L)
          Surface(
            color = palette.surfaceElevated.copy(alpha = 0.96f),
            border = BorderStroke(0.75.dp, palette.accent.copy(alpha = 0.55f)),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("voice_preview_bar")
          ) {
            Column(modifier = Modifier.fillMaxWidth()) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                IconButton(onClick = onDiscardVoicePreview, modifier = Modifier.testTag("voice_preview_discard")) {
                  Icon(Icons.Rounded.DeleteForever, contentDescription = "Discard voice preview", tint = VaultCrimson, modifier = Modifier.size(20.dp))
                }
                Surface(
                  onClick = onTogglePreviewPlay,
                  shape = CircleShape,
                  color = palette.accent.copy(alpha = 0.2f),
                  modifier = Modifier
                    .size(42.dp)
                    .testTag("voice_preview_play")
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = if (preview.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                      contentDescription = if (preview.isPlaying) "Pause preview" else "Play preview",
                      tint = palette.accent,
                      modifier = Modifier.size(22.dp)
                    )
                  }
                }
                Spacer(modifier = Modifier.width(6.dp))
                Column(modifier = Modifier.weight(1f)) {
                  VoiceWaveformSeekbar(
                    samples = preview.waveform,
                    progress = preview.progress,
                    activeColor = if (preview.isViewOnce) VaultAmber else palette.accent,
                    onSeekFraction = onSeekPreview
                  )
                  Text(
                    text = buildString {
                      append(if (preview.isViewOnce) "Preview · 1×" else "Preview")
                      if (preview.voicePreset != VoiceChangerPreset.NORMAL) {
                        append(" · ${preview.voicePreset.shortLabel}")
                      }
                      append(" · 0:${totalSec.toString().padStart(2, '0')}")
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = if (preview.isViewOnce) VaultAmber else TextSecondary
                  )
                }
                Surface(
                  onClick = onCycleVoiceSpeed,
                  shape = RoundedCornerShape(8.dp),
                  color = ObsidianVoid.copy(alpha = 0.65f),
                  border = BorderStroke(0.75.dp, palette.accent.copy(alpha = 0.45f)),
                  modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                  Text(
                    text = voiceSpeed.label,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
                    color = palette.accent,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                  )
                }
                Surface(
                  onClick = onSendVoicePreview,
                  shape = CircleShape,
                  color = palette.accent,
                  modifier = Modifier
                    .size(44.dp)
                    .testTag("voice_preview_send")
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send encrypted voice note", tint = ObsidianVoid, modifier = Modifier.size(20.dp))
                  }
                }
              }
              LazyRow(
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(bottom = 4.dp)
              ) {
                items(VoiceChangerPreset.entries, key = { it.id }) { preset ->
                  val selected = preview.voicePreset == preset
                  Surface(
                    onClick = { onSelectPreviewVoicePreset(preset) },
                    shape = CircleShape,
                    color = if (selected) palette.accent.copy(alpha = 0.24f) else ObsidianVoid.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, if (selected) palette.accent else palette.glassBorder),
                    modifier = Modifier
                      .height(34.dp)
                      .testTag("voice_preset_preview_${preset.id}")
                  ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                      Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                          fontFamily = JetBrainsMonoFamily,
                          fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) palette.accent else TextSecondary,
                        maxLines = 1
                      )
                    }
                  }
                }
              }
            }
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
                text = replyPreviewTextFor(target),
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
              onClick = { showMastiDeck = true },
              modifier = Modifier.testTag("chat_masti_deck_button")
            ) {
              Icon(
                Icons.Rounded.Style,
                contentDescription = "Open Masti / Vibe Deck",
                tint = VaultAmber,
                modifier = Modifier.size(20.dp)
              )
            }
            IconButton(
              onClick = {
                showMoodStrip = !showMoodStrip
                if (showMoodStrip) {
                  showSoundBar = false
                  showStickerPicker = false
                }
              },
              modifier = Modifier.testTag("chat_mood_vibe_toggle")
            ) {
              Text(
                text = if (voluntaryMood != VoluntaryMoodVibe.NONE) voluntaryMood.emoji else "😊",
                fontSize = 18.sp
              )
            }
            IconButton(
              onClick = { showAttachmentSheet = true },
              modifier = Modifier.testTag("chat_attach_media_button")
            ) {
              Icon(Icons.Rounded.Add, contentDescription = "Attach media or file", tint = palette.accent, modifier = Modifier.size(22.dp))
            }
            // Schedule encrypted message trigger (isolated from parent recomposition)
            DraftScheduleButton(
              draftFieldState = draftFieldState,
              accentColor = palette.accent,
              onClick = { showScheduleDialog = true }
            )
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

          DraftInputAndActionRow(
            draftFieldState = draftFieldState,
            palette = palette,
            isRecordingVoice = isRecordingVoice,
            isVoiceLocked = isVoiceLocked,
            pendingMicDragHint = pendingMicDragHint,
            onPendingMicDragHintChange = { pendingMicDragHint = it },
            micLockOffsetY = micLockOffsetY,
            lockSlideThresholdPx = lockSlideThresholdPx,
            showSendOptionsMenu = showSendOptionsMenu,
            onShowSendOptionsMenuChange = { showSendOptionsMenu = it },
            onSaveDraft = onSaveDraft,
            onSendNow = { payload, isSilent ->
              val rId = replyTarget?.id
              val rText = replyTarget?.let { replyPreviewTextFor(it) }
              replyTarget = null
              onSaveDraft("")
              pendingScrollToUserSend = true
              onSendText(payload, rId, rText, isSilent)
              if (!isSilent) detectBurstStyle(payload)?.let(triggerBurst)
            },
            onOpenScheduleDialog = { showScheduleDialog = true },
            onMicClick = {
              runCatching {
                if (isRecordingVoice) {
                  val once = viewOnceArmed
                  viewOnceArmed = false
                  onStopVoiceForPreview(once)
                } else {
                  val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                  if (hasMic) onToggleVoiceRecord(viewOnceArmed) else {
                    onSuppressAutoLock()
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                  }
                }
              }.onFailure {
                onShowToast("Microphone unavailable")
              }
            },
            onMicLockTriggered = {
              view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
              if (isRecordingVoice) {
                onLockVoiceRecord()
              } else {
                val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                if (hasMic) {
                  onToggleVoiceRecord(viewOnceArmed)
                  onLockVoiceRecord()
                } else {
                  onSuppressAutoLock()
                  micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
              }
              pendingMicDragHint = false
            },
            onSendLongClick = {
              view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
              showSendOptionsMenu = true
            }
          )
        }
      }
    }

    ParticleBurstOverlay(
      burstStyle = burstStyle,
      burstToken = burstToken,
      onBurstFinished = { burstStyle = null },
      modifier = Modifier.fillMaxSize()
    )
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
          if (msg.isOutgoing && !msg.isDeleted && msg.type == MessageType.TEXT) {
            TextButton(
              onClick = {
                actionTarget = null
                editingTarget = msg
              },
              modifier = Modifier.fillMaxWidth().testTag("action_edit_message")
            ) {
              Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Edit, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Text("Edit message", color = TextPrimary)
              }
            }
          }
          TextButton(
            onClick = {
              actionTarget = null
              selectedMessageIds = selectedMessageIds + msg.id
            },
            modifier = Modifier.fillMaxWidth().testTag("action_select_multiple")
          ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = VaultEmerald, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(10.dp))
              Text("Select Multiple", color = TextPrimary)
            }
          }
          TextButton(
            onClick = {
              actionTarget = null
              if (replyTarget?.id == msg.id) replyTarget = null
              onDeleteMessageForMe(msg.id)
            },
            modifier = Modifier.fillMaxWidth().testTag("action_delete_for_me")
          ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = VaultCrimson, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(10.dp))
              Text("Delete for Me", color = VaultCrimson)
            }
          }
          if (msg.isOutgoing && !msg.isDeleted) {
            TextButton(
              onClick = {
                actionTarget = null
                if (replyTarget?.id == msg.id) replyTarget = null
                onDeleteMessageForEveryone(msg.id)
              },
              modifier = Modifier.fillMaxWidth().testTag("action_delete_for_everyone")
            ) {
              Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = VaultCrimson, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Text("Delete for Everyone", color = VaultCrimson)
              }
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

  // Multi-select Batch Delete Dialog ("Delete for Me" always; "Delete for Everyone" only if all selected are outgoing)
  if (showBatchDeleteDialog && selectedMessageIds.isNotEmpty()) {
    val selectedMessages = displayedMessages.filter { it.id in selectedMessageIds }
    val canDeleteAllForEveryone = selectedMessages.isNotEmpty() && selectedMessages.all { it.isOutgoing && !it.isDeleted }
    AlertDialog(
      onDismissRequest = { showBatchDeleteDialog = false },
      containerColor = palette.surfaceElevated,
      title = {
        Text(
          text = "Delete ${selectedMessages.size} message(s)?",
          color = TextPrimary
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "\"Delete for Me\" permanently removes the selected message(s) from this device only, with no placeholder and nothing sent to the peer.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
          )
          TextButton(
            onClick = {
              val ids = selectedMessages.map { it.id }
              if (replyTarget?.id in ids) replyTarget = null
              showBatchDeleteDialog = false
              selectedMessageIds = emptySet()
              onBatchDeleteMessagesForMe(ids)
            },
            modifier = Modifier.fillMaxWidth().testTag("batch_delete_for_me")
          ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = VaultCrimson, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(10.dp))
              Text("Delete for Me", color = VaultCrimson)
            }
          }
          if (canDeleteAllForEveryone) {
            TextButton(
              onClick = {
                val ids = selectedMessages.map { it.id }
                if (replyTarget?.id in ids) replyTarget = null
                showBatchDeleteDialog = false
                selectedMessageIds = emptySet()
                onBatchDeleteMessages(ids)
              },
              modifier = Modifier.fillMaxWidth().testTag("batch_delete_for_everyone")
            ) {
              Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = VaultCrimson, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Text("Delete for Everyone", color = VaultCrimson)
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showBatchDeleteDialog = false }) {
          Text("Cancel", color = TextSecondary)
        }
      }
    )
  }

  // Edit Sent Message Dialog
  editingTarget?.let { target ->
    var editedText by remember(target.id) { mutableStateOf(target.decryptedBody) }
    AlertDialog(
      onDismissRequest = { editingTarget = null },
      containerColor = palette.surfaceElevated,
      title = { Text("Edit Message", color = TextPrimary) },
      text = {
        OutlinedTextField(
          value = editedText,
          onValueChange = { editedText = it },
          label = { Text("Updated message") },
          maxLines = 4,
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = palette.accent,
            unfocusedBorderColor = palette.glassBorder,
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            cursorColor = palette.accent
          ),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("edit_message_input")
        )
      },
      confirmButton = {
        TextButton(
          enabled = editedText.isNotBlank(),
          onClick = {
            editingTarget = null
            onEditMessage(target.id, editedText)
          },
          modifier = Modifier.testTag("edit_message_save")
        ) {
          Text("Save", color = palette.accent)
        }
      },
      dismissButton = {
        TextButton(onClick = { editingTarget = null }) {
          Text("Cancel", color = TextSecondary)
        }
      }
    )
  }

  // Full Attachment Bottom Sheet (+ Button)
  if (showAttachmentSheet) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
      onDismissRequest = { showAttachmentSheet = false },
      sheetState = sheetState,
      containerColor = palette.surfaceElevated
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp)
          .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text(
          text = if (viewOnceArmed) "Send View-Once Attachment" else "Send Encrypted Attachment",
          style = MaterialTheme.typography.titleMedium,
          color = TextPrimary
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          FilterChip(
            selected = !sendOriginalImages,
            onClick = { onToggleSendOriginalImages(false) },
            label = { Text("Compressed", maxLines = 1) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = VaultEmerald.copy(alpha = 0.22f),
              selectedLabelColor = VaultEmerald,
              labelColor = TextSecondary
            ),
            modifier = Modifier.weight(1f).height(48.dp).testTag("image_quality_compressed")
          )
          FilterChip(
            selected = sendOriginalImages,
            onClick = { onToggleSendOriginalImages(true) },
            label = { Text("Original (50 MB)", maxLines = 1) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = palette.accent.copy(alpha = 0.22f),
              selectedLabelColor = palette.accent,
              labelColor = TextSecondary
            ),
            modifier = Modifier.weight(1f).height(48.dp).testTag("image_quality_original")
          )
        }
        AttachmentOptionRow(
          icon = Icons.Rounded.Image,
          title = "Image (Gallery)",
          subtitle = if (sendOriginalImages) "Original quality up to 50 MB · chunked AES-256-GCM"
          else "Compressed WebP (Data Saver) · saves space & RAM",
          tint = palette.accent,
          onClick = {
            onSuppressAutoLock()
            mediaPicker.launch("image/*", "photo picker")
            showAttachmentSheet = false
          },
          testTag = "attach_image_gallery"
        )
        AttachmentOptionRow(
          icon = Icons.Rounded.CameraAlt,
          title = "Camera Photo",
          subtitle = "Capture and encrypt immediately in memory",
          tint = VaultEmerald,
          onClick = {
            val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            if (hasCam) {
              runCatching {
                onSuppressAutoLock()
                cameraCaptureLauncher.launch(null)
              }.onFailure { onShowToast("Camera unavailable on this device") }
            } else {
              runCatching {
                onSuppressAutoLock()
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
              }.onFailure { onShowToast("Could not request camera permission") }
            }
            showAttachmentSheet = false
          },
          testTag = "attach_camera"
        )
        AttachmentOptionRow(
          icon = Icons.Rounded.Videocam,
          title = "Video",
          subtitle = "Stream-encrypted up to $maxMediaLimitLabel",
          tint = VaultSlateBlue,
          onClick = {
            onSuppressAutoLock()
            videoPicker.launch("video/*", "video picker")
            showAttachmentSheet = false
          },
          testTag = "attach_video"
        )
        AttachmentOptionRow(
          icon = Icons.Rounded.AudioFile,
          title = "Audio / Music File",
          subtitle = "MP3, M4A, WAV, OGG · up to $maxMediaLimitLabel",
          tint = VaultAmber,
          onClick = {
            onSuppressAutoLock()
            audioFilePicker.launch("audio/*", "audio file picker")
            showAttachmentSheet = false
          },
          testTag = "attach_audio"
        )
        AttachmentOptionRow(
          icon = Icons.Rounded.Description,
          title = "Document / Any File",
          subtitle = "PDF, ZIP, docs · stream-encrypted up to $maxMediaLimitLabel",
          tint = TextPrimary,
          onClick = {
            onSuppressAutoLock()
            anyFilePicker.launch("*/*", "file picker")
            showAttachmentSheet = false
          },
          testTag = "attach_document"
        )
        AttachmentOptionRow(
          icon = Icons.Rounded.Brush,
          title = "Quick Doodle Sticker",
          subtitle = "Sketch a custom sticker & encrypt as WebP",
          tint = palette.accent,
          onClick = {
            showAttachmentSheet = false
            showDoodleDialog = true
          },
          testTag = "attach_doodle"
        )
      }
    }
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
                val payload = draftFieldState.value.text
                val rId = replyTarget?.id
                val rText = replyTarget?.let { replyPreviewTextFor(it) }
                draftFieldState.value = TextFieldValue("")
                replyTarget = null
                showScheduleDialog = false
                onSaveDraft("")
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
          Surface(
            onClick = {
              val payload = draftFieldState.value.text
              val rId = replyTarget?.id
              val rText = replyTarget?.let { replyPreviewTextFor(it) }
              val cal = Calendar.getInstance().apply { add(Calendar.MINUTE, 10) }
              showScheduleDialog = false
              DatePickerDialog(
                context,
                { _, year, month, day ->
                  TimePickerDialog(
                    context,
                    { _, hour, minute ->
                      val chosen = Calendar.getInstance().apply {
                        set(year, month, day, hour, minute, 0)
                        set(Calendar.MILLISECOND, 0)
                      }.timeInMillis
                      val targetMs = chosen.coerceAtLeast(System.currentTimeMillis() + 15_000L)
                      draftFieldState.value = TextFieldValue("")
                      replyTarget = null
                      onSaveDraft("")
                      onScheduleText(payload, targetMs, rId, rText)
                    },
                    cal.get(Calendar.HOUR_OF_DAY),
                    cal.get(Calendar.MINUTE),
                    false
                  ).show()
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
              ).show()
            },
            shape = RoundedCornerShape(12.dp),
            color = palette.accent.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.6f)),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("schedule_pick_datetime")
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(10.dp))
              Text("Pick Date & Time…", color = palette.accent, style = MaterialTheme.typography.titleSmall)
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

  activeMediaViewerMessage?.let { msg ->
    FullScreenMediaViewerDialog(
      message = msg,
      loadFullImageBitmap = loadFullImageBitmap,
      onDecryptMediaToTempFile = onDecryptMediaToTempFile,
      onShredTempPreviewFile = onShredTempPreviewFile,
      onDismiss = { activeMediaViewerMessage = null }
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
      onApply = { updated, shareForBoth ->
        onSaveChatTheme(updated, shareForBoth, pendingWallpaperUri)
        pendingWallpaperUri = null
        showWallpaperDialog = false
      },
      onDismiss = {
        pendingWallpaperUri = null
        showWallpaperDialog = false
      }
    )
  }

  if (showMastiDeck) {
    MastiDeckDialog(
      onSendCard = onSendMastiCard,
      onSendPoll = onSendRapidFirePoll,
      onSendSecretNote = onSendSecretNote,
      onDismiss = { showMastiDeck = false }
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

  if (showDoodleDialog) {
    QuickDoodleDialog(
      onDismiss = { showDoodleDialog = false },
      onSendDoodleBytes = { bytes ->
        onSendDoodleBytes(bytes)
        showDoodleDialog = false
      }
    )
  }

  if (showBucketListDialog && contact != null) {
    SharedBucketListDialog(
      contactAlias = contact.alias,
      items = contact.bucketList,
      onAddItem = onAddBucketItem,
      onToggleItem = onToggleBucketItem,
      onDeleteItem = onDeleteBucketItem,
      onDismiss = { showBucketListDialog = false }
    )
  }

  if (showForwardDialog) {
    val candidates = remember(allContacts, contact?.vaultId) {
      allContacts.filter { it.vaultId != contact?.vaultId }
    }
    AlertDialog(
      onDismissRequest = { showForwardDialog = false },
      containerColor = palette.surfaceElevated,
      title = { Text("Forward ${selectedMessageIds.size} Message(s)", color = TextPrimary) },
      text = {
        if (candidates.isEmpty()) {
          Text(
            "Add another Vault contact first to forward encrypted messages.",
            color = TextSecondary,
            style = MaterialTheme.typography.bodySmall
          )
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            candidates.forEach { target ->
              Surface(
                onClick = {
                  val toForward = displayedMessages.filter { it.id in selectedMessageIds }
                  showForwardDialog = false
                  selectedMessageIds = emptySet()
                  onForwardMessages(target.vaultId, target.alias, toForward)
                },
                shape = RoundedCornerShape(12.dp),
                color = palette.surface,
                border = BorderStroke(0.75.dp, palette.glassBorder),
                modifier = Modifier.fillMaxWidth().height(52.dp)
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  VaultAvatar(alias = target.alias, vaultId = target.vaultId, size = 32.dp)
                  Spacer(modifier = Modifier.width(10.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(target.alias, color = TextPrimary, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(target.vaultId, color = TextTertiary, style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily))
                  }
                  Icon(Icons.AutoMirrored.Rounded.Forward, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                }
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showForwardDialog = false }) {
          Text("Cancel", color = TextSecondary)
        }
      }
    )
  }
}

private fun replyPreviewTextFor(message: ChatMessage): String {
  if (message.isDeleted) return "This message was deleted"
  return when (message.type) {
    MessageType.AUDIO -> AttachmentFileMeta.fromJsonOrFallback(message.decryptedBody, message.mediaMimeType).name.take(80)
    MessageType.FILE -> AttachmentFileMeta.fromJsonOrFallback(message.decryptedBody, message.mediaMimeType).name.take(80)
    MessageType.MASTI_CARD -> MastiCard.fromJson(message.decryptedBody)?.text?.take(80) ?: "Masti Card"
    MessageType.POLL_CARD -> RapidFirePoll.fromJson(message.decryptedBody)?.question?.take(80) ?: "Rapid Fire Poll"
    MessageType.SECRET_NOTE -> {
      val note = SecretNotePayload.fromJson(message.decryptedBody)
      if (note?.revealed == true) note.secretText.take(80) else "Secret scratch note"
    }
    else -> message.decryptedBody.take(80)
  }
}

@Composable
private fun AttachmentOptionRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  subtitle: String,
  tint: Color,
  onClick: () -> Unit,
  testTag: String
) {
  val palette = VaultTheme.palette
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(14.dp),
    color = palette.voidBg.copy(alpha = 0.6f),
    border = BorderStroke(0.75.dp, palette.glassBorder),
    modifier = Modifier
      .fillMaxWidth()
      .testTag(testTag)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Box(
        modifier = Modifier
          .size(40.dp)
          .clip(CircleShape)
          .background(tint.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center
      ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
      }
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextTertiary)
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
  message: ChatMessage,
  chatTheme: ChatThemeConfig,
  isHighlighted: Boolean,
  isSelected: Boolean = false,
  isMultiSelectActive: Boolean = false,
  searchQuery: String,
  showCiphertext: Boolean,
  isPlayingVoice: Boolean,
  playbackProgress: Float,
  voiceSpeed: VoiceSpeed,
  voicePreset: VoiceChangerPreset = VoiceChangerPreset.NORMAL,
  nowMs: Long,
  loadDecryptedBitmap: suspend (ChatMessage) -> Bitmap?,
  onToggleSelect: () -> Unit = {},
  onSwipeReply: () -> Unit,
  onDoubleTapHeart: () -> Unit,
  onQuoteTap: (String) -> Unit,
  onShuffleMastiNext: (com.example.domain.model.MastiCategory) -> Unit,
  onVotePoll: (Int) -> Unit,
  onRevealSecret: () -> Unit,
  onLongPress: () -> Unit,
  onReactionTap: (String) -> Unit,
  onReplaySoundEmoji: (SoundEmoji) -> Unit,
  onOpenViewOnce: () -> Unit,
  onOpenMedia: () -> Unit = {},
  onToggleVoicePlay: () -> Unit,
  onSeekVoice: (Float) -> Unit,
  onCycleVoiceSpeed: () -> Unit,
  onCycleVoicePreset: () -> Unit = {}
) {
  val palette = VaultTheme.palette
  val view = LocalView.current
  val density = LocalDensity.current
  val scope = rememberCoroutineScope()
  val swipeOffset = remember(message.id) { Animatable(0f) }
  val latestOnSwipeReply by rememberUpdatedState(onSwipeReply)
  val thresholdPx = with(density) { 56.dp.toPx() }
  val maxDragPx = with(density) { 84.dp.toPx() }

  val accentColor = remember(chatTheme.bubbleAccentHex) { Color(chatTheme.bubbleAccentHex) }

  if (message.type == MessageType.THEME_EVENT) {
    ThemeEventPill(text = message.decryptedBody)
    return
  }

  val alignment = if (message.isOutgoing) Alignment.CenterEnd else Alignment.CenterStart
  val formattedTime = remember(message.createdAt) {
    TimeFormatCache.formatShortTime(message.createdAt)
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
          if (fired) latestOnSwipeReply()
          scope.launch { swipeOffset.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 560f)) }
        },
        onDragCancel = {
          fired = false
          scope.launch { swipeOffset.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 560f)) }
        },
        onHorizontalDrag = { change, dragAmount ->
          val next = (swipeOffset.value + dragAmount).coerceIn(0f, maxDragPx)
          if (next > 0f) change.consume()
          if (next >= thresholdPx && !fired) {
            fired = true
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
          }
          scope.launch { swipeOffset.snapTo(next) }
        }
      )
    }

  val replyRevealFraction by remember(message.id, thresholdPx) {
    derivedStateOf { (swipeOffset.value / thresholdPx).coerceIn(0f, 1f) }
  }

  if (message.type == MessageType.STICKER) {
    Box(modifier = Modifier.fillMaxWidth()) {
      Box(
        modifier = Modifier
          .align(Alignment.CenterStart)
          .padding(start = 6.dp)
          .size(30.dp)
          .graphicsLayer {
            alpha = replyRevealFraction
            val s = 0.55f + (0.45f * replyRevealFraction)
            scaleX = s
            scaleY = s
          }
          .clip(CircleShape)
          .background(accentColor.copy(alpha = 0.22f)),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.Reply,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(16.dp)
        )
      }
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .then(swipeModifier)
          .combinedClickable(
            onClick = {},
            onDoubleClick = {
              view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
              onDoubleTapHeart()
            },
            onLongClick = {
              view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
              onLongPress()
            }
          ),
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
    }
    return
  }

  val perf = LocalDevicePerf.current
  val shape = remember(chatTheme.bubbleStyle, message.isOutgoing, message.id) {
    decorativeBubbleShape(
      style = chatTheme.bubbleStyle,
      isOutgoing = message.isOutgoing,
      seedKey = message.id
    )
  }

  val isGradientLuxeOut = !message.isDeleted && message.isOutgoing && chatTheme.bubbleStyle == ChatBubbleStyle.GRADIENT_LUXE
  val gradientBrush = remember(isGradientLuxeOut, chatTheme.bubbleAccentHex) {
    if (isGradientLuxeOut) gradientLuxeBrush(chatTheme.bubbleAccentHex) else null
  }
  val bg = remember(message.isDeleted, message.isOutgoing, chatTheme.bubbleStyle, accentColor, palette.surface) {
    when {
      message.isDeleted -> palette.surface.copy(alpha = 0.45f)
      !message.isOutgoing -> when (chatTheme.bubbleStyle) {
        ChatBubbleStyle.BOLD_CARD -> Color(0xFF141C2B)
        ChatBubbleStyle.FLORAL_ACCENT -> Color(0xFF13201C).copy(alpha = 0.94f)
        ChatBubbleStyle.ORGANIC_CLOUD -> Color(0xFF182236).copy(alpha = 0.93f)
        ChatBubbleStyle.RIBBON_TAG -> Color(0xFF1B192B).copy(alpha = 0.94f)
        ChatBubbleStyle.COMIC_SKETCH -> Color(0xFF121622)
        ChatBubbleStyle.GLASSMORPHIC -> Color.White.copy(alpha = 0.13f)
        ChatBubbleStyle.GRADIENT_LUXE -> Color(0xFF161E31).copy(alpha = 0.94f)
        ChatBubbleStyle.MINIMAL_PILL -> Color(0xFF121824).copy(alpha = 0.88f)
        ChatBubbleStyle.NEON_EDGE -> Color(0xFF0A0F1E).copy(alpha = 0.95f)
      }
      chatTheme.bubbleStyle == ChatBubbleStyle.BOLD_CARD -> accentColor.copy(alpha = 0.34f)
      chatTheme.bubbleStyle == ChatBubbleStyle.FLORAL_ACCENT -> Color(0xFF211526).copy(alpha = 0.94f)
      chatTheme.bubbleStyle == ChatBubbleStyle.ORGANIC_CLOUD -> accentColor.copy(alpha = 0.30f)
      chatTheme.bubbleStyle == ChatBubbleStyle.RIBBON_TAG -> accentColor.copy(alpha = 0.28f)
      chatTheme.bubbleStyle == ChatBubbleStyle.COMIC_SKETCH -> Color(0xFF0E1420)
      chatTheme.bubbleStyle == ChatBubbleStyle.GLASSMORPHIC -> accentColor.copy(alpha = 0.22f)
      chatTheme.bubbleStyle == ChatBubbleStyle.GRADIENT_LUXE -> Color.Transparent
      chatTheme.bubbleStyle == ChatBubbleStyle.MINIMAL_PILL -> accentColor.copy(alpha = 0.26f)
      chatTheme.bubbleStyle == ChatBubbleStyle.NEON_EDGE -> Color(0xFF0A1020).copy(alpha = 0.96f)
      else -> accentColor.copy(alpha = 0.28f)
    }
  }
  val border = remember(isSelected, isHighlighted, message.isDeleted, message.isOutgoing, chatTheme.bubbleStyle, accentColor, palette.accent, palette.glassBorder) {
    when {
      isSelected -> palette.accent
      isHighlighted -> VaultAmber
      message.isDeleted -> palette.glassBorder.copy(alpha = 0.4f)
      message.isOutgoing && chatTheme.bubbleStyle == ChatBubbleStyle.BOLD_CARD -> accentColor.copy(alpha = 0.9f)
      message.isOutgoing && chatTheme.bubbleStyle == ChatBubbleStyle.FLORAL_ACCENT -> Color(0xFFF9A8D4).copy(alpha = 0.58f)
      message.isOutgoing && chatTheme.bubbleStyle == ChatBubbleStyle.ORGANIC_CLOUD -> accentColor.copy(alpha = 0.56f)
      message.isOutgoing && chatTheme.bubbleStyle == ChatBubbleStyle.RIBBON_TAG -> Color.White.copy(alpha = 0.32f)
      message.isOutgoing && chatTheme.bubbleStyle == ChatBubbleStyle.COMIC_SKETCH -> accentColor.copy(alpha = 0.98f)
      message.isOutgoing && chatTheme.bubbleStyle == ChatBubbleStyle.GLASSMORPHIC -> Color.White.copy(alpha = 0.36f)
      message.isOutgoing && chatTheme.bubbleStyle == ChatBubbleStyle.GRADIENT_LUXE -> Color.White.copy(alpha = 0.26f)
      message.isOutgoing && chatTheme.bubbleStyle == ChatBubbleStyle.MINIMAL_PILL -> accentColor.copy(alpha = 0.45f)
      message.isOutgoing && chatTheme.bubbleStyle == ChatBubbleStyle.NEON_EDGE -> accentColor
      !message.isOutgoing && chatTheme.bubbleStyle == ChatBubbleStyle.BOLD_CARD -> Color.White.copy(alpha = 0.28f)
      !message.isOutgoing && chatTheme.bubbleStyle == ChatBubbleStyle.FLORAL_ACCENT -> Color(0xFF86EFAC).copy(alpha = 0.45f)
      !message.isOutgoing && chatTheme.bubbleStyle == ChatBubbleStyle.ORGANIC_CLOUD -> Color.White.copy(alpha = 0.22f)
      !message.isOutgoing && chatTheme.bubbleStyle == ChatBubbleStyle.RIBBON_TAG -> accentColor.copy(alpha = 0.44f)
      !message.isOutgoing && chatTheme.bubbleStyle == ChatBubbleStyle.COMIC_SKETCH -> Color.White.copy(alpha = 0.85f)
      !message.isOutgoing && chatTheme.bubbleStyle == ChatBubbleStyle.GLASSMORPHIC -> Color.White.copy(alpha = 0.30f)
      !message.isOutgoing && chatTheme.bubbleStyle == ChatBubbleStyle.GRADIENT_LUXE -> Color.White.copy(alpha = 0.18f)
      !message.isOutgoing && chatTheme.bubbleStyle == ChatBubbleStyle.MINIMAL_PILL -> Color.White.copy(alpha = 0.16f)
      !message.isOutgoing && chatTheme.bubbleStyle == ChatBubbleStyle.NEON_EDGE -> Color(0xFF38BDF8).copy(alpha = 0.72f)
      else -> Color.White.copy(alpha = 0.14f)
    }
  }
  val borderWidth = remember(isSelected, isHighlighted, chatTheme.bubbleStyle) {
    when {
      isSelected || isHighlighted -> 2.dp
      chatTheme.bubbleStyle == ChatBubbleStyle.COMIC_SKETCH -> 2.dp
      chatTheme.bubbleStyle == ChatBubbleStyle.BOLD_CARD -> 1.5.dp
      chatTheme.bubbleStyle == ChatBubbleStyle.NEON_EDGE -> 1.6.dp
      chatTheme.bubbleStyle == ChatBubbleStyle.FLORAL_ACCENT -> 1.15.dp
      chatTheme.bubbleStyle == ChatBubbleStyle.ORGANIC_CLOUD -> 1.1.dp
      chatTheme.bubbleStyle == ChatBubbleStyle.MINIMAL_PILL -> 0.75.dp
      else -> 1.dp
    }
  }
  val bubbleMetaColor = TextTertiary
  val bubbleShadow = if (
    !perf.isLowRamDevice &&
    !message.isDeleted &&
    chatTheme.bubbleStyle == ChatBubbleStyle.BOLD_CARD
  ) 4.dp else 0.dp
  val comicTiltDeg = if (!message.isDeleted && chatTheme.bubbleStyle == ChatBubbleStyle.COMIC_SKETCH) {
    if (message.isOutgoing) 1.3f else -1.3f
  } else 0f

  Box(modifier = Modifier.fillMaxWidth()) {
    Box(
      modifier = Modifier
        .align(Alignment.CenterStart)
        .padding(start = 6.dp)
        .size(30.dp)
        .graphicsLayer {
          alpha = replyRevealFraction
          val s = 0.55f + (0.45f * replyRevealFraction)
          scaleX = s
          scaleY = s
        }
        .clip(CircleShape)
        .background(accentColor.copy(alpha = 0.22f)),
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.Reply,
        contentDescription = null,
        tint = accentColor,
        modifier = Modifier.size(16.dp)
      )
    }
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .then(swipeModifier),
      contentAlignment = alignment
    ) {
      Column(horizontalAlignment = if (message.isOutgoing) Alignment.End else Alignment.Start) {
      val borderModifier = if (borderWidth > 0.dp) {
        Modifier.border(BorderStroke(borderWidth, border), shape)
      } else {
        Modifier
      }
      Box(
        modifier = Modifier
          .widthIn(max = 320.dp)
          .graphicsLayer {
            if (comicTiltDeg != 0f) rotationZ = comicTiltDeg
          }
          .decorativeBubbleBackdrop(
            style = chatTheme.bubbleStyle,
            isOutgoing = message.isOutgoing,
            accentColor = accentColor,
            isDeleted = message.isDeleted
          )
          .decorativeBubbleCornerAccent(
            style = chatTheme.bubbleStyle,
            isOutgoing = message.isOutgoing,
            accentColor = accentColor,
            isDeleted = message.isDeleted
          )
      ) {
      Column(
        modifier = Modifier
          .then(if (bubbleShadow > 0.dp) Modifier.shadow(bubbleShadow, shape) else Modifier)
          .clip(shape)
          .then(
            if (gradientBrush != null) Modifier.background(gradientBrush)
            else Modifier.background(bg)
          )
          .then(borderModifier)
          .combinedClickable(
            onClick = {
              if (isMultiSelectActive) onToggleSelect()
            },
            onDoubleClick = {
              if (isMultiSelectActive) {
                onToggleSelect()
              } else {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onDoubleTapHeart()
              }
            },
            onLongClick = {
              view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
              onLongPress()
            }
          )
          .padding(
            horizontal = if (chatTheme.bubbleStyle == ChatBubbleStyle.RIBBON_TAG) 15.dp else 13.dp,
            vertical = if (chatTheme.bubbleStyle == ChatBubbleStyle.RIBBON_TAG) 12.dp else 10.dp
          )
      ) {
        // Quoted reply preview strictly AT THE TOP (ABOVE message content) & tappable to scroll/highlight
        if (!message.replyPreviewText.isNullOrBlank()) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = ObsidianVoid.copy(alpha = 0.52f),
            border = BorderStroke(0.75.dp, accentColor.copy(alpha = 0.5f)),
            modifier = Modifier
              .fillMaxWidth()
              .padding(bottom = 6.dp)
              .clickable(enabled = !message.replyToMessageId.isNullOrBlank()) {
                message.replyToMessageId?.let(onQuoteTap)
              }
              .testTag("reply_quote_top_${message.id}")
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Box(
                modifier = Modifier
                  .width(3.dp)
                  .height(18.dp)
                  .clip(CircleShape)
                  .background(accentColor)
              )
              Spacer(modifier = Modifier.width(7.dp))
              Text(
                text = message.replyPreviewText,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        }

        if (message.isDeleted) {
          Text(
            text = "This message was deleted",
            style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
            color = TextTertiary
          )
        } else when (message.type) {
          MessageType.SOUND_EMOJI -> {
            val emoji = SoundEmoji.fromId(message.soundEmojiId) ?: SoundEmoji.LAUGH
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
            else {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .combinedClickable(
                    onClick = onOpenMedia,
                    onDoubleClick = {
                      if (isMultiSelectActive) {
                        onToggleSelect()
                      } else {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onDoubleTapHeart()
                      }
                    },
                    onLongClick = {
                      view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                      onLongPress()
                    }
                  )
                  .testTag("photo_preview_tap_${message.id}")
              ) {
                EncryptedPhotoPreview(message, loadDecryptedBitmap)
                if (message.isQueuedOffline || message.deliveryState == DeliveryState.QUEUED_OFFLINE) {
                  Surface(
                    shape = CircleShape,
                    color = ObsidianVoid.copy(alpha = 0.72f),
                    modifier = Modifier
                      .align(Alignment.TopEnd)
                      .padding(8.dp)
                  ) {
                    Text(
                      text = "Queued · Tap",
                      style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                      color = VaultAmber,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                  }
                }
              }
            }
          }
          MessageType.VIDEO -> {
            if (message.isConsumed) ConsumedMediaChip("Video opened · shredded")
            else if (message.isViewOnce) ViewOnceCapsule("View-Once Video", "Tap to open once & shred", onOpenViewOnce)
            else {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .background(ObsidianVoid.copy(alpha = 0.56f))
                  .border(0.75.dp, palette.accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                  .combinedClickable(
                    onClick = onOpenMedia,
                    onDoubleClick = {
                      if (isMultiSelectActive) {
                        onToggleSelect()
                      } else {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onDoubleTapHeart()
                      }
                    },
                    onLongClick = {
                      view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                      onLongPress()
                    }
                  )
                  .padding(horizontal = 12.dp, vertical = 12.dp)
                  .testTag("video_preview_tap_${message.id}"),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Box(
                  modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.2f)),
                  contentAlignment = Alignment.Center
                ) {
                  Icon(Icons.Rounded.PlayArrow, contentDescription = "Play encrypted video", tint = palette.accent, modifier = Modifier.size(24.dp))
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = if (message.isQueuedOffline || message.deliveryState == DeliveryState.QUEUED_OFFLINE) {
                      "Encrypted Video (Queued)"
                    } else {
                      "Encrypted Video"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                  )
                  Text(
                    text = "Tap to decrypt & play · ${message.mediaMimeType ?: "video/mp4"}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = if (message.isQueuedOffline) VaultAmber else TextSecondary
                  )
                }
              }
            }
          }
          MessageType.AUDIO -> {
            if (message.isConsumed) ConsumedMediaChip("Audio played · shredded")
            else {
              val meta = remember(message.decryptedBody, message.mediaMimeType) {
                AttachmentFileMeta.fromJsonOrFallback(message.decryptedBody, message.mediaMimeType)
              }
              Row(
                modifier = Modifier.widthIn(min = 216.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Surface(
                  onClick = onToggleVoicePlay,
                  shape = CircleShape,
                  color = palette.accent.copy(alpha = 0.18f),
                  modifier = Modifier.size(44.dp)
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = if (isPlayingVoice) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                      contentDescription = if (isPlayingVoice) "Pause audio" else "Play audio",
                      tint = palette.accent,
                      modifier = Modifier.size(22.dp)
                    )
                  }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(meta.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Text(
                    "${meta.formattedSize()} · ${if (message.isViewOnce) "1× LISTEN" else "AUDIO"}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = if (message.isViewOnce) VaultAmber else TextTertiary
                  )
                }
              }
            }
          }
          MessageType.FILE -> {
            val meta = remember(message.decryptedBody, message.mediaMimeType) {
              AttachmentFileMeta.fromJsonOrFallback(message.decryptedBody, message.mediaMimeType)
            }
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ObsidianVoid.copy(alpha = 0.58f))
                .padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(Icons.Rounded.Description, contentDescription = null, tint = palette.accent, modifier = Modifier.size(24.dp))
              Spacer(modifier = Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(meta.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                  "AES-256 · ${meta.formattedSize()}",
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                  color = TextTertiary
                )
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
                  VoiceWaveformSeekbar(
                    samples = message.waveformSamples,
                    progress = playbackProgress,
                    activeColor = if (message.isViewOnce) VaultAmber else palette.accent,
                    onSeekFraction = onSeekVoice
                  )
                  Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text("0:${durationSec.toString().padStart(2, '0')}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily), color = TextSecondary)
                    if (message.isViewOnce) {
                      Text("1× LISTEN", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily), color = VaultAmber)
                    }
                    Surface(
                      onClick = onCycleVoicePreset,
                      shape = RoundedCornerShape(6.dp),
                      color = if (voicePreset != VoiceChangerPreset.NORMAL) palette.accent.copy(alpha = 0.2f) else ObsidianVoid.copy(alpha = 0.55f),
                      border = BorderStroke(0.75.dp, if (voicePreset != VoiceChangerPreset.NORMAL) palette.accent else palette.glassBorder),
                      modifier = Modifier.testTag("voice_preset_bubble_chip_${message.id}")
                    ) {
                      Text(
                        text = voicePreset.shortLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                          fontFamily = JetBrainsMonoFamily,
                          fontWeight = FontWeight.Bold
                        ),
                        color = if (voicePreset != VoiceChangerPreset.NORMAL) palette.accent else TextSecondary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        maxLines = 1
                      )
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
            val highlightedText = remember(message.decryptedBody, searchQuery) {
              if (searchQuery.isBlank()) null
              else buildAnnotatedString {
                val body = message.decryptedBody
                append(body)
                var start = 0
                while (start < body.length) {
                  val idx = body.indexOf(searchQuery, startIndex = start, ignoreCase = true)
                  if (idx < 0) break
                  addStyle(
                    style = SpanStyle(
                      background = VaultAmber.copy(alpha = 0.42f),
                      color = TextPrimary,
                      fontWeight = FontWeight.SemiBold
                    ),
                    start = idx,
                    end = idx + searchQuery.length
                  )
                  start = idx + searchQuery.length
                }
              }
            }
            val baseBodyLarge = MaterialTheme.typography.bodyLarge
            val msgTextStyle = remember(baseBodyLarge, chatTheme.bubbleStyle) {
              val isBoldCard = chatTheme.bubbleStyle == ChatBubbleStyle.BOLD_CARD
              val isComicSketch = chatTheme.bubbleStyle == ChatBubbleStyle.COMIC_SKETCH
              baseBodyLarge.copy(
                lineHeight = 22.sp,
                fontWeight = if (isBoldCard || isComicSketch) FontWeight.Medium else FontWeight.Normal,
                fontSize = if (isBoldCard) 15.5.sp else 16.sp
              )
            }
            val msgTextColor = Color(0xFFFFFFFF)
            if (highlightedText != null) {
              Text(
                text = highlightedText,
                style = msgTextStyle,
                color = msgTextColor
              )
            } else {
              Text(
                text = message.decryptedBody,
                style = msgTextStyle,
                color = msgTextColor
              )
            }
          }
          MessageType.MASTI_CARD -> {
            val card = MastiCard.fromJson(message.decryptedBody)
            if (card != null) {
              MastiCardBubble(
                card = card,
                accentColor = accentColor,
                onReplyToCard = onSwipeReply,
                onShuffleNext = { onShuffleMastiNext(card.category) }
              )
            } else {
              Text(message.decryptedBody, color = TextPrimary)
            }
          }
          MessageType.POLL_CARD -> {
            val poll = RapidFirePoll.fromJson(message.decryptedBody)
            if (poll != null) {
              RapidFirePollBubble(
                poll = poll,
                accentColor = accentColor,
                onVote = onVotePoll
              )
            } else {
              Text(message.decryptedBody, color = TextPrimary)
            }
          }
          MessageType.SECRET_NOTE -> {
            val note = SecretNotePayload.fromJson(message.decryptedBody)
            if (note != null) {
              SecretScratchNoteBubble(
                note = note,
                onReveal = onRevealSecret
              )
            } else {
              Text(message.decryptedBody, color = TextPrimary)
            }
          }
          MessageType.THEME_EVENT -> Unit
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
          if (isSelected) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = palette.accent, modifier = Modifier.size(13.dp))
          }
          if (message.isSilent) {
            Icon(Icons.Rounded.NotificationsOff, contentDescription = "Sent silently", tint = TextTertiary, modifier = Modifier.size(12.dp))
          }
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
              text = if (message.isEdited && !message.isDeleted) "$formattedTime (edited)" else formattedTime,
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
              color = bubbleMetaColor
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
            val state = message.deliveryState
            val icon = when {
              message.isQueuedOffline || state == DeliveryState.QUEUED_OFFLINE -> Icons.Rounded.Schedule
              state == DeliveryState.SENDING -> Icons.Rounded.Schedule
              state == DeliveryState.SEALED_LOCAL -> Icons.Rounded.Done
              else -> Icons.Rounded.DoneAll
            }
            val tint = when {
              message.isQueuedOffline || state == DeliveryState.QUEUED_OFFLINE -> VaultAmber
              state == DeliveryState.SENDING -> TextTertiary
              state == DeliveryState.READ_LOCAL -> ReadTickBlue
              else -> GreyTickColor
            }
            val description = when {
              message.isQueuedOffline || state == DeliveryState.QUEUED_OFFLINE -> "Queued"
              state == DeliveryState.SENDING -> "Sending"
              state == DeliveryState.SEALED_LOCAL -> "Sent"
              state == DeliveryState.P2P_DELIVERED || state == DeliveryState.RELAYED_PURGED -> "Delivered"
              else -> "Read"
            }
            val iconSize = if (icon == Icons.Rounded.Schedule) 13.dp else 15.dp
            Icon(
              imageVector = icon,
              contentDescription = description,
              tint = tint,
              modifier = Modifier.size(iconSize)
            )
          }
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

/**
 * Full-screen decrypted media viewer for BOTH sent/queued and received photos & videos.
 * Decrypts strictly on Dispatchers.IO and securely shreds any temporary preview file on close/dispose.
 */
@Composable
private fun PendingMediaUploadBubble(
  upload: PendingMediaUpload,
  accentColor: Color,
  corner: androidx.compose.ui.unit.Dp
) {
  val shape = RoundedCornerShape(
    topStart = corner,
    topEnd = 6.dp,
    bottomStart = corner,
    bottomEnd = corner
  )
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 4.dp, vertical = 2.dp),
    contentAlignment = Alignment.CenterEnd
  ) {
    Column(
      modifier = Modifier
        .width(236.dp)
        .clip(shape)
        .background(accentColor.copy(alpha = 0.24f))
        .border(BorderStroke(1.dp, accentColor.copy(alpha = 0.65f)), shape)
        .padding(6.dp)
        .testTag("pending_media_bubble_${upload.id}")
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(176.dp)
          .clip(RoundedCornerShape((corner - 4.dp).coerceAtLeast(8.dp)))
          .background(ObsidianVoid.copy(alpha = 0.72f)),
        contentAlignment = Alignment.Center
      ) {
        val bmp = upload.previewBitmap
        if (bmp != null) {
          Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = if (upload.isVideo) "Sending video" else "Sending photo",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
          )
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(Color.Black.copy(alpha = 0.42f))
          )
        }
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Box(
            modifier = Modifier
              .size(52.dp)
              .clip(CircleShape)
              .background(Color.Black.copy(alpha = 0.56f)),
            contentAlignment = Alignment.Center
          ) {
            CircularProgressIndicator(
              color = VaultEmerald,
              strokeWidth = 3.dp,
              modifier = Modifier.size(36.dp)
            )
            Icon(
              imageVector = if (upload.isVideo) Icons.Rounded.Videocam else Icons.Rounded.Lock,
              contentDescription = null,
              tint = Color.White,
              modifier = Modifier.size(16.dp)
            )
          }
          Surface(
            color = Color.Black.copy(alpha = 0.68f),
            shape = CircleShape
          ) {
            Text(
              text = upload.statusLabel,
              style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.SemiBold
              ),
              color = Color.White,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
          }
        }
        if (upload.isVideo) {
          Surface(
            color = Color.Black.copy(alpha = 0.65f),
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier
              .align(Alignment.TopStart)
              .padding(8.dp)
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
              Icon(Icons.Rounded.Videocam, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
              Text(
                text = "VIDEO",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = Color.White
              )
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(4.dp))
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = if (upload.isViewOnce) "View-once · ${upload.statusLabel}" else upload.statusLabel,
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
          color = TextSecondary
        )
      }
    }
  }
}

@Composable
private fun FullScreenMediaViewerDialog(
  message: ChatMessage,
  loadFullImageBitmap: suspend (ChatMessage) -> Bitmap?,
  onDecryptMediaToTempFile: suspend (ChatMessage, ((Float) -> Unit)?) -> Result<File>,
  onShredTempPreviewFile: (File?) -> Unit,
  onDismiss: () -> Unit
) {
  val palette = VaultTheme.palette
  val isVideo = message.type == MessageType.VIDEO

  var tempVideoFile by remember(message.id) { mutableStateOf<File?>(null) }
  var videoError by remember(message.id) { mutableStateOf<String?>(null) }
  var isDecryptingVideo by remember(message.id) { mutableStateOf(isVideo) }
  var decryptProgress by remember(message.id) { mutableFloatStateOf(0f) }
  var showPct by remember(message.id) { mutableStateOf(false) }

  var imageBitmap by remember(message.id) { mutableStateOf<Bitmap?>(null) }
  var isDecryptingImage by remember(message.id) { mutableStateOf(!isVideo) }
  var imageFailed by remember(message.id) { mutableStateOf(false) }

  var scale by remember(message.id) { mutableFloatStateOf(1f) }
  var offset by remember(message.id) { mutableStateOf(Offset.Zero) }

  val latestShred by rememberUpdatedState(onShredTempPreviewFile)

  LaunchedEffect(isDecryptingVideo) {
    if (isDecryptingVideo) {
      showPct = false
      delay(1_000L)
      if (isDecryptingVideo) showPct = true
    } else {
      showPct = false
    }
  }

  LaunchedEffect(message.id, isVideo) {
    if (isVideo) {
      isDecryptingVideo = true
      decryptProgress = 0f
      videoError = null
      val res = onDecryptMediaToTempFile(message) { p -> decryptProgress = p }
      res.onSuccess { file ->
        tempVideoFile = file
      }.onFailure { err ->
        videoError = err.message ?: "Unable to decrypt video preview"
      }
      isDecryptingVideo = false
    } else {
      isDecryptingImage = true
      imageFailed = false
      val bmp = loadFullImageBitmap(message)
      imageBitmap = bmp
      imageFailed = (bmp == null)
      isDecryptingImage = false
    }
  }

  DisposableEffect(message.id) {
    onDispose {
      tempVideoFile?.let { file -> latestShred(file) }
      tempVideoFile = null
    }
  }

  Dialog(
    onDismissRequest = {
      tempVideoFile?.let { latestShred(it) }
      tempVideoFile = null
      onDismiss()
    },
    properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color.Black)
        .windowInsetsPadding(WindowInsets.statusBars)
        .navigationBarsPadding()
        .testTag("fullscreen_media_viewer")
    ) {
      when {
        isVideo && isDecryptingVideo -> {
          Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            if (showPct && decryptProgress > 0f) {
              CircularProgressIndicator(
                progress = { decryptProgress.coerceIn(0f, 1f) },
                color = palette.accent,
                trackColor = Color.White.copy(alpha = 0.2f)
              )
              Text(
                "Decrypting ${(decryptProgress * 100).toInt().coerceIn(0, 100)}%…",
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                color = Color.White.copy(alpha = 0.9f)
              )
            } else {
              CircularProgressIndicator(color = palette.accent)
              Text(
                "Decrypting video…",
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                color = Color.White.copy(alpha = 0.85f)
              )
            }
          }
        }
        isVideo && videoError != null -> {
          Column(
            modifier = Modifier
              .align(Alignment.Center)
              .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Icon(Icons.Rounded.Videocam, contentDescription = null, tint = VaultAmber, modifier = Modifier.size(36.dp))
            Text(
              text = videoError.orEmpty(),
              style = MaterialTheme.typography.bodyMedium,
              color = Color.White
            )
          }
        }
        isVideo && tempVideoFile != null -> {
          val file = tempVideoFile ?: return@Box
          AndroidView(
            factory = { ctx ->
              VideoView(ctx).apply {
                val controller = MediaController(ctx)
                controller.setAnchorView(this)
                setMediaController(controller)
                setVideoPath(file.absolutePath)
                setOnPreparedListener { mp ->
                  mp.isLooping = false
                  start()
                }
                setOnErrorListener { _, _, _ ->
                  videoError = "Playback failed for this video format"
                  true
                }
              }
            },
            modifier = Modifier
              .fillMaxWidth()
              .align(Alignment.Center)
          )
        }
        !isVideo && isDecryptingImage -> {
          Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            CircularProgressIndicator(color = palette.accent)
            Text(
              "Decrypting image…",
              style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
              color = Color.White.copy(alpha = 0.85f)
            )
          }
        }
        !isVideo && imageBitmap != null -> {
          val img = imageBitmap ?: return@Box
          Image(
            bitmap = img.asImageBitmap(),
            contentDescription = "Full-screen decrypted image",
            contentScale = ContentScale.Fit,
            modifier = Modifier
              .fillMaxSize()
              .pointerInput(message.id) {
                detectTransformGestures { _, pan, zoom, _ ->
                  val newScale = (scale * zoom).coerceIn(1f, 4f)
                  scale = newScale
                  offset = if (newScale > 1f) offset + pan else Offset.Zero
                }
              }
              .graphicsLayer(
                scaleX = scale,
                scaleY = scale,
                translationX = offset.x,
                translationY = offset.y
              )
          )
        }
        else -> {
          Column(
            modifier = Modifier
              .align(Alignment.Center)
              .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Icon(Icons.Rounded.Image, contentDescription = null, tint = VaultAmber, modifier = Modifier.size(36.dp))
            Text(
              text = if (imageFailed) "Encrypted image could not be decrypted" else "Loading media…",
              style = MaterialTheme.typography.bodyMedium,
              color = Color.White
            )
          }
        }
      }

      // Top overlay controls (Close button + encrypted badge)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .align(Alignment.TopCenter)
          .background(Color.Black.copy(alpha = 0.55f))
          .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(start = 8.dp)
        ) {
          Icon(Icons.Rounded.Lock, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = when {
              message.isQueuedOffline || message.deliveryState == DeliveryState.QUEUED_OFFLINE ->
                if (isVideo) "Queued Video · Local Preview" else "Queued Photo · Local Preview"
              isVideo -> "Encrypted Video · Shreds on close"
              else -> "Encrypted Photo · Pinch to zoom"
            },
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
            color = Color.White
          )
        }
        IconButton(
          onClick = {
            tempVideoFile?.let { latestShred(it) }
            tempVideoFile = null
            onDismiss()
          },
          modifier = Modifier.testTag("media_viewer_close_button")
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "Close media viewer",
            tint = Color.White,
            modifier = Modifier.size(26.dp)
          )
        }
      }
    }
  }
}

private val GreyTickColor = Color(0xFF9AA3B2)
private val ReadTickBlue = Color(0xFF34B7F1)

@Composable
private fun DraftScheduleButton(
  draftFieldState: MutableState<TextFieldValue>,
  accentColor: Color,
  onClick: () -> Unit
) {
  val hasText = draftFieldState.value.text.isNotBlank()
  IconButton(
    enabled = hasText,
    onClick = onClick,
    modifier = Modifier.testTag("chat_schedule_button")
  ) {
    Icon(
      Icons.Rounded.Schedule,
      contentDescription = "Schedule encrypted message",
      tint = if (hasText) accentColor else TextTertiary.copy(alpha = 0.5f),
      modifier = Modifier.size(20.dp)
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DraftInputAndActionRow(
  draftFieldState: MutableState<TextFieldValue>,
  palette: com.example.ui.theme.VaultPalette,
  isRecordingVoice: Boolean,
  isVoiceLocked: Boolean,
  pendingMicDragHint: Boolean,
  onPendingMicDragHintChange: (Boolean) -> Unit,
  micLockOffsetY: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
  lockSlideThresholdPx: Float,
  showSendOptionsMenu: Boolean,
  onShowSendOptionsMenuChange: (Boolean) -> Unit,
  onSaveDraft: (String) -> Unit,
  onSendNow: (String, Boolean) -> Unit,
  onOpenScheduleDialog: () -> Unit,
  onMicClick: () -> Unit,
  onMicLockTriggered: () -> Unit,
  onSendLongClick: () -> Unit
) {
  val scope = rememberCoroutineScope()
  val draftField = draftFieldState.value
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
        if (draftField.text.isEmpty()) {
          Text(
            text = stringResource(R.string.chat_input_placeholder),
            style = MaterialTheme.typography.bodyLarge,
            color = TextTertiary
          )
        }
        BasicTextField(
          value = draftField,
          onValueChange = { next ->
            draftFieldState.value = next
            onSaveDraft(next.text)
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

    if (draftField.text.isNotBlank()) {
      Box {
        Box(
          modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(palette.accent)
            .combinedClickable(
              onClick = {
                val payload = draftFieldState.value.text
                draftFieldState.value = TextFieldValue("")
                onSendNow(payload, false)
              },
              onLongClick = onSendLongClick
            )
            .testTag("chat_send_button"),
          contentAlignment = Alignment.Center
        ) {
          Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = stringResource(R.string.chat_send), tint = ObsidianVoid, modifier = Modifier.size(21.dp))
        }
        DropdownMenu(
          expanded = showSendOptionsMenu,
          onDismissRequest = { onShowSendOptionsMenuChange(false) },
          containerColor = palette.surfaceElevated
        ) {
          DropdownMenuItem(
            leadingIcon = { Icon(Icons.Rounded.NotificationsOff, contentDescription = null, tint = palette.accent) },
            text = { Text("Send Silently (no sound/vibe)", color = TextPrimary) },
            onClick = {
              onShowSendOptionsMenuChange(false)
              val payload = draftFieldState.value.text
              draftFieldState.value = TextFieldValue("")
              onSendNow(payload, true)
            },
            modifier = Modifier.testTag("send_silently_option")
          )
          DropdownMenuItem(
            leadingIcon = { Icon(Icons.Rounded.Schedule, contentDescription = null, tint = VaultAmber) },
            text = { Text("Schedule Message", color = TextPrimary) },
            onClick = {
              onShowSendOptionsMenuChange(false)
              onOpenScheduleDialog()
            },
            modifier = Modifier.testTag("send_schedule_option")
          )
        }
      }
    } else {
      Box(contentAlignment = Alignment.Center) {
        if (pendingMicDragHint || (isRecordingVoice && !isVoiceLocked)) {
          Surface(
            shape = CircleShape,
            color = palette.surfaceElevated,
            border = BorderStroke(0.75.dp, palette.accent.copy(alpha = 0.55f)),
            modifier = Modifier
              .offset { IntOffset(0, (-58).dp.roundToPx() + micLockOffsetY.value.roundToInt().coerceAtLeast(-20)) }
          ) {
            Icon(
              imageVector = if (isVoiceLocked) Icons.Rounded.Lock else Icons.Rounded.KeyboardArrowUp,
              contentDescription = "Slide up to lock recording",
              tint = palette.accent,
              modifier = Modifier.padding(6.dp).size(16.dp)
            )
          }
        }
        Surface(
          onClick = onMicClick,
          shape = CircleShape,
          color = if (isRecordingVoice) VaultCrimson else palette.surfaceElevated,
          border = BorderStroke(1.dp, if (isRecordingVoice) VaultCrimson else palette.accent.copy(alpha = 0.45f)),
          modifier = Modifier
            .size(48.dp)
            .pointerInput(isRecordingVoice, isVoiceLocked) {
              detectVerticalDragGestures(
                onDragStart = { onPendingMicDragHintChange(true) },
                onDragEnd = {
                  onPendingMicDragHintChange(false)
                  scope.launch { micLockOffsetY.animateTo(0f, spring()) }
                },
                onDragCancel = {
                  onPendingMicDragHintChange(false)
                  scope.launch { micLockOffsetY.animateTo(0f, spring()) }
                },
                onVerticalDrag = { change, dragAmount ->
                  val next = (micLockOffsetY.value + dragAmount).coerceIn(-lockSlideThresholdPx * 1.4f, 0f)
                  if (next < 0f) change.consume()
                  scope.launch { micLockOffsetY.snapTo(next) }
                  if (next <= -lockSlideThresholdPx && !isVoiceLocked) {
                    onMicLockTriggered()
                  }
                }
              )
            }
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
