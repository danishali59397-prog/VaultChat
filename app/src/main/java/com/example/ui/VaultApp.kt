package com.example.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.core.media.LocalSafeMediaPicker
import com.example.core.media.rememberRootSafeMediaPickerHost
import com.example.core.update.AppUpdateDialogState
import com.example.domain.model.AppDisguiseMode
import com.example.domain.model.ChatThemeConfig
import com.example.domain.model.PersonalVaultState
import com.example.domain.model.VaultContact
import com.example.ui.components.AppUpdateDialog
import com.example.ui.components.FloatingPillNavBar
import com.example.ui.components.ObsidianBackdrop
import com.example.ui.components.SafetyNumberDialog
import com.example.ui.components.WelcomeGuideDialog
import com.example.ui.screens.CalculatorLockScreen
import com.example.ui.screens.ChatDetailScreen
import com.example.ui.screens.ChatVaultPinDialog
import com.example.ui.screens.ChatVaultScreen
import com.example.ui.screens.ClockDisguiseScreen
import com.example.ui.screens.ContactProfileScreen
import com.example.ui.screens.ContactsScreen
import com.example.ui.screens.InboxScreen
import com.example.ui.screens.LockScreen
import com.example.ui.screens.NotepadDisguiseScreen
import com.example.ui.screens.PersonalVaultScreen
import com.example.ui.screens.PrivacySettingsScreen
import com.example.ui.screens.StorageDataScreen
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.VaultChatTheme
import com.example.ui.theme.VaultTheme
import kotlinx.coroutines.launch

object VaultRoutes {
  const val HOME = "home"
  const val INBOX = "inbox"
  const val CONTACTS = "contacts"
  const val SETTINGS = "settings"
  const val CHAT_VAULT = "vault_hidden"
  const val PERSONAL_VAULT = "personal_vault"
  const val STORAGE_DATA = "storage_data"
  const val CHAT_DETAIL = "chat/{contactId}"
  const val CONTACT_PROFILE = "profile/{contactId}"

  fun chatDetail(contactId: String): String = "chat/$contactId"
  fun contactProfile(contactId: String): String = "profile/$contactId"
}

@Composable
fun VaultApp(
  viewModel: VaultViewModel,
  canUseBiometrics: Boolean = false,
  onRequestBiometricUnlock: ((String) -> Unit) -> Unit = {}
) {
  val rootMediaPickerHost = rememberRootSafeMediaPickerHost(
    onBeforeLaunch = viewModel::suppressAutoLockForSystemPicker
  )
  val lockState by viewModel.lockState.collectAsStateWithLifecycle()
  val settings by viewModel.settings.collectAsStateWithLifecycle()

  CompositionLocalProvider(LocalSafeMediaPicker provides rootMediaPickerHost) {
  VaultChatTheme(
    themePreset = settings.themePreset,
    bubbleAccent = settings.bubbleAccent
  ) {
    val palette = VaultTheme.palette
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val hiddenConversations by viewModel.hiddenConversations.collectAsStateWithLifecycle()
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    val statusUpdates by viewModel.statusUpdates.collectAsStateWithLifecycle()
    val relayQueueCount by viewModel.relayQueueCount.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val peerP2pStates by viewModel.peerP2pStates.collectAsStateWithLifecycle()
    val p2pTransferProgress by viewModel.p2pTransferProgress.collectAsStateWithLifecycle()
    val voluntaryMood by viewModel.voluntaryMood.collectAsStateWithLifecycle()
    val customStickers by viewModel.customStickers.collectAsStateWithLifecycle()
    val globalChatTheme by viewModel.globalChatTheme.collectAsStateWithLifecycle()
    val personalVaultState by viewModel.personalVaultState.collectAsStateWithLifecycle()
    val storageSummaries by viewModel.storageSummaries.collectAsStateWithLifecycle()
    val isDecoySession by viewModel.isDecoySession.collectAsStateWithLifecycle()
    val isRecordingVoice by viewModel.isRecordingVoice.collectAsStateWithLifecycle()
    val isVoiceLocked by viewModel.isVoiceLocked.collectAsStateWithLifecycle()
    val isRecordingPaused by viewModel.isRecordingPaused.collectAsStateWithLifecycle()
    val voicePreview by viewModel.voicePreview.collectAsStateWithLifecycle()
    val recordingWaveform by viewModel.recordingWaveform.collectAsStateWithLifecycle()
    val recordingElapsedSec by viewModel.recordingElapsedSec.collectAsStateWithLifecycle()
    val playingMessageId by viewModel.playingMessageId.collectAsStateWithLifecycle()
    val playbackProgress by viewModel.playbackProgress.collectAsStateWithLifecycle()
    val voiceSpeed by viewModel.voiceSpeed.collectAsStateWithLifecycle()
    val bubbleVoicePresetOverrides by viewModel.bubbleVoicePresetOverrides.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val updateDialogState by viewModel.updateDialogState.collectAsStateWithLifecycle()
    val isCheckingUpdate by viewModel.isCheckingUpdate.collectAsStateWithLifecycle()

    val shownConversations = if (isDecoySession) emptyList() else conversations
    val shownHiddenConversations = if (isDecoySession) emptyList() else hiddenConversations
    val shownContacts = if (isDecoySession) emptyList() else contacts
    val shownStatuses = if (isDecoySession) emptyList() else statusUpdates
    val shownPersonalVault = if (isDecoySession) PersonalVaultState() else personalVaultState

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val navController = rememberNavController()
    val homePagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })
    var showChatVaultPinPrompt by remember { mutableStateOf(false) }
    var safetyNumberPeerId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
      viewModel.toastEvents.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }

    LaunchedEffect(Unit) {
      viewModel.wipeUnlockedSignal.collect {
        navController.navigate(VaultRoutes.HOME) { popUpTo(0) { inclusive = true } }
        homePagerState.scrollToPage(0)
      }
    }

    val isLocked by viewModel.isLocked.collectAsStateWithLifecycle()
    val hasSeenWelcomeGuide by viewModel.hasSeenWelcomeGuide.collectAsStateWithLifecycle()
    val lockGate by viewModel.lockGate.collectAsStateWithLifecycle()
    val pendingNotificationChatId by viewModel.pendingNotificationChatId.collectAsStateWithLifecycle()
    val effectiveLocked = viewModel.isLockedImmediate || isLocked || lockState !is LockUiState.Unlocked
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var wasLocked by remember { mutableStateOf(effectiveLocked) }
    LaunchedEffect(effectiveLocked) {
      if (wasLocked != effectiveLocked) {
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
      }
      wasLocked = effectiveLocked
    }
    LaunchedEffect(effectiveLocked, pendingNotificationChatId) {
      val target = pendingNotificationChatId
      if (!effectiveLocked && !target.isNullOrBlank()) {
        navController.navigate(VaultRoutes.chatDetail(target)) {
          launchSingleTop = true
        }
        viewModel.consumePendingNotificationChat()
      }
    }
    val activeDisguiseMode = when {
      lockGate.selectedDisguiseModeId != AppDisguiseMode.VAULTCHAT.id ->
        AppDisguiseMode.fromId(lockGate.selectedDisguiseModeId)
      settings.disguiseMode != AppDisguiseMode.VAULTCHAT ->
        settings.disguiseMode
      lockGate.calculatorDisguiseEnabled || settings.calculatorLockEnabled ->
        AppDisguiseMode.CALCULATOR
      else ->
        AppDisguiseMode.VAULTCHAT
    }
    val panicArmed = lockGate.panicWipeEnabled || settings.panicWipeEnabled

    // Strictly fail-closed 3-state gate (Checking -> Locked -> Unlocked):
    // NEVER compose or mount the real NavHost/home/chat screens until lockGate is Unlocked.
    // Cached contacts/messages/themes remain warm in ViewModel memory for instant unlock.
    ObsidianBackdrop(modifier = Modifier.fillMaxSize()) {
      Box(modifier = Modifier.fillMaxSize()) {
        if (effectiveLocked) {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(ObsidianVoid)
              .pointerInput(Unit) {}
          ) {
            ObsidianBackdrop(modifier = Modifier.fillMaxSize()) {
              when (activeDisguiseMode) {
                AppDisguiseMode.CALCULATOR -> CalculatorLockScreen(
                  panicWipeEnabled = panicArmed,
                  onSubmitSecretCode = { digits, onNotSecret ->
                    viewModel.submitCalculatorSecretCode(digits, onNotSecret = onNotSecret)
                  },
                  onTriggerPanicWipe = viewModel::triggerPanicWipeFromHeader
                )

                AppDisguiseMode.CLOCK -> ClockDisguiseScreen(
                  panicWipeEnabled = panicArmed,
                  biometricEnabled = lockGate.biometricEnabled || settings.biometricEnabled,
                  canUseBiometrics = canUseBiometrics,
                  onRequestBiometricUnlock = onRequestBiometricUnlock,
                  onSubmitSecretCode = viewModel::submitCalculatorSecretCode,
                  onTriggerPanicWipe = viewModel::triggerPanicWipeFromHeader
                )

                AppDisguiseMode.NOTES -> NotepadDisguiseScreen(
                  panicWipeEnabled = panicArmed,
                  onSubmitSecretCode = viewModel::submitCalculatorSecretCode,
                  onTriggerPanicWipe = viewModel::triggerPanicWipeFromHeader
                )

                AppDisguiseMode.VAULTCHAT -> if (lockState is LockUiState.Initializing) {
                  Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                  ) {
                    CircularProgressIndicator(
                      color = palette.accent,
                      strokeWidth = 2.dp,
                      modifier = Modifier.size(28.dp)
                    )
                  }
                } else {
                  LockScreen(
                    state = lockState,
                    vaultId = settings.vaultId,
                    hasDuressPin = settings.hasDuressPin,
                    panicWipeEnabled = panicArmed,
                    biometricEnabled = settings.biometricEnabled,
                    canUseBiometrics = canUseBiometrics,
                    onRequestBiometricUnlock = onRequestBiometricUnlock,
                    onTriggerPanicWipe = viewModel::triggerPanicWipeFromHeader,
                    onDigit = viewModel::onPinDigit,
                    onBackspace = viewModel::onPinBackspace
                  )
                }
              }
            }
          }
        } else {
          Box(modifier = Modifier.fillMaxSize()) {
          val backStackEntry by navController.currentBackStackEntryAsState()
          val currentRoute = backStackEntry?.destination?.route
          val showBottomBar = currentRoute == VaultRoutes.HOME || currentRoute == null

          val currentTabRoute = when (homePagerState.currentPage) {
            1 -> VaultRoutes.CONTACTS
            2 -> VaultRoutes.SETTINGS
            else -> VaultRoutes.INBOX
          }

          val showToast: (String) -> Unit = { message ->
            scope.launch { snackbarHostState.showSnackbar(message) }
          }

          val navigateTab: (String) -> Unit = { route ->
            val targetPage = when (route) {
              VaultRoutes.CONTACTS -> 1
              VaultRoutes.SETTINGS -> 2
              else -> 0
            }
            scope.launch {
              if (currentRoute != VaultRoutes.HOME) {
                navController.popBackStack(VaultRoutes.HOME, inclusive = false)
              }
              homePagerState.animateScrollToPage(
                page = targetPage,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
              )
            }
          }

          Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
              SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                  snackbarData = data,
                  containerColor = palette.surfaceElevated,
                  contentColor = TextPrimary,
                  actionColor = palette.accent
                )
              }
            },
            bottomBar = {
              if (showBottomBar) {
                FloatingPillNavBar(
                  currentRoute = currentTabRoute,
                  onNavigate = navigateTab,
                  inboxRoute = VaultRoutes.INBOX,
                  contactsRoute = VaultRoutes.CONTACTS,
                  settingsRoute = VaultRoutes.SETTINGS
                )
              }
            }
          ) { innerPadding ->
            Box(
              modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
            ) {
              NavHost(
                navController = navController,
                startDestination = VaultRoutes.HOME,
                enterTransition = { fadeIn(tween(180, easing = FastOutSlowInEasing)) },
                exitTransition = { fadeOut(tween(160, easing = FastOutSlowInEasing)) },
                popEnterTransition = { fadeIn(tween(180, easing = FastOutSlowInEasing)) },
                popExitTransition = { fadeOut(tween(160, easing = FastOutSlowInEasing)) },
                modifier = Modifier.fillMaxSize()
              ) {
                composable(VaultRoutes.HOME) {
                  HorizontalPager(
                    state = homePagerState,
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxSize()
                  ) { page ->
                    when (page) {
                      0 -> InboxScreen(
                        conversations = shownConversations,
                        contacts = shownContacts,
                        statuses = shownStatuses,
                        defaultStatusPrivacyMode = settings.statusPrivacyMode,
                        defaultStatusExcludedIds = settings.statusExcludedIds,
                        defaultStatusIncludedIds = settings.statusIncludedIds,
                        transportMode = settings.transportMode,
                        connectionState = connectionState,
                        voluntaryMood = voluntaryMood,
                        onSelectVoluntaryMood = viewModel::saveVoluntaryMood,
                        onOpenChat = { contactId -> navController.navigate(VaultRoutes.chatDetail(contactId)) },
                        onTogglePinChat = { contactId, pinned -> viewModel.setContactPinned(contactId, pinned) },
                        onMoveToVault = { contactId -> viewModel.setContactHidden(contactId, true) },
                        onTriggerChatVault = { if (!isDecoySession) showChatVaultPinPrompt = true },
                        onPostStatus = viewModel::postStatusUpdate,
                        onDeleteStatus = viewModel::deleteStatusUpdate,
                        onOpenContacts = { navigateTab(VaultRoutes.CONTACTS) },
                        onOpenPersonalVault = { navController.navigate(VaultRoutes.PERSONAL_VAULT) },
                        isDecoySession = isDecoySession,
                        onLockNow = viewModel::lockVaultNow,
                        onRetryP2p = viewModel::retryAllDisconnectedP2p,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)
                      )

                      1 -> {
                        val myFingerprint = remember(settings.vaultId) {
                          if (settings.vaultId.isNotBlank()) viewModel.computeFingerprint(settings.vaultId) else ""
                        }
                        val myInviteCode = remember(settings.vaultId) {
                          if (settings.vaultId.isNotBlank()) viewModel.generateInviteCode(settings.vaultId) else ""
                        }
                        ContactsScreen(
                          myVaultId = settings.vaultId,
                          myFingerprint = myFingerprint,
                          inviteCode = myInviteCode,
                          contacts = shownContacts,
                          onAddContact = viewModel::addContact,
                          onToggleMutualAccepted = viewModel::setContactMutualAccepted,
                          onVerifyPeer = { peer -> safetyNumberPeerId = peer.vaultId },
                          onDeleteContact = viewModel::deleteContactAndThread,
                          onOpenChat = { contactId -> navController.navigate(VaultRoutes.chatDetail(contactId)) },
                          onShowToast = showToast,
                          isValidVaultId = viewModel::isValidVaultId,
                          normalizeVaultId = viewModel::normalizeVaultId,
                          modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)
                        )
                      }

                      else -> PrivacySettingsScreen(
                        settings = settings,
                        contacts = shownContacts,
                        keystoreActive = remember(settings.vaultId) { viewModel.isKeystoreActive() },
                        relayQueueCount = if (isDecoySession) 0 else relayQueueCount,
                        canUseBiometrics = canUseBiometrics,
                        onSelectThemePreset = viewModel::setThemePreset,
                        onSelectBubbleAccent = viewModel::setBubbleAccent,
                        globalChatTheme = globalChatTheme,
                        onSaveGlobalChatTheme = viewModel::saveGlobalChatTheme,
                        onSuppressAutoLock = viewModel::suppressAutoLockForSystemPicker,
                        onSelectDefaultTimer = { timer, resetExisting ->
                          viewModel.setDefaultTimer(timer, resetExisting)
                        },
                        onSelectTransportMode = viewModel::setTransportMode,
                        onUpdateStatusPrivacy = viewModel::setStatusPrivacyConfig,
                        onToggleAppLock = viewModel::setAppLockEnabled,
                        onSaveTurnConfig = viewModel::saveTurnConfig,
                        onToggleAutoLock = viewModel::setAutoLockOnBackground,
                        onSelectAutoLockTimeout = viewModel::setAutoLockTimeout,
                        onToggleBiometric = viewModel::setBiometricEnabled,
                        onToggleShakeToPanic = viewModel::setShakeToPanicEnabled,
                        onSelectShakeSensitivity = viewModel::setShakeSensitivity,
                        onToggleSilentSoundEmojis = viewModel::setSilentSoundEmojis,
                        onUpdateVaultPin = viewModel::updateVaultPin,
                        onUpdateDuressPin = viewModel::updateDuressPin,
                        onUpdateChatVaultPin = viewModel::setChatVaultPin,
                        onClearDuressPin = viewModel::clearDuressPin,
                        onSelectDisguiseMode = viewModel::applyDisguiseMode,
                        onUpdateDecoyPin = viewModel::updateDecoyPin,
                        onClearDecoyPin = viewModel::clearDecoyPin,
                        onTogglePanicWipeEnabled = viewModel::setPanicWipeEnabled,
                        onUpdatePanicCode = viewModel::updatePanicCode,
                        onClearPanicCode = viewModel::clearPanicCode,
                        onSaveStealthNotifConfig = viewModel::saveStealthNotificationConfig,
                        onPreviewStealthNotif = viewModel::previewStealthNotification,
                        onOpenPersonalVault = { navController.navigate(VaultRoutes.PERSONAL_VAULT) },
                        onOpenStorageData = { navController.navigate(VaultRoutes.STORAGE_DATA) },
                        isCheckingUpdate = isCheckingUpdate,
                        onCheckForUpdates = { viewModel.checkForUpdates(manual = true) },
                        isDecoySession = isDecoySession,
                        onFlushRelayQueue = viewModel::flushRelayQueue,
                        onLockNow = viewModel::lockVaultNow,
                        onPanicWipe = viewModel::executeManualPanicWipe,
                        onShowToast = showToast,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)
                      )
                    }
                  }
                }

                composable(
                  route = VaultRoutes.CHAT_VAULT,
                  enterTransition = {
                    slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 4 } +
                      fadeIn(tween(180))
                  },
                  popExitTransition = {
                    slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { it / 4 } +
                      fadeOut(tween(160))
                  }
                ) {
                  ChatVaultScreen(
                    hiddenConversations = shownHiddenConversations,
                    onBack = { navController.popBackStack() },
                    onOpenChat = { contactId -> navController.navigate(VaultRoutes.chatDetail(contactId)) },
                    onUnhideChat = { contactId -> viewModel.setContactHidden(contactId, false) }
                  )
                }

                composable(
                  route = VaultRoutes.PERSONAL_VAULT,
                  enterTransition = {
                    slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 4 } +
                      fadeIn(tween(180))
                  },
                  popExitTransition = {
                    slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { it / 4 } +
                      fadeOut(tween(160))
                  }
                ) {
                  PersonalVaultScreen(
                    state = shownPersonalVault,
                    loadBitmap = viewModel::loadPersonalVaultBitmap,
                    onImportMedia = { uri, isVideo, onResult ->
                      viewModel.importPersonalVaultMedia(uri, isVideo, onResult)
                    },
                    onDeleteMedia = viewModel::deletePersonalVaultMedia,
                    onDeleteMediaBulk = viewModel::deletePersonalVaultMediaBulk,
                    onRestoreMediaToGallery = { item, onDone ->
                      viewModel.restorePersonalVaultMediaToGallery(item, onComplete = onDone)
                    },
                    onRestoreMediaBulk = viewModel::restorePersonalVaultMediaBulk,
                    onDecryptVideoToTempFile = viewModel::decryptPersonalVaultMediaToTempFile,
                    onShredTempFile = viewModel::shredPersonalVaultTempFile,
                    onUpsertNote = viewModel::upsertPersonalVaultNote,
                    onDeleteNote = viewModel::deletePersonalVaultNote,
                    onAddBookmark = viewModel::addPersonalVaultBookmark,
                    onDeleteBookmark = viewModel::deletePersonalVaultBookmark,
                    onSuppressAutoLock = viewModel::suppressAutoLockForSystemPicker,
                    onBack = { navController.popBackStack() },
                    onShowToast = showToast
                  )
                }

                composable(
                  route = VaultRoutes.STORAGE_DATA,
                  enterTransition = {
                    slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 4 } +
                      fadeIn(tween(180))
                  },
                  popExitTransition = {
                    slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { it / 4 } +
                      fadeOut(tween(160))
                  }
                ) {
                  StorageDataScreen(
                    summaries = if (isDecoySession) emptyList() else storageSummaries,
                    dataSaverEnabled = settings.dataSaverEnabled,
                    sendOriginalImages = settings.sendOriginalImages,
                    maxMediaLimit = settings.maxMediaLimit,
                    availableFreeBytes = remember(storageSummaries) { viewModel.availableFreeStorageBytes() },
                    onRefresh = viewModel::refreshStorageBreakdown,
                    onToggleDataSaver = viewModel::setDataSaverEnabled,
                    onToggleSendOriginalImages = viewModel::setSendOriginalImages,
                    onSelectMaxMediaLimit = viewModel::setMaxMediaLimit,
                    onClearChatMediaOnly = viewModel::clearChatMediaOnly,
                    onExportBackup = viewModel::exportVaultBackup,
                    onRestoreBackup = viewModel::restoreVaultBackup,
                    onSuppressAutoLock = viewModel::suppressAutoLockForSystemPicker,
                    onBack = { navController.popBackStack() },
                    onShowToast = showToast
                  )
                }

                composable(
                  route = VaultRoutes.CHAT_DETAIL,
                  arguments = listOf(navArgument("contactId") { type = NavType.StringType }),
                  enterTransition = {
                    slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 4 } +
                      fadeIn(tween(190))
                  },
                  exitTransition = { fadeOut(tween(140)) },
                  popEnterTransition = { fadeIn(tween(170)) },
                  popExitTransition = {
                    slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { it / 4 } +
                      fadeOut(tween(160))
                  }
                ) { entry ->
                  val rawContactId = entry.arguments?.getString("contactId").orEmpty()
                  val contactId = rawContactId.trim().uppercase()
                  val initialContact = remember(contactId) { viewModel.getCachedContact(contactId) }
                  val contactFlow = remember(contactId) { viewModel.observeContact(contactId) }
                  val emittedContact by contactFlow.collectAsStateWithLifecycle(initialValue = initialContact)
                  val contact = emittedContact ?: initialContact
                  var messageLimit by remember(contactId) { mutableIntStateOf(60) }
                  val initialMessages = remember(contactId) {
                    if (isDecoySession) emptyList() else viewModel.getCachedMessages(contactId)
                  }
                  val messagesFlow = remember(contactId, messageLimit) {
                    viewModel.observeRecentMessages(contactId, messageLimit)
                  }
                  val emittedMessages by messagesFlow.collectAsStateWithLifecycle(initialValue = initialMessages.ifEmpty { null })
                  var retainedMessages by remember(contactId) { mutableStateOf(initialMessages) }
                  LaunchedEffect(emittedMessages) {
                    val latest = emittedMessages
                    if (latest != null && (latest.isNotEmpty() || retainedMessages.isEmpty())) {
                      retainedMessages = latest
                    }
                  }
                  val latestEmitted = emittedMessages
                  val messages = when {
                    latestEmitted != null && (latestEmitted.isNotEmpty() || retainedMessages.isEmpty()) -> latestEmitted
                    else -> retainedMessages
                  }
                  val isLoadingMessages = !isDecoySession && emittedMessages == null && retainedMessages.isEmpty()
                  val pendingUploadsMap by viewModel.pendingMediaUploads.collectAsStateWithLifecycle()
                  val pendingUploads = pendingUploadsMap[contactId].orEmpty()
                  val totalCountFlow = remember(contactId) { viewModel.observeMessageCount(contactId) }
                  val totalCount by totalCountFlow.collectAsStateWithLifecycle(initialValue = initialMessages.size)
                  val initialChatTheme = remember(contactId) { viewModel.getCachedChatTheme(contactId) }
                  val chatThemeFlow = remember(contactId) { viewModel.observeChatTheme(contactId) }
                  val chatTheme by chatThemeFlow.collectAsStateWithLifecycle(initialValue = initialChatTheme)

                  val shownChatContact = if (isDecoySession) null else contact
                  val shownChatMessages = if (isDecoySession) emptyList() else messages
                  val shownPendingUploads = if (isDecoySession) emptyList() else pendingUploads
                  val shownTotalCount = if (isDecoySession) 0 else totalCount

                  val lastIncomingId = remember(shownChatMessages) {
                    shownChatMessages.lastOrNull { !it.isOutgoing }?.id
                  }
                  LaunchedEffect(contactId, shownChatMessages.size, lastIncomingId, isDecoySession, effectiveLocked) {
                    if (!isDecoySession && !effectiveLocked) viewModel.markThreadReadLocally(contactId)
                  }
                  androidx.compose.runtime.DisposableEffect(contactId, isDecoySession, effectiveLocked) {
                    viewModel.setActiveChatPeer(if (isDecoySession || effectiveLocked) null else contactId)
                    onDispose {
                      viewModel.setActiveChatPeer(null)
                    }
                  }

                  ChatDetailScreen(
                    contact = shownChatContact,
                    fallbackPeerId = if (isDecoySession) "" else contactId,
                    allContacts = shownContacts,
                    messages = shownChatMessages,
                    isLoadingMessages = isLoadingMessages,
                    pendingUploads = shownPendingUploads,
                    hasOlderMessages = !isDecoySession &&
                      shownChatMessages.isNotEmpty() &&
                      shownTotalCount > shownChatMessages.size,
                    chatTheme = chatTheme,
                    customStickers = if (isDecoySession) emptyList() else customStickers,
                    voluntaryMood = voluntaryMood,
                    isRecordingVoice = isRecordingVoice,
                    isVoiceLocked = isVoiceLocked,
                    isRecordingPaused = isRecordingPaused,
                    voicePreview = voicePreview,
                    recordingWaveform = recordingWaveform,
                    recordingElapsedSec = recordingElapsedSec,
                    playingMessageId = playingMessageId,
                    playbackProgress = playbackProgress,
                    voiceSpeed = voiceSpeed,
                    silentSoundEmojis = settings.silentSoundEmojis,
                    sendOriginalImages = settings.sendOriginalImages,
                    maxMediaLimitLabel = settings.maxMediaLimit.label,
                    onToggleSendOriginalImages = viewModel::setSendOriginalImages,
                    isOnline = isOnline,
                    peerP2pState = if (isDecoySession) {
                      com.example.data.transport.PeerP2pState.OFFLINE_STANDBY
                    } else {
                      peerP2pStates[contactId.uppercase()]
                        ?: com.example.data.transport.PeerP2pState.OFFLINE_STANDBY
                    },
                    p2pTransferProgress = if (isDecoySession) emptyMap() else p2pTransferProgress,
                    onConnectP2p = { viewModel.connectPeerP2p(contactId) },
                    loadDecryptedBitmap = viewModel::loadDecryptedThumbnail,
                    loadFullImageBitmap = viewModel::loadFullImageBitmap,
                    onDecryptMediaToTempFile = viewModel::decryptMessageMediaToTempFile,
                    onShredTempPreviewFile = viewModel::shredTempPreviewFile,
                    loadWallpaperBitmap = { blob -> viewModel.loadWallpaperBitmap(contactId, blob) },
                    onLoadOlderMessages = { messageLimit += 60 },
                    onOpenSafetyNumber = { if (contact != null) safetyNumberPeerId = contactId },
                    onOpenContactProfile = {
                      if (contact != null) navController.navigate(VaultRoutes.contactProfile(contactId))
                    },
                    onSaveChatTheme = { cfg, shareBoth, photoUri ->
                      viewModel.saveChatTheme(contactId, cfg, shareBoth, photoUri)
                    },
                    onSelectVoluntaryMood = viewModel::saveVoluntaryMood,
                    onSendMastiCard = { card -> viewModel.sendMastiCard(contactId, card) },
                    onSendRapidFirePoll = { poll -> viewModel.sendRapidFirePoll(contactId, poll) },
                    onVoteRapidFirePoll = viewModel::voteRapidFirePoll,
                    onSendSecretNote = { text -> viewModel.sendSecretNote(contactId, text) },
                    onRevealSecretNote = viewModel::revealSecretNote,
                    onResendCustomSticker = { src -> viewModel.resendCustomSticker(contactId, src) },
                    onBack = { navController.popBackStack() },
                    onSuppressAutoLock = viewModel::suppressAutoLockForSystemPicker,
                    onSaveDraft = { draft -> viewModel.saveDraftDebounced(contactId, draft) },
                    onSendText = { text, rId, rText, silent ->
                      viewModel.sendTextMessage(contactId, text, rId, rText, isSilent = silent)
                    },
                    onScheduleText = { text, whenMs, rId, rText ->
                      viewModel.scheduleTextMessage(contactId, text, whenMs, rId, rText)
                    },
                    onEditMessage = viewModel::editTextMessage,
                    onDeleteMessageForMe = viewModel::deleteMessageForMe,
                    onDeleteMessageForEveryone = viewModel::deleteMessageForEveryone,
                    onBatchDeleteMessagesForMe = viewModel::batchDeleteMessagesForMe,
                    onBatchDeleteMessages = viewModel::batchDeleteMessages,
                    onBatchStarMessages = viewModel::batchStarMessages,
                    onForwardMessages = viewModel::forwardMessages,
                    onSendDoodleBytes = { bytes -> viewModel.sendDoodleSticker(contactId, bytes) },
                    onAddBucketItem = { text -> viewModel.addBucketItem(contactId, text) },
                    onToggleBucketItem = { id -> viewModel.toggleBucketItem(contactId, id) },
                    onDeleteBucketItem = { id -> viewModel.deleteBucketItem(contactId, id) },
                    onToggleReaction = viewModel::toggleReaction,
                    onTogglePin = viewModel::togglePin,
                    onToggleStar = viewModel::toggleStar,
                    onToggleHidden = { hide -> viewModel.setContactHidden(contactId, hide) },
                    onSendSoundEmoji = { emoji -> viewModel.sendSoundEmoji(contactId, emoji) },
                    onReplaySoundEmoji = viewModel::playSoundEmoji,
                    onSendBuiltInSticker = { sticker -> viewModel.sendBuiltInSticker(contactId, sticker) },
                    onCreateCustomSticker = { uri, border, done ->
                      viewModel.createAndSendCustomSticker(contactId, uri, border, done)
                    },
                    onSendMedia = { uri, isVideo, viewOnce ->
                      viewModel.sendMediaUri(contactId, uri, isVideo, viewOnce)
                    },
                    onSendCameraPhoto = { bitmap, viewOnce ->
                      viewModel.sendCameraPhoto(contactId, bitmap, viewOnce)
                    },
                    onSendAudio = { uri, viewOnce ->
                      viewModel.sendAudioUri(contactId, uri, viewOnce)
                    },
                    onSendFile = { uri ->
                      viewModel.sendFileUri(contactId, uri)
                    },
                    onShredViewOnce = viewModel::shredViewOnceMessage,
                    onToggleVoiceRecord = { viewOnce -> viewModel.startOrStopVoiceRecording(contactId, viewOnce) },
                    onLockVoiceRecord = viewModel::lockVoiceRecording,
                    onPauseOrResumeVoiceRecord = viewModel::pauseOrResumeVoiceRecording,
                    onStopVoiceForPreview = { viewOnce -> viewModel.finishRecordingForPreview(contactId, viewOnce) },
                    onTogglePreviewPlay = viewModel::togglePreviewPlayback,
                    onSeekPreview = viewModel::seekPreview,
                    onSendVoicePreview = viewModel::sendVoicePreview,
                    onDiscardVoicePreview = viewModel::discardVoicePreview,
                    onCancelVoiceRecord = viewModel::cancelVoiceRecording,
                    onCycleVoiceSpeed = viewModel::cycleVoiceSpeed,
                    bubbleVoicePresetOverrides = bubbleVoicePresetOverrides,
                    onSelectPreviewVoicePreset = viewModel::setPreviewVoicePreset,
                    onCycleBubbleVoicePreset = viewModel::cycleBubbleVoicePreset,
                    onToggleVoicePlay = viewModel::toggleVoicePlayback,
                    onSeekVoiceMessage = viewModel::seekActiveVoicePlayback,
                    onUpdateTimer = { timer -> viewModel.updateContactTimer(contactId, timer) },
                    onUpdateTransport = { mode -> viewModel.updateContactTransport(contactId, mode) },
                    onSimulateIncoming = { viewModel.simulateIncomingMessage(contactId) },
                    onDeleteThread = {
                      viewModel.deleteContactAndThread(contactId)
                      navController.popBackStack()
                    },
                    onShowToast = showToast
                  )
                }

                composable(
                  route = VaultRoutes.CONTACT_PROFILE,
                  arguments = listOf(navArgument("contactId") { type = NavType.StringType }),
                  enterTransition = {
                    slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 4 } +
                      fadeIn(tween(190))
                  },
                  popExitTransition = {
                    slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { it / 4 } +
                      fadeOut(tween(160))
                  }
                ) { entry ->
                  val rawContactId = entry.arguments?.getString("contactId").orEmpty()
                  val contactId = rawContactId.trim().uppercase()
                  val initialContact = remember(contactId) { viewModel.getCachedContact(contactId) }
                  val contactFlow = remember(contactId) { viewModel.observeContact(contactId) }
                  val emittedContact by contactFlow.collectAsStateWithLifecycle(initialValue = initialContact)
                  val contact = emittedContact ?: initialContact
                  val initialProfileMessages = remember(contactId) {
                    if (isDecoySession) emptyList() else viewModel.getCachedMessages(contactId)
                  }
                  val allMessagesFlow = remember(contactId) { viewModel.observeMessages(contactId) }
                  val allMessages by allMessagesFlow.collectAsStateWithLifecycle(initialValue = initialProfileMessages)
                  val initialProfileTheme = remember(contactId) { viewModel.getCachedChatTheme(contactId) }
                  val chatThemeFlow = remember(contactId) { viewModel.observeChatTheme(contactId) }
                  val chatTheme by chatThemeFlow.collectAsStateWithLifecycle(initialValue = initialProfileTheme)

                  val shownProfileContact = if (isDecoySession) null else contact
                  val shownProfileMessages = if (isDecoySession) emptyList() else allMessages
                  val shownPeerP2pState = if (isDecoySession) {
                    com.example.data.transport.PeerP2pState.OFFLINE_STANDBY
                  } else {
                    peerP2pStates[contactId]
                      ?: com.example.data.transport.PeerP2pState.OFFLINE_STANDBY
                  }

                  ContactProfileScreen(
                    contact = shownProfileContact,
                    messages = shownProfileMessages,
                    chatTheme = chatTheme,
                    playingMessageId = playingMessageId,
                    connectionState = connectionState,
                    peerP2pState = shownPeerP2pState,
                    onConnectP2p = { viewModel.connectPeerP2p(contactId) },
                    loadDecryptedBitmap = viewModel::loadDecryptedThumbnail,
                    onBack = { navController.popBackStack() },
                    onUpdateAlias = { alias -> viewModel.updateContactAlias(contactId, alias) },
                    onOpenSafetyNumber = { if (contact != null) safetyNumberPeerId = contactId },
                    onSaveChatTheme = { cfg, shareBoth, photoUri ->
                      viewModel.saveChatTheme(contactId, cfg, shareBoth, photoUri)
                    },
                    onToggleAudioPlay = viewModel::toggleVoicePlayback,
                    onToggleStar = viewModel::toggleStar,
                    onUpdateVibration = { pattern -> viewModel.updateContactVibration(contactId, pattern) },
                    onSuppressAutoLock = viewModel::suppressAutoLockForSystemPicker,
                    onShowToast = showToast
                  )
                }
              }
            }
          }
          }
        }
      }
    }

    val verifiedPeer: VaultContact? = if (!effectiveLocked) {
      safetyNumberPeerId?.let { id -> contacts.firstOrNull { it.vaultId == id } }
    } else null
    if (verifiedPeer != null) {
      val safetyNumber = remember(settings.vaultId, verifiedPeer.vaultId) {
        viewModel.computeSafetyNumber(settings.vaultId, verifiedPeer.vaultId)
      }
      SafetyNumberDialog(
        contact = verifiedPeer,
        myVaultId = settings.vaultId,
        safetyNumber = safetyNumber,
        onToggleVerified = { verified -> viewModel.setContactVerified(verifiedPeer.vaultId, verified) },
        onCopied = { showToastMessage(snackbarHostState, scope, "Safety Number copied") },
        onDismiss = { safetyNumberPeerId = null }
      )
    }

    if (!effectiveLocked && showChatVaultPinPrompt) {
      ChatVaultPinDialog(
        isSetupMode = !settings.hasChatVaultPin,
        onDismiss = { showChatVaultPinPrompt = false },
        onSubmitPin = { pin, onFail ->
          if (!settings.hasChatVaultPin) {
            viewModel.setChatVaultPin(pin) { ok ->
              if (ok) {
                showChatVaultPinPrompt = false
                navController.navigate(VaultRoutes.CHAT_VAULT)
              } else onFail("Could not set Chat Vault PIN")
            }
          } else {
            viewModel.verifyChatVaultPin(pin) { ok ->
              if (ok) {
                showChatVaultPinPrompt = false
                navController.navigate(VaultRoutes.CHAT_VAULT)
              } else onFail("Incorrect Chat Vault PIN")
            }
          }
        }
      )
    }

    if (!effectiveLocked && updateDialogState !is AppUpdateDialogState.Hidden) {
      AppUpdateDialog(
        state = updateDialogState,
        onLater = viewModel::dismissUpdateDialog,
        onUpdateNow = viewModel::startUpdateDownload,
        onInstallReady = viewModel::triggerReadyUpdateInstall
      )
    }

    if (!effectiveLocked && !isDecoySession && !hasSeenWelcomeGuide) {
      WelcomeGuideDialog(
        onDismiss = viewModel::markWelcomeGuideSeen
      )
    }
  }
  }
}

private fun showToastMessage(
  snackbarHostState: SnackbarHostState,
  scope: kotlinx.coroutines.CoroutineScope,
  message: String
) {
  scope.launch { snackbarHostState.showSnackbar(message) }
}
