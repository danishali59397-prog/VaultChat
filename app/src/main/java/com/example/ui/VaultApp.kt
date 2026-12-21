package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.ui.components.ObsidianBackdrop
import com.example.ui.screens.ChatDetailScreen
import com.example.ui.screens.ChatVaultPinDialog
import com.example.ui.screens.ChatVaultScreen
import com.example.ui.screens.ContactsScreen
import com.example.ui.screens.InboxScreen
import com.example.ui.screens.LockScreen
import com.example.ui.screens.PrivacySettingsScreen
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VaultChatTheme
import com.example.ui.theme.VaultTheme
import kotlinx.coroutines.launch

object VaultRoutes {
  const val INBOX = "inbox"
  const val CONTACTS = "contacts"
  const val SETTINGS = "settings"
  const val CHAT_VAULT = "vault_hidden"
  const val CHAT_DETAIL = "chat/{contactId}"

  fun chatDetail(contactId: String): String = "chat/$contactId"
}

@Composable
fun VaultApp(viewModel: VaultViewModel) {
  val lockState by viewModel.lockState.collectAsStateWithLifecycle()
  val settings by viewModel.settings.collectAsStateWithLifecycle()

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
    val isRecordingVoice by viewModel.isRecordingVoice.collectAsStateWithLifecycle()
    val isVoiceLocked by viewModel.isVoiceLocked.collectAsStateWithLifecycle()
    val recordingWaveform by viewModel.recordingWaveform.collectAsStateWithLifecycle()
    val recordingElapsedSec by viewModel.recordingElapsedSec.collectAsStateWithLifecycle()
    val playingMessageId by viewModel.playingMessageId.collectAsStateWithLifecycle()
    val voiceSpeed by viewModel.voiceSpeed.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val navController = rememberNavController()
    var showChatVaultPinPrompt by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
      viewModel.toastEvents.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }

    LaunchedEffect(Unit) {
      viewModel.wipeUnlockedSignal.collect {
        navController.navigate(VaultRoutes.INBOX) { popUpTo(0) { inclusive = true } }
      }
    }

    if (lockState !is LockUiState.Unlocked) {
      LockScreen(
        state = lockState,
        vaultId = settings.vaultId,
        hasDuressPin = settings.hasDuressPin,
        onDigit = viewModel::onPinDigit,
        onBackspace = viewModel::onPinBackspace
      )
      return@VaultChatTheme
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute in setOf(
      VaultRoutes.INBOX,
      VaultRoutes.CONTACTS,
      VaultRoutes.SETTINGS
    )

    val showToast: (String) -> Unit = { message ->
      scope.launch { snackbarHostState.showSnackbar(message) }
    }

    ObsidianBackdrop(modifier = Modifier.fillMaxSize()) {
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
            Surface(
              color = palette.surface.copy(alpha = 0.94f),
              border = BorderStroke(0.5.dp, palette.glassBorder)
            ) {
              NavigationBar(
                containerColor = Color.Transparent,
                tonalElevation = 0.dp,
                windowInsets = WindowInsets.navigationBars
              ) {
                val itemColors = NavigationBarItemDefaults.colors(
                  selectedIconColor = palette.accent,
                  selectedTextColor = palette.accent,
                  indicatorColor = palette.accentContainer,
                  unselectedIconColor = TextTertiary,
                  unselectedTextColor = TextTertiary
                )

                NavigationBarItem(
                  selected = currentRoute == VaultRoutes.INBOX,
                  onClick = {
                    navController.navigate(VaultRoutes.INBOX) {
                      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                      launchSingleTop = true
                      restoreState = true
                    }
                  },
                  icon = {
                    Icon(
                      if (currentRoute == VaultRoutes.INBOX) Icons.Rounded.ChatBubble else Icons.Outlined.ChatBubbleOutline,
                      contentDescription = stringResource(R.string.nav_inbox)
                    )
                  },
                  label = { Text(stringResource(R.string.nav_inbox), style = MaterialTheme.typography.labelLarge) },
                  colors = itemColors,
                  modifier = Modifier.testTag("nav_inbox")
                )

                NavigationBarItem(
                  selected = currentRoute == VaultRoutes.CONTACTS,
                  onClick = {
                    navController.navigate(VaultRoutes.CONTACTS) {
                      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                      launchSingleTop = true
                      restoreState = true
                    }
                  },
                  icon = {
                    Icon(
                      if (currentRoute == VaultRoutes.CONTACTS) Icons.Rounded.Groups else Icons.Outlined.Groups,
                      contentDescription = stringResource(R.string.nav_contacts)
                    )
                  },
                  label = { Text(stringResource(R.string.nav_contacts), style = MaterialTheme.typography.labelLarge) },
                  colors = itemColors,
                  modifier = Modifier.testTag("nav_contacts")
                )

                NavigationBarItem(
                  selected = currentRoute == VaultRoutes.SETTINGS,
                  onClick = {
                    navController.navigate(VaultRoutes.SETTINGS) {
                      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                      launchSingleTop = true
                      restoreState = true
                    }
                  },
                  icon = {
                    Icon(
                      if (currentRoute == VaultRoutes.SETTINGS) Icons.Rounded.Shield else Icons.Outlined.Shield,
                      contentDescription = stringResource(R.string.nav_settings)
                    )
                  },
                  label = { Text(stringResource(R.string.nav_settings), style = MaterialTheme.typography.labelLarge) },
                  colors = itemColors,
                  modifier = Modifier.testTag("nav_settings")
                )
              }
            }
          }
        }
      ) { innerPadding ->
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
          NavHost(
            navController = navController,
            startDestination = VaultRoutes.INBOX,
            modifier = Modifier.fillMaxSize()
          ) {
            composable(VaultRoutes.INBOX) {
              InboxScreen(
                conversations = conversations,
                contacts = contacts,
                statuses = statusUpdates,
                defaultStatusPrivacyMode = settings.statusPrivacyMode,
                defaultStatusExcludedIds = settings.statusExcludedIds,
                defaultStatusIncludedIds = settings.statusIncludedIds,
                transportMode = settings.transportMode,
                onOpenChat = { contactId -> navController.navigate(VaultRoutes.chatDetail(contactId)) },
                onMoveToVault = { contactId -> viewModel.setContactHidden(contactId, true) },
                onTriggerChatVault = { showChatVaultPinPrompt = true },
                onPostStatus = viewModel::postStatusUpdate,
                onDeleteStatus = viewModel::deleteStatusUpdate,
                onOpenContacts = {
                  navController.navigate(VaultRoutes.CONTACTS) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                  }
                },
                onLockNow = viewModel::lockVaultNow,
                modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)
              )
            }

            composable(VaultRoutes.CHAT_VAULT) {
              ChatVaultScreen(
                hiddenConversations = hiddenConversations,
                onBack = { navController.popBackStack() },
                onOpenChat = { contactId -> navController.navigate(VaultRoutes.chatDetail(contactId)) },
                onUnhideChat = { contactId -> viewModel.setContactHidden(contactId, false) }
              )
            }

            composable(VaultRoutes.CONTACTS) {
              val myFingerprint = remember(settings.vaultId) {
                if (settings.vaultId.isNotBlank()) viewModel.computeFingerprint(settings.vaultId) else ""
              }
              ContactsScreen(
                myVaultId = settings.vaultId,
                myFingerprint = myFingerprint,
                contacts = contacts,
                onAddContact = viewModel::addContact,
                onToggleMutualAccepted = viewModel::setContactMutualAccepted,
                onDeleteContact = viewModel::deleteContactAndThread,
                onOpenChat = { contactId -> navController.navigate(VaultRoutes.chatDetail(contactId)) },
                onShowToast = showToast,
                isValidVaultId = viewModel::isValidVaultId,
                modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)
              )
            }

            composable(VaultRoutes.SETTINGS) {
              PrivacySettingsScreen(
                settings = settings,
                contacts = contacts,
                keystoreActive = remember(settings.vaultId) { viewModel.isKeystoreActive() },
                relayQueueCount = relayQueueCount,
                onSelectThemePreset = viewModel::setThemePreset,
                onSelectBubbleAccent = viewModel::setBubbleAccent,
                onSelectDefaultTimer = viewModel::setDefaultTimer,
                onSelectTransportMode = viewModel::setTransportMode,
                onUpdateStatusPrivacy = viewModel::setStatusPrivacyConfig,
                onToggleAutoLock = viewModel::setAutoLockOnBackground,
                onToggleSilentSoundEmojis = viewModel::setSilentSoundEmojis,
                onUpdateVaultPin = viewModel::updateVaultPin,
                onUpdateDuressPin = viewModel::updateDuressPin,
                onUpdateChatVaultPin = viewModel::setChatVaultPin,
                onClearDuressPin = viewModel::clearDuressPin,
                onFlushRelayQueue = viewModel::flushRelayQueue,
                onLockNow = viewModel::lockVaultNow,
                onPanicWipe = viewModel::executeManualPanicWipe,
                onShowToast = showToast,
                modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)
              )
            }

            composable(
              route = VaultRoutes.CHAT_DETAIL,
              arguments = listOf(navArgument("contactId") { type = NavType.StringType })
            ) { entry ->
              val contactId = entry.arguments?.getString("contactId").orEmpty()
              val contact by viewModel.observeContact(contactId)
                .collectAsStateWithLifecycle(initialValue = null)
              val messages by viewModel.observeMessages(contactId)
                .collectAsStateWithLifecycle(initialValue = emptyList())

              LaunchedEffect(contactId, messages.size) {
                viewModel.markThreadReadLocally(contactId)
              }

              ChatDetailScreen(
                contact = contact,
                messages = messages,
                isRecordingVoice = isRecordingVoice,
                isVoiceLocked = isVoiceLocked,
                recordingWaveform = recordingWaveform,
                recordingElapsedSec = recordingElapsedSec,
                playingMessageId = playingMessageId,
                voiceSpeed = voiceSpeed,
                silentSoundEmojis = settings.silentSoundEmojis,
                loadDecryptedBitmap = viewModel::loadDecryptedThumbnail,
                onBack = { navController.popBackStack() },
                onSuppressAutoLock = viewModel::suppressAutoLockForSystemPicker,
                onSaveDraft = { draft -> viewModel.saveDraftDebounced(contactId, draft) },
                onSendText = { text, rId, rText -> viewModel.sendTextMessage(contactId, text, rId, rText) },
                onScheduleText = { text, whenMs, rId, rText ->
                  viewModel.scheduleTextMessage(contactId, text, whenMs, rId, rText)
                },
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
                onShredViewOnce = viewModel::shredViewOnceMessage,
                onToggleVoiceRecord = { viewOnce -> viewModel.startOrStopVoiceRecording(contactId, viewOnce) },
                onLockVoiceRecord = viewModel::lockVoiceRecording,
                onCancelVoiceRecord = viewModel::cancelVoiceRecording,
                onCycleVoiceSpeed = viewModel::cycleVoiceSpeed,
                onToggleVoicePlay = viewModel::toggleVoicePlayback,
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
          }
        }
      }
    }

    if (showChatVaultPinPrompt) {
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
  }
}
