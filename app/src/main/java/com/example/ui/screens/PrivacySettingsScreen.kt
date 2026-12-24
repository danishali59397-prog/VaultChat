package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.PhonelinkLock
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import com.example.BuildConfig
import com.example.R
import com.example.core.media.rememberSafeMediaPicker
import com.example.core.perf.LocalDevicePerf
import com.example.core.security.ShakeSensitivity
import com.example.core.security.StealthNotificationHelper
import com.example.data.local.VaultSecuritySettings
import com.example.domain.model.AppDisguiseMode
import com.example.domain.model.AutoDestructTimer
import com.example.domain.model.AutoLockTimeout
import com.example.domain.model.ChatThemeConfig
import com.example.domain.model.StatusPrivacyMode
import com.example.domain.model.StealthNotificationConfig
import com.example.domain.model.StealthNotificationPreset
import com.example.domain.model.TransportMode
import com.example.domain.model.VaultContact
import com.example.ui.components.ChatWallpaperThemeDialog
import com.example.ui.components.ObsidianGlassCard
import com.example.ui.components.StatusPrivacyEditorDialog
import com.example.ui.components.VaultBadge
import com.example.ui.theme.BubbleAccentPreset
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
import com.example.ui.theme.VaultThemePreset

@Composable
fun PrivacySettingsScreen(
  settings: VaultSecuritySettings,
  contacts: List<VaultContact>,
  keystoreActive: Boolean,
  relayQueueCount: Int,
  canUseBiometrics: Boolean,
  onSelectThemePreset: (VaultThemePreset) -> Unit,
  onSelectBubbleAccent: (BubbleAccentPreset) -> Unit,
  globalChatTheme: ChatThemeConfig,
  onSaveGlobalChatTheme: (ChatThemeConfig, Uri?) -> Unit,
  onSuppressAutoLock: () -> Unit,
  onSelectDefaultTimer: (AutoDestructTimer, Boolean) -> Unit,
  onSelectTransportMode: (TransportMode) -> Unit,
  onUpdateStatusPrivacy: (StatusPrivacyMode, Set<String>, Set<String>) -> Unit,
  onToggleAppLock: (Boolean) -> Unit = {},
  onSaveTurnConfig: (String, String, String) -> Unit = { _, _, _ -> },
  onToggleAutoLock: (Boolean) -> Unit,
  onSelectAutoLockTimeout: (AutoLockTimeout) -> Unit,
  onToggleBiometric: (Boolean) -> Unit,
  onToggleShakeToPanic: (Boolean) -> Unit = {},
  onSelectShakeSensitivity: (ShakeSensitivity) -> Unit = {},
  onToggleSilentSoundEmojis: (Boolean) -> Unit,
  onUpdateVaultPin: (String, (Boolean) -> Unit) -> Unit,
  onUpdateDuressPin: (String, (Boolean) -> Unit) -> Unit,
  onUpdateChatVaultPin: (String, (Boolean) -> Unit) -> Unit,
  onClearDuressPin: () -> Unit,
  onSelectDisguiseMode: (AppDisguiseMode) -> Unit = {},
  onUpdateDecoyPin: (String, (Boolean) -> Unit) -> Unit = { _, _ -> },
  onClearDecoyPin: () -> Unit = {},
  onTogglePanicWipeEnabled: (Boolean) -> Unit = {},
  onUpdatePanicCode: (String, (Boolean) -> Unit) -> Unit = { _, _ -> },
  onClearPanicCode: () -> Unit = {},
  onSaveStealthNotifConfig: (StealthNotificationConfig) -> Unit = {},
  onPreviewStealthNotif: (StealthNotificationConfig) -> Unit = {},
  onOpenPersonalVault: () -> Unit = {},
  onOpenStorageData: () -> Unit = {},
  isCheckingUpdate: Boolean = false,
  onCheckForUpdates: () -> Unit = {},
  isDecoySession: Boolean = false,
  onFlushRelayQueue: () -> Unit,
  onLockNow: () -> Unit,
  onPanicWipe: () -> Unit,
  onShowToast: (String) -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = VaultTheme.palette
  val perf = LocalDevicePerf.current
  val context = LocalContext.current
  var showChangePinDialog by remember { mutableStateOf(false) }
  var showDuressPinDialog by remember { mutableStateOf(false) }
  var showChatVaultPinDialog by remember { mutableStateOf(false) }
  var showDecoyPinDialog by remember { mutableStateOf(false) }
  var showPanicCodeDialog by remember { mutableStateOf(false) }
  var showStatusPrivacyDialog by remember { mutableStateOf(false) }
  var showWipeConfirmDialog by remember { mutableStateOf(false) }
  var showChatCustomizationDialog by remember { mutableStateOf(false) }
  var activeInfoDialog by remember { mutableStateOf<Pair<String, String>?>(null) }
  var pendingGlobalWallpaperUri by remember { mutableStateOf<Uri?>(null) }
  var turnUrlDraft by remember(settings.turnUrl) { mutableStateOf(settings.turnUrl) }
  var turnUserDraft by remember(settings.turnUsername) { mutableStateOf(settings.turnUsername) }
  var turnCredDraft by remember(settings.turnCredential) { mutableStateOf(settings.turnCredential) }
  var pendingStealthPreviewConfig by remember { mutableStateOf<StealthNotificationConfig?>(null) }
  var stealthCustomDraft by remember(settings.stealthNotification.customText) {
    mutableStateOf(settings.stealthNotification.customText)
  }

  val notifPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    val pending = pendingStealthPreviewConfig
    pendingStealthPreviewConfig = null
    if (granted && pending != null) {
      onPreviewStealthNotif(pending)
    } else if (!granted) {
      onShowToast("Notification permission denied")
    }
  }

  val globalWallpaperPicker = rememberSafeMediaPicker(
    onUriSelected = { uri -> pendingGlobalWallpaperUri = uri },
    onFailure = onShowToast
  )

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("settings_list"),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    item(key = "title") {
      Text(
        text = stringResource(R.string.settings_title),
        style = MaterialTheme.typography.displaySmall,
        color = TextPrimary,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
      )
    }

    // Custom Theme Studio Card
    item(key = "theme_studio") {
      ObsidianGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        accentBorder = palette.accent.copy(alpha = 0.4f)
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Palette, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Appearance & Themes", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
          }
          Spacer(modifier = Modifier.height(10.dp))

          // Live Mini-Chat Preview
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = palette.voidBg,
            border = BorderStroke(0.75.dp, palette.glassBorder),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = palette.bubbleIncoming,
                border = BorderStroke(0.75.dp, palette.bubbleIncomingBorder)
              ) {
                Text(
                  "Encrypted preview · zero tracking",
                  style = MaterialTheme.typography.bodySmall,
                  color = TextPrimary,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
              }
              Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = palette.bubbleOutgoing,
                  border = BorderStroke(0.75.dp, palette.bubbleOutgoingBorder)
                ) {
                  Text(
                    "${settings.themePreset.label} · ${settings.bubbleAccent.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                  )
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(12.dp))

          // 2x2 Theme Presets
          val rows = VaultThemePreset.entries.chunked(2)
          rows.forEachIndexed { rIdx, pair ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              pair.forEach { preset ->
                val selected = settings.themePreset == preset
                Surface(
                  onClick = { onSelectThemePreset(preset) },
                  shape = RoundedCornerShape(12.dp),
                  color = if (selected) palette.accent.copy(alpha = 0.16f) else palette.voidBg.copy(alpha = 0.55f),
                  border = BorderStroke(1.dp, if (selected) palette.accent else palette.glassBorder),
                  modifier = Modifier
                    .weight(1f)
                    .testTag("theme_preset_${preset.id}")
                ) {
                  Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text(
                      preset.label,
                      style = MaterialTheme.typography.titleSmall,
                      color = if (selected) palette.accent else TextPrimary
                    )
                    Text(
                      preset.description,
                      style = MaterialTheme.typography.labelSmall,
                      color = TextTertiary,
                      maxLines = 1
                    )
                  }
                }
              }
              if (pair.size == 1) {
                Spacer(modifier = Modifier.weight(1f))
              }
            }
            if (rIdx < rows.lastIndex) Spacer(modifier = Modifier.height(8.dp))
          }

          Spacer(modifier = Modifier.height(12.dp))
          Text("Bubble Accent Color", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
          Spacer(modifier = Modifier.height(8.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            BubbleAccentPreset.entries.forEach { accent ->
              val selected = settings.bubbleAccent == accent
              Box(
                modifier = Modifier
                  .size(40.dp)
                  .clip(CircleShape)
                  .background(accent.color)
                  .border(
                    width = if (selected) 3.dp else 1.dp,
                    color = if (selected) TextPrimary else Color.Transparent,
                    shape = CircleShape
                  )
                  .clickable { onSelectBubbleAccent(accent) }
                  .testTag("accent_${accent.id}")
              )
            }
          }

          Spacer(modifier = Modifier.height(14.dp))
          SettingsActionRow(
            icon = Icons.Rounded.Palette,
            title = "Appearance & Chat Theme",
            subtitle = if (globalChatTheme.wallpaper == com.example.domain.model.ChatWallpaperPreset.GALLERY_PHOTO) {
              "Custom Photo (${(globalChatTheme.galleryDimAlpha * 100).toInt()}% dim) · ${globalChatTheme.bubbleStyle.label}"
            } else {
              "${globalChatTheme.wallpaper.label} · ${globalChatTheme.bubbleStyle.label} bubbles"
            },
            tint = Color(globalChatTheme.bubbleAccentHex),
            onClick = { showChatCustomizationDialog = true },
            modifier = Modifier.testTag("settings_chat_customization_row")
          )
        }
      }
    }

    // App Disguise & Stealth Suite (Hidden when unlocked via Decoy PIN)
    if (!isDecoySession) {
      item(key = "app_disguise_stealth") {
        ObsidianGlassCard(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(20.dp),
          accentBorder = VaultEmerald.copy(alpha = 0.35f)
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Rounded.Calculate, contentDescription = null, tint = VaultEmerald, modifier = Modifier.size(20.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("App Disguise & Stealth Icons", style = MaterialTheme.typography.titleMedium, color = TextPrimary, modifier = Modifier.weight(1f))
              InfoHintButton(
                title = "App Disguise & Stealth Icons",
                message = "Turns VaultChat's app icon and lock screen into a working Calculator, Clock, or Notes app so no one knows you use a private messenger.",
                tag = "info_app_disguise",
                onShow = { t, m -> activeInfoDialog = t to m }
              )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              "Choose a matching launcher icon & functional disguise screen (Calculator, Clock, or Notes). Launcher refresh may take ~1s.",
              style = MaterialTheme.typography.bodySmall,
              color = TextTertiary
            )
            Spacer(modifier = Modifier.height(10.dp))

            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (settings.disguiseMode != AppDisguiseMode.VAULTCHAT) {
                VaultEmerald.copy(alpha = 0.12f)
              } else {
                palette.voidBg.copy(alpha = 0.45f)
              },
              border = BorderStroke(
                width = 1.dp,
                color = if (settings.disguiseMode != AppDisguiseMode.VAULTCHAT) {
                  VaultEmerald.copy(alpha = 0.6f)
                } else {
                  palette.glassBorder
                }
              ),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("disguise_active_status_card")
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                  Text(
                    text = if (settings.disguiseMode == AppDisguiseMode.VAULTCHAT) {
                      "Disguise Off · Showing VaultChat"
                    } else {
                      "Active Disguise: ${settings.disguiseMode.launcherLabel}"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = if (settings.disguiseMode != AppDisguiseMode.VAULTCHAT) VaultEmerald else TextPrimary
                  )
                  Text(
                    text = if (settings.disguiseMode == AppDisguiseMode.VAULTCHAT) {
                      "Select Calculator, Notes, or Clock below to hide the app icon and lock screen."
                    } else {
                      "Launcher icon and lock screen are synced to ${settings.disguiseMode.launcherLabel}."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextTertiary
                  )
                }
                if (settings.disguiseMode != AppDisguiseMode.VAULTCHAT) {
                  Surface(
                    shape = CircleShape,
                    color = VaultEmerald.copy(alpha = 0.2f),
                    border = BorderStroke(0.75.dp, VaultEmerald.copy(alpha = 0.65f))
                  ) {
                    Text(
                      text = "ON",
                      style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold
                      ),
                      color = VaultEmerald,
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                  }
                }
              }
            }
            Spacer(modifier = Modifier.height(10.dp))

            val aliasRows = AppDisguiseMode.entries.chunked(2)
            aliasRows.forEachIndexed { idx, pair ->
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { mode ->
                  val selected = settings.disguiseMode == mode
                  Surface(
                    onClick = { onSelectDisguiseMode(mode) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) VaultEmerald.copy(alpha = 0.16f) else palette.voidBg.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, if (selected) VaultEmerald else palette.glassBorder),
                    modifier = Modifier.weight(1f).testTag("disguise_mode_${mode.id}")
                  ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                      Text(
                        mode.launcherLabel,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (selected) VaultEmerald else TextPrimary
                      )
                      Text(
                        mode.description,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextTertiary,
                        maxLines = 1
                      )
                    }
                  }
                }
              }
              if (idx == 0) Spacer(modifier = Modifier.height(8.dp))
            }

            Spacer(modifier = Modifier.height(10.dp))
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = palette.voidBg.copy(alpha = 0.55f),
              border = BorderStroke(1.dp, VaultEmerald.copy(alpha = 0.3f)),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text(
                  text = "Unlock hint · ${settings.disguiseMode.launcherLabel} (shown only here)",
                  style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                  color = VaultEmerald
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = settings.disguiseMode.unlockHint,
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary
                )
              }
            }

            Spacer(modifier = Modifier.height(8.dp))
            SettingsActionRow(
              icon = Icons.Rounded.EnhancedEncryption,
              title = "Personal Vault (Hidden Media & Notes)",
              subtitle = "AES-256-GCM photos, videos, private notes & safe links",
              tint = VaultEmerald,
              onClick = onOpenPersonalVault,
              modifier = Modifier.testTag("open_personal_vault_row")
            )

            Spacer(modifier = Modifier.height(6.dp))
            SettingsActionRow(
              icon = Icons.Rounded.Key,
              title = "Decoy PIN (Fake Empty Vault)",
              subtitle = if (settings.hasDecoyPin) "Armed — opens empty decoy session without deleting data" else "Optional separate code that shows an empty vault",
              tint = if (settings.hasDecoyPin) VaultAmber else TextSecondary,
              onClick = { showDecoyPinDialog = true },
              onInfoClick = {
                activeInfoDialog = "Decoy PIN (Fake PIN)" to "If you enter this separate PIN, VaultChat opens an empty fake chat screen without deleting any of your real chats."
              },
              modifier = Modifier.testTag("decoy_pin_row")
            )

            Spacer(modifier = Modifier.height(10.dp))
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 4.dp)) {
                Text("5-Tap Emergency Panic Wipe", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text("Tap lock screen header 5× fast to shred vault & rotate keys", style = MaterialTheme.typography.bodySmall, color = TextTertiary)
              }
              InfoHintButton(
                title = "5-Tap Emergency Panic Wipe",
                message = "When ON, tapping the lock screen title 5 times quickly erases all chats and media on this phone right away.",
                tag = "info_panic_wipe",
                onShow = { t, m -> activeInfoDialog = t to m }
              )
              Switch(
                checked = settings.panicWipeEnabled,
                onCheckedChange = onTogglePanicWipeEnabled,
                colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = VaultCrimson),
                modifier = Modifier.testTag("panic_wipe_toggle_switch")
              )
            }

            Spacer(modifier = Modifier.height(6.dp))
            SettingsActionRow(
              icon = Icons.Rounded.WarningAmber,
              title = "Custom Panic Code (Calculator/Lock)",
              subtitle = if (settings.hasPanicCode) "Armed — wipes immediately when entered" else "Optional 4–8 digit emergency shred code",
              tint = if (settings.hasPanicCode) VaultCrimson else TextSecondary,
              onClick = { showPanicCodeDialog = true },
              onInfoClick = {
                activeInfoDialog = "Custom Panic Code" to "Typing this secret emergency code on your Calculator or Lock screen instantly deletes all local VaultChat data."
              },
              modifier = Modifier.testTag("panic_code_row")
            )

            Spacer(modifier = Modifier.height(12.dp))
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Row(modifier = Modifier.weight(1f).padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.NotificationsOff, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                  Text("Stealth Disguise Notifications", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                  Text("Hide app name, sender, and previews behind neutral text", style = MaterialTheme.typography.bodySmall, color = TextTertiary)
                }
              }
              InfoHintButton(
                title = "Stealth Disguise Notifications",
                message = "When ON, new message alerts show a boring neutral message instead of sender names or chat text.",
                tag = "info_stealth_notifications",
                onShow = { t, m -> activeInfoDialog = t to m }
              )
              Switch(
                checked = settings.stealthNotification.enabled,
                onCheckedChange = { enabled ->
                  onSaveStealthNotifConfig(settings.stealthNotification.copy(enabled = enabled))
                },
                colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = palette.accent),
                modifier = Modifier.testTag("stealth_notif_switch")
              )
            }

            if (settings.stealthNotification.enabled) {
              Spacer(modifier = Modifier.height(8.dp))
              val presets = StealthNotificationPreset.entries.chunked(2)
              presets.forEachIndexed { pIdx, pair ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  pair.forEach { preset ->
                    val selected = settings.stealthNotification.preset == preset
                    Surface(
                      onClick = {
                        onSaveStealthNotifConfig(settings.stealthNotification.copy(preset = preset))
                      },
                      shape = RoundedCornerShape(10.dp),
                      color = if (selected) palette.accent.copy(alpha = 0.16f) else palette.voidBg.copy(alpha = 0.5f),
                      border = BorderStroke(1.dp, if (selected) palette.accent else palette.glassBorder),
                      modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                      Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text(
                          preset.text,
                          style = MaterialTheme.typography.labelSmall,
                          color = if (selected) palette.accent else TextSecondary,
                          maxLines = 1
                        )
                      }
                    }
                  }
                }
                if (pIdx == 0) Spacer(modifier = Modifier.height(6.dp))
              }
              if (settings.stealthNotification.preset == StealthNotificationPreset.CUSTOM) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                  value = stealthCustomDraft,
                  onValueChange = { next ->
                    stealthCustomDraft = next.take(64)
                    onSaveStealthNotifConfig(settings.stealthNotification.copy(customText = stealthCustomDraft))
                  },
                  label = { Text("Neutral notification text") },
                  singleLine = true,
                  colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = palette.glassBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                  ),
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier.fillMaxWidth()
                )
              }
              Spacer(modifier = Modifier.height(8.dp))
              TextButton(
                onClick = {
                  val cfg = settings.stealthNotification
                  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !StealthNotificationHelper.hasNotificationPermission(context)
                  ) {
                    pendingStealthPreviewConfig = cfg
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                  } else {
                    onPreviewStealthNotif(cfg)
                  }
                },
                modifier = Modifier.testTag("preview_stealth_notif_button")
              ) {
                Text("Preview Disguise Notification", color = palette.accent)
              }
            }
          }
        }
      }
    }

    // Active Identity & Keystore status
    item(key = "identity_card") {
      ObsidianGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        accentBorder = palette.accent.copy(alpha = 0.35f)
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Text(stringResource(R.string.settings_identity_section), style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            VaultBadge(label = if (keystoreActive) "KEYSTORE ON" else "PENDING", tint = if (keystoreActive) VaultEmerald else VaultAmber)
          }
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = "${stringResource(R.string.settings_active_vault_id)}: ${settings.vaultId}",
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
            color = palette.accent
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(stringResource(R.string.settings_keystore_status), style = MaterialTheme.typography.bodySmall, color = TextTertiary)
          Spacer(modifier = Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VaultBadge(
              label = if (perf.isLowRamDevice) "LOW-RAM OPTIMIZED" else "STANDARD ENGINE",
              tint = if (perf.isLowRamDevice) VaultEmerald else palette.accent
            )
          }
        }
      }
    }

    // Hardening Matrix
    item(key = "hardening") {
      ObsidianGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
          Text(stringResource(R.string.settings_hardening_section), style = MaterialTheme.typography.titleMedium, color = TextPrimary)
          Spacer(modifier = Modifier.height(12.dp))
          HardeningRow(
            icon = Icons.Rounded.PhonelinkLock,
            title = stringResource(R.string.settings_flag_secure_title),
            subtitle = stringResource(R.string.settings_flag_secure_desc),
            badge = "PAUSED",
            badgeTint = VaultAmber,
            onInfoClick = {
              activeInfoDialog = "Screenshot Protection" to "Blocks screenshots and hides your chats in the recent-apps preview when active. Currently paused for easier testing."
            }
          )
          Spacer(modifier = Modifier.height(12.dp))
          HardeningRow(Icons.Rounded.CloudOff, stringResource(R.string.settings_backup_title), stringResource(R.string.settings_backup_desc), "LOCKED", VaultEmerald)
          Spacer(modifier = Modifier.height(12.dp))
          HardeningRow(Icons.Rounded.VisibilityOff, stringResource(R.string.settings_metadata_title), stringResource(R.string.settings_metadata_desc), "ZERO", palette.accent)
          Spacer(modifier = Modifier.height(12.dp))
          HardeningRow(Icons.Rounded.Key, stringResource(R.string.settings_encryption_title), stringResource(R.string.settings_encryption_desc), "AES-256", palette.accent)
        }
      }
    }

    // Auto-Destruct Timer Default
    item(key = "auto_destruct") {
      ObsidianGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Timer, contentDescription = null, tint = VaultAmber, modifier = Modifier.size(19.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.settings_timers_section), style = MaterialTheme.typography.titleMedium, color = TextPrimary, modifier = Modifier.weight(1f))
            InfoHintButton(
              title = "Disappearing Messages",
              message = "Automatically deletes new messages after the time you pick so old chats do not stay on either phone.",
              tag = "info_disappearing_messages",
              onShow = { t, m -> activeInfoDialog = t to m }
            )
          }
          Spacer(modifier = Modifier.height(4.dp))
          Text(stringResource(R.string.settings_timers_desc), style = MaterialTheme.typography.bodySmall, color = TextTertiary)
          Spacer(modifier = Modifier.height(12.dp))
          var pendingConfirmTimer by remember { mutableStateOf<AutoDestructTimer?>(null) }
          var showResetExistingOffDialog by remember { mutableStateOf(false) }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AutoDestructTimer.quickChoices.forEach { timer ->
              val selected = settings.defaultTimer == timer
              Surface(
                onClick = {
                  if (timer == AutoDestructTimer.OFF) {
                    showResetExistingOffDialog = true
                  } else if (settings.defaultTimer == timer) {
                    onSelectDefaultTimer(timer, false)
                  } else {
                    pendingConfirmTimer = timer
                  }
                },
                shape = RoundedCornerShape(12.dp),
                color = if (selected) palette.accent.copy(alpha = 0.18f) else palette.voidBg.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, if (selected) palette.accent else palette.glassBorder),
                modifier = Modifier.weight(1f).height(48.dp).testTag("timer_chip_${timer.name.lowercase()}")
              ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                  Text(
                    timer.shortLabel,
                    maxLines = 1,
                    style = MaterialTheme.typography.labelMedium.copy(
                      fontFamily = JetBrainsMonoFamily,
                      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (selected) palette.accent else TextSecondary
                  )
                }
              }
            }
          }
          if (showResetExistingOffDialog) {
            AlertDialog(
              onDismissRequest = { showResetExistingOffDialog = false },
              containerColor = palette.surfaceElevated,
              title = { Text("Keep messages forever?", color = TextPrimary) },
              text = {
                Text(
                  "Default auto-destruct is Off for new chats. Would you also like to turn Off disappearing timers for all existing chats and clear active countdowns?",
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary
                )
              },
              confirmButton = {
                TextButton(
                  onClick = {
                    showResetExistingOffDialog = false
                    onSelectDefaultTimer(AutoDestructTimer.OFF, true)
                  },
                  modifier = Modifier.testTag("timer_off_all_chats_confirm")
                ) { Text("Turn Off for All Chats", color = VaultEmerald) }
              },
              dismissButton = {
                TextButton(
                  onClick = {
                    showResetExistingOffDialog = false
                    onSelectDefaultTimer(AutoDestructTimer.OFF, false)
                  },
                  modifier = Modifier.testTag("timer_off_new_only_button")
                ) { Text("New Chats Only", color = TextSecondary) }
              }
            )
          }
          pendingConfirmTimer?.let { chosen ->
            AlertDialog(
              onDismissRequest = { pendingConfirmTimer = null },
              containerColor = palette.surfaceElevated,
              title = { Text("Enable ${chosen.label} auto-delete?", color = TextPrimary) },
              text = {
                Text(
                  "New chats will automatically delete messages ${chosen.label} after sending. You can switch back to Off · Keep Forever anytime.",
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary
                )
              },
              confirmButton = {
                TextButton(onClick = {
                  pendingConfirmTimer = null
                  onSelectDefaultTimer(chosen, false)
                }) { Text("Enable", color = VaultAmber) }
              },
              dismissButton = {
                TextButton(onClick = { pendingConfirmTimer = null }) { Text("Keep Off", color = TextSecondary) }
              }
            )
          }
        }
      }
    }

    // Hybrid Transport Layer
    item(key = "transport") {
      ObsidianGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Router, contentDescription = null, tint = palette.accent, modifier = Modifier.size(19.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.settings_transport_section), style = MaterialTheme.typography.titleMedium, color = TextPrimary)
          }
          Spacer(modifier = Modifier.height(12.dp))
          TransportOptionCard(
            stringResource(R.string.settings_transport_p2p),
            stringResource(R.string.settings_transport_p2p_desc),
            settings.transportMode == TransportMode.DIRECT_P2P,
            palette.accent,
            { onSelectTransportMode(TransportMode.DIRECT_P2P) },
            Modifier.testTag("transport_p2p_option")
          )
          Spacer(modifier = Modifier.height(8.dp))
          TransportOptionCard(
            stringResource(R.string.settings_transport_relay),
            stringResource(R.string.settings_transport_relay_desc),
            settings.transportMode == TransportMode.BLIND_RELAY,
            VaultSlateBlue,
            { onSelectTransportMode(TransportMode.BLIND_RELAY) },
            Modifier.testTag("transport_relay_option")
          )
          Spacer(modifier = Modifier.height(12.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Text(
              stringResource(R.string.settings_relay_queue, relayQueueCount),
              style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
              color = TextSecondary
            )
            TextButton(onClick = onFlushRelayQueue, modifier = Modifier.testTag("flush_relay_button")) {
              Text(stringResource(R.string.settings_flush_relay), color = palette.accent, style = MaterialTheme.typography.labelLarge)
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = palette.voidBg.copy(alpha = 0.55f),
            border = BorderStroke(0.75.dp, palette.glassBorder),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Text(
                  "TURN Relay Fallback (Cross-Carrier)",
                  style = MaterialTheme.typography.titleSmall,
                  color = TextPrimary
                )
                VaultBadge(
                  label = if (settings.turnUrl.isNotBlank()) "TURN ON" else "STUN ONLY",
                  tint = if (settings.turnUrl.isNotBlank()) VaultEmerald else TextTertiary
                )
              }
              Text(
                "Optional relay for Jazz/Zong or separate Wi-Fi NATs. All packets stay ECDH + AES-256-GCM encrypted.",
                style = MaterialTheme.typography.bodySmall,
                color = TextTertiary
              )
              val turnFieldColors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = palette.accent,
                unfocusedBorderColor = palette.glassBorder,
                focusedLabelColor = palette.accent,
                unfocusedLabelColor = TextTertiary,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                cursorColor = palette.accent
              )
              OutlinedTextField(
                value = turnUrlDraft,
                onValueChange = { turnUrlDraft = it },
                label = { Text("TURN URL (turn:host:3478)") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                colors = turnFieldColors,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().testTag("turn_url_input")
              )
              OutlinedTextField(
                value = turnUserDraft,
                onValueChange = { turnUserDraft = it },
                label = { Text("TURN Username") },
                singleLine = true,
                colors = turnFieldColors,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().testTag("turn_username_input")
              )
              OutlinedTextField(
                value = turnCredDraft,
                onValueChange = { turnCredDraft = it },
                label = { Text("TURN Credential") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                colors = turnFieldColors,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().testTag("turn_credential_input")
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Button(
                  onClick = { onSaveTurnConfig(turnUrlDraft, turnUserDraft, turnCredDraft) },
                  colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent.copy(alpha = 0.16f),
                    contentColor = palette.accent
                  ),
                  border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.45f)),
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier.weight(1f).height(48.dp).testTag("turn_save_button")
                ) {
                  Text("Save TURN", style = MaterialTheme.typography.labelLarge)
                }
                if (turnUrlDraft.isNotBlank() || settings.turnUrl.isNotBlank()) {
                  TextButton(
                    onClick = {
                      turnUrlDraft = ""
                      turnUserDraft = ""
                      turnCredDraft = ""
                      onSaveTurnConfig("", "", "")
                    },
                    modifier = Modifier.height(48.dp).testTag("turn_clear_button")
                  ) {
                    Text("Clear", color = TextSecondary)
                  }
                }
              }
            }
          }
        }
      }
    }

    // Vault Access & Duress PIN
    item(key = "access_duress") {
      ObsidianGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
          Text(stringResource(R.string.settings_security_section), style = MaterialTheme.typography.titleMedium, color = TextPrimary)
          Spacer(modifier = Modifier.height(10.dp))

          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 4.dp)) {
              Text("App Lock (PIN / Biometric)", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
              Text("Lock VaultChat on launch & when returning from background", style = MaterialTheme.typography.bodySmall, color = TextTertiary)
            }
            InfoHintButton(
              title = "App Lock",
              message = "When ON, VaultChat asks for your PIN or fingerprint every time you open the app.",
              tag = "info_app_lock",
              onShow = { t, m -> activeInfoDialog = t to m }
            )
            Switch(
              checked = settings.appLockEnabled,
              onCheckedChange = onToggleAppLock,
              colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = palette.accent),
              modifier = Modifier.testTag("app_lock_enabled_switch")
            )
          }

          if (settings.appLockEnabled) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 4.dp)) {
                Text(stringResource(R.string.settings_auto_lock_title), style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text(stringResource(R.string.settings_auto_lock_desc), style = MaterialTheme.typography.bodySmall, color = TextTertiary)
              }
              InfoHintButton(
                title = "Auto-Lock in Background",
                message = "When ON, the app locks automatically after you switch away or turn off your screen.",
                tag = "info_auto_lock",
                onShow = { t, m -> activeInfoDialog = t to m }
              )
              Switch(
                checked = settings.autoLockOnBackground,
                onCheckedChange = onToggleAutoLock,
                colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = palette.accent),
                modifier = Modifier.testTag("auto_lock_switch")
              )
            }
          }

          if (settings.appLockEnabled && settings.autoLockOnBackground) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text = "Auto-Lock Timeout",
              style = MaterialTheme.typography.labelMedium,
              color = TextSecondary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              AutoLockTimeout.entries.forEach { timeout ->
                val selected = settings.autoLockTimeout == timeout
                Surface(
                  onClick = { onSelectAutoLockTimeout(timeout) },
                  shape = RoundedCornerShape(10.dp),
                  color = if (selected) palette.accent.copy(alpha = 0.18f) else palette.voidBg.copy(alpha = 0.5f),
                  border = BorderStroke(1.dp, if (selected) palette.accent else palette.glassBorder),
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("auto_lock_timeout_${timeout.name.lowercase()}")
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Text(
                      text = timeout.shortLabel,
                      maxLines = 1,
                      style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                      ),
                      color = if (selected) palette.accent else TextSecondary
                    )
                  }
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(10.dp))

          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Row(
              modifier = Modifier.weight(1f).padding(end = 4.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(
                imageVector = Icons.Rounded.Fingerprint,
                contentDescription = null,
                tint = if (canUseBiometrics) palette.accent else TextTertiary,
                modifier = Modifier.size(20.dp)
              )
              Spacer(modifier = Modifier.width(10.dp))
              Column {
                Text(
                  text = "Biometric Unlock",
                  style = MaterialTheme.typography.titleSmall,
                  color = if (canUseBiometrics) TextPrimary else TextSecondary
                )
                Text(
                  text = if (canUseBiometrics) {
                    "Unlock VaultChat with Fingerprint or Face"
                  } else {
                    "No enrolled biometric hardware detected"
                  },
                  style = MaterialTheme.typography.bodySmall,
                  color = TextTertiary
                )
              }
            }
            InfoHintButton(
              title = "Biometric Unlock",
              message = "When ON, you can unlock VaultChat faster using your fingerprint or face instead of typing your PIN.",
              tag = "info_biometric_unlock",
              onShow = { t, m -> activeInfoDialog = t to m }
            )
            Switch(
              checked = settings.biometricEnabled && canUseBiometrics,
              enabled = canUseBiometrics,
              onCheckedChange = onToggleBiometric,
              colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = palette.accent),
              modifier = Modifier.testTag("biometric_unlock_switch")
            )
          }

          Spacer(modifier = Modifier.height(6.dp))

          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 4.dp)) {
              Text(
                text = "Shake-to-Panic Lock",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary
              )
              Text(
                text = "Firmly shake phone to instantly clear caches, stop audio & lock VaultChat",
                style = MaterialTheme.typography.bodySmall,
                color = TextTertiary
              )
            }
            InfoHintButton(
              title = "Shake to Close",
              message = "When ON, shaking your phone quickly locks and closes VaultChat right away — even if someone walks up behind you.",
              tag = "info_shake_lock",
              onShow = { t, m -> activeInfoDialog = t to m }
            )
            Switch(
              checked = settings.shakeToPanicEnabled,
              onCheckedChange = onToggleShakeToPanic,
              colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = VaultCrimson),
              modifier = Modifier.testTag("shake_to_panic_switch")
            )
          }

          if (settings.shakeToPanicEnabled) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "Shake Sensitivity",
              style = MaterialTheme.typography.labelMedium,
              color = TextSecondary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              ShakeSensitivity.entries.forEach { level ->
                val selected = settings.shakeSensitivity == level
                Surface(
                  onClick = { onSelectShakeSensitivity(level) },
                  shape = RoundedCornerShape(14.dp),
                  color = if (selected) VaultCrimson.copy(alpha = 0.2f) else palette.voidBg.copy(alpha = 0.5f),
                  border = BorderStroke(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) VaultCrimson else palette.glassBorder
                  ),
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("shake_sensitivity_${level.id}")
                ) {
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)
                  ) {
                    Text(
                      text = level.label,
                      style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                      ),
                      color = if (selected) TextPrimary else TextSecondary
                    )
                  }
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(6.dp))

          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 4.dp)) {
              Text(stringResource(R.string.settings_silent_emoji_title), style = MaterialTheme.typography.titleSmall, color = TextPrimary)
              Text(stringResource(R.string.settings_silent_emoji_desc), style = MaterialTheme.typography.bodySmall, color = TextTertiary)
            }
            InfoHintButton(
              title = "Silent Sound Emojis",
              message = "When ON, sound emojis play silently without making audio around you.",
              tag = "info_silent_sound_emojis",
              onShow = { t, m -> activeInfoDialog = t to m }
            )
            Switch(
              checked = settings.silentSoundEmojis,
              onCheckedChange = onToggleSilentSoundEmojis,
              colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = palette.accent),
              modifier = Modifier.testTag("silent_sound_emoji_switch")
            )
          }

          Spacer(modifier = Modifier.height(8.dp))

          SettingsActionRow(
            Icons.Rounded.Shield,
            "Status Privacy",
            "${settings.statusPrivacyMode.label} · Per-status AES-256-GCM · 24h TTL",
            VaultEmerald,
            { showStatusPrivacyDialog = true },
            Modifier.testTag("status_privacy_row"),
            onInfoClick = {
              activeInfoDialog = "Status Privacy" to "Controls which friends are allowed to see your encrypted 24-hour status updates."
            }
          )
          Spacer(modifier = Modifier.height(6.dp))
          SettingsActionRow(
            Icons.Rounded.Lock,
            "Chat Vault PIN (Hidden Chats)",
            if (settings.hasChatVaultPin) "Armed · long-press VaultChat header to enter" else "Set separate PIN for hidden chats",
            palette.accent,
            { showChatVaultPinDialog = true },
            Modifier.testTag("chat_vault_pin_row"),
            onInfoClick = {
              activeInfoDialog = "Chat Vault PIN" to "Sets a separate PIN to unlock chats you have hidden. Long-press the VaultChat title to open them."
            }
          )
          Spacer(modifier = Modifier.height(6.dp))
          SettingsActionRow(
            Icons.Rounded.Password,
            stringResource(R.string.settings_change_pin),
            "Salted PBKDF2-HMAC-SHA256 hash",
            palette.accent,
            { showChangePinDialog = true },
            Modifier.testTag("change_pin_row")
          )
          Spacer(modifier = Modifier.height(6.dp))
          SettingsActionRow(
            Icons.Rounded.WarningAmber,
            stringResource(R.string.settings_duress_pin),
            if (settings.hasDuressPin) stringResource(R.string.settings_duress_set) else stringResource(R.string.settings_duress_unset),
            if (settings.hasDuressPin) VaultAmber else TextSecondary,
            { showDuressPinDialog = true },
            Modifier.testTag("duress_pin_row"),
            onInfoClick = {
              activeInfoDialog = "Duress PIN" to "A special emergency PIN that permanently wipes your local chats if you are forced to unlock the app."
            }
          )
          Spacer(modifier = Modifier.height(6.dp))
          SettingsActionRow(
            Icons.Rounded.Lock,
            stringResource(R.string.settings_lock_now),
            "Clears in-memory decrypted caches immediately",
            TextPrimary,
            onLockNow,
            Modifier.testTag("lock_now_row")
          )
          Spacer(modifier = Modifier.height(6.dp))
          SettingsActionRow(
            Icons.Rounded.Storage,
            "Storage & Data",
            "Per-chat MB usage, Data Saver & encrypted .vault backup",
            VaultEmerald,
            onOpenStorageData,
            Modifier.testTag("storage_data_row")
          )
        }
      }
    }

    // Emergency Panic Wipe
    item(key = "panic_wipe") {
      Button(
        onClick = { showWipeConfirmDialog = true },
        colors = ButtonDefaults.buttonColors(containerColor = VaultCrimson.copy(alpha = 0.16f), contentColor = VaultCrimson),
        border = BorderStroke(1.dp, VaultCrimson.copy(alpha = 0.55f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("panic_wipe_button")
      ) {
        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(stringResource(R.string.settings_panic_wipe), style = MaterialTheme.typography.labelLarge)
      }
    }

    // Updates & Version Footer
    item(key = "app_updates_footer") {
      Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        SettingsActionRow(
          icon = Icons.Rounded.SystemUpdate,
          title = if (isCheckingUpdate) "Checking for Updates…" else "Check for Updates",
          subtitle = "Download and install newer VaultChat builds directly",
          tint = palette.accent,
          onClick = { if (!isCheckingUpdate) onCheckForUpdates() },
          modifier = Modifier.testTag("check_updates_row")
        )
        Text(
          text = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
          style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
          color = TextTertiary,
          textAlign = TextAlign.Center,
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 4.dp)
            .testTag("app_version_text")
        )
      }
    }
  }

  if (showChangePinDialog) {
    PinEntryDialog(
      title = stringResource(R.string.settings_pin_dialog_title),
      description = stringResource(R.string.settings_pin_dialog_desc),
      confirmLabel = stringResource(R.string.settings_save),
      errorMismatch = stringResource(R.string.settings_pin_error_duress_match),
      onDismiss = { showChangePinDialog = false },
      onSubmit = { pin, onFail ->
        onUpdateVaultPin(pin) { ok ->
          if (ok) {
            showChangePinDialog = false
            onShowToast("Vault PIN updated")
          } else onFail()
        }
      }
    )
  }

  if (showChatVaultPinDialog) {
    PinEntryDialog(
      title = "Chat Vault PIN",
      description = "Separate 4-digit PIN (salted PBKDF2-HMAC-SHA256) used to reveal hidden encrypted chats when long-pressing the VaultChat header.",
      confirmLabel = stringResource(R.string.settings_save),
      errorMismatch = "Enter exactly 4 digits",
      onDismiss = { showChatVaultPinDialog = false },
      onSubmit = { pin, onFail ->
        onUpdateChatVaultPin(pin) { ok ->
          if (ok) {
            showChatVaultPinDialog = false
            onShowToast("Chat Vault PIN saved")
          } else onFail()
        }
      }
    )
  }

  if (showStatusPrivacyDialog) {
    val mutualContacts = remember(contacts) { contacts.filter { it.isMutualSavedAndAccepted } }
    StatusPrivacyEditorDialog(
      mutualContacts = mutualContacts,
      initialMode = settings.statusPrivacyMode,
      initialExcludedIds = settings.statusExcludedIds,
      initialIncludedIds = settings.statusIncludedIds,
      onDismiss = { showStatusPrivacyDialog = false },
      onSave = { mode, excluded, included ->
        showStatusPrivacyDialog = false
        onUpdateStatusPrivacy(mode, excluded, included)
        onShowToast("Status privacy updated: ${mode.label}")
      }
    )
  }

  if (showDuressPinDialog) {
    PinEntryDialog(
      title = stringResource(R.string.settings_duress_dialog_title),
      description = stringResource(R.string.settings_duress_dialog_desc),
      confirmLabel = stringResource(R.string.settings_save),
      errorMismatch = stringResource(R.string.settings_duress_error_same),
      showClearAction = settings.hasDuressPin,
      onClear = {
        showDuressPinDialog = false
        onClearDuressPin()
      },
      onDismiss = { showDuressPinDialog = false },
      onSubmit = { pin, onFail ->
        onUpdateDuressPin(pin) { ok ->
          if (ok) {
            showDuressPinDialog = false
            onShowToast("Duress PIN armed")
          } else onFail()
        }
      }
    )
  }

  if (showDecoyPinDialog) {
    PinEntryDialog(
      title = "Set Decoy PIN (Fake Vault)",
      description = "Entering this 4–8 digit code opens a clean empty Decoy Vault without erasing your real chats or media.",
      confirmLabel = stringResource(R.string.settings_save),
      errorMismatch = "Code must be 4–8 digits and differ from your Vault/Duress/Panic codes",
      minLength = 4,
      maxLength = 8,
      showClearAction = settings.hasDecoyPin,
      onClear = {
        showDecoyPinDialog = false
        onClearDecoyPin()
      },
      onDismiss = { showDecoyPinDialog = false },
      onSubmit = { pin, onFail ->
        onUpdateDecoyPin(pin) { ok ->
          if (ok) {
            showDecoyPinDialog = false
            onShowToast("Decoy PIN armed")
          } else onFail()
        }
      }
    )
  }

  if (showPanicCodeDialog) {
    PinEntryDialog(
      title = "Custom Panic Wipe Code",
      description = "Entering this 4–8 digit code followed by '=' on Calculator (or on the Lock Screen if 4 digits) immediately shreds all local data and rotates keys.",
      confirmLabel = stringResource(R.string.settings_save),
      errorMismatch = "Code must be 4–8 digits and differ from your Vault/Decoy codes",
      minLength = 4,
      maxLength = 8,
      showClearAction = settings.hasPanicCode,
      onClear = {
        showPanicCodeDialog = false
        onClearPanicCode()
      },
      onDismiss = { showPanicCodeDialog = false },
      onSubmit = { code, onFail ->
        onUpdatePanicCode(code) { ok ->
          if (ok) {
            showPanicCodeDialog = false
            onShowToast("Panic Code armed")
          } else onFail()
        }
      }
    )
  }

  if (showWipeConfirmDialog) {
    AlertDialog(
      onDismissRequest = { showWipeConfirmDialog = false },
      containerColor = palette.surfaceElevated,
      icon = { Icon(Icons.Rounded.Block, contentDescription = null, tint = VaultCrimson) },
      title = { Text(stringResource(R.string.settings_panic_wipe), color = TextPrimary) },
      text = { Text(stringResource(R.string.settings_panic_wipe_confirm), color = TextSecondary) },
      confirmButton = {
        TextButton(onClick = {
          showWipeConfirmDialog = false
          onPanicWipe()
        }) {
          Text(stringResource(R.string.settings_shred_action), color = VaultCrimson)
        }
      },
      dismissButton = {
        TextButton(onClick = { showWipeConfirmDialog = false }) {
          Text(stringResource(R.string.settings_cancel), color = TextSecondary)
        }
      }
    )
  }

  if (showChatCustomizationDialog) {
    ChatWallpaperThemeDialog(
      currentConfig = globalChatTheme,
      pendingPhotoUri = pendingGlobalWallpaperUri,
      onPickGalleryPhoto = {
        onSuppressAutoLock()
        globalWallpaperPicker.launch("image/*", "gallery picker")
      },
      onApply = { cfg, _ ->
        onSaveGlobalChatTheme(cfg, pendingGlobalWallpaperUri)
        pendingGlobalWallpaperUri = null
        showChatCustomizationDialog = false
      },
      onDismiss = {
        pendingGlobalWallpaperUri = null
        showChatCustomizationDialog = false
      }
    )
  }
  activeInfoDialog?.let { (infoTitle, infoMessage) ->
    AlertDialog(
      onDismissRequest = { activeInfoDialog = null },
      containerColor = palette.surfaceElevated,
      icon = {
        Icon(
          imageVector = Icons.Outlined.Info,
          contentDescription = null,
          tint = palette.accent
        )
      },
      title = { Text(infoTitle, color = TextPrimary) },
      text = {
        Text(
          text = infoMessage,
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary
        )
      },
      confirmButton = {
        TextButton(
          onClick = { activeInfoDialog = null },
          modifier = Modifier.testTag("info_dialog_got_it_button")
        ) {
          Text("Got it", color = palette.accent)
        }
      }
    )
  }
}

@Composable
private fun InfoHintButton(
  title: String,
  message: String,
  tag: String,
  onShow: (String, String) -> Unit
) {
  IconButton(
    onClick = { onShow(title, message) },
    modifier = Modifier.testTag(tag)
  ) {
    Icon(
      imageVector = Icons.Outlined.Info,
      contentDescription = "About $title",
      tint = TextTertiary,
      modifier = Modifier.size(18.dp)
    )
  }
}

@Composable
private fun HardeningRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  badge: String,
  badgeTint: Color,
  onInfoClick: (() -> Unit)? = null
) {
  Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Icon(icon, contentDescription = null, tint = badgeTint, modifier = Modifier.size(20.dp))
    Spacer(modifier = Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextTertiary)
    }
    if (onInfoClick != null) {
      IconButton(
        onClick = onInfoClick,
        modifier = Modifier.testTag("info_${title.lowercase().replace(' ', '_')}")
      ) {
        Icon(
          imageVector = Icons.Outlined.Info,
          contentDescription = "About $title",
          tint = TextTertiary,
          modifier = Modifier.size(18.dp)
        )
      }
    } else {
      Spacer(modifier = Modifier.width(8.dp))
    }
    VaultBadge(label = badge, tint = badgeTint)
  }
}

@Composable
private fun TransportOptionCard(
  title: String,
  subtitle: String,
  selected: Boolean,
  accent: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = VaultTheme.palette
  Surface(
    onClick = onClick,
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(14.dp),
    color = if (selected) accent.copy(alpha = 0.14f) else palette.voidBg.copy(alpha = 0.45f),
    border = BorderStroke(1.dp, if (selected) accent.copy(alpha = 0.7f) else palette.glassBorder)
  ) {
    Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
      Icon(if (selected) Icons.Rounded.Shield else Icons.Rounded.Security, contentDescription = null, tint = if (selected) accent else TextTertiary, modifier = Modifier.size(20.dp))
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = if (selected) TextPrimary else TextSecondary)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextTertiary)
      }
      if (selected) VaultBadge(label = "ON", tint = accent)
    }
  }
}

@Composable
private fun SettingsActionRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  tint: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  onInfoClick: (() -> Unit)? = null
) {
  val palette = VaultTheme.palette
  Surface(
    modifier = modifier.fillMaxWidth().clickable(onClick = onClick),
    shape = RoundedCornerShape(12.dp),
    color = palette.voidBg.copy(alpha = 0.35f),
    border = BorderStroke(0.75.dp, palette.glassBorder)
  ) {
    Row(
      modifier = Modifier.padding(
        start = 12.dp,
        end = if (onInfoClick != null) 4.dp else 12.dp,
        top = 12.dp,
        bottom = 12.dp
      ),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextTertiary)
      }
      if (onInfoClick != null) {
        IconButton(onClick = onInfoClick) {
          Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = "About $title",
            tint = TextTertiary,
            modifier = Modifier.size(18.dp)
          )
        }
      }
    }
  }
}

@Composable
private fun PinEntryDialog(
  title: String,
  description: String,
  confirmLabel: String,
  errorMismatch: String,
  minLength: Int = 4,
  maxLength: Int = 4,
  showClearAction: Boolean = false,
  onClear: (() -> Unit)? = null,
  onDismiss: () -> Unit,
  onSubmit: (String, onFail: () -> Unit) -> Unit
) {
  val palette = VaultTheme.palette
  var pin by remember { mutableStateOf("") }
  var error by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = palette.surfaceElevated,
    title = { Text(title, color = TextPrimary) },
    text = {
      Column {
        Text(description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        Spacer(modifier = Modifier.height(14.dp))
        OutlinedTextField(
          value = pin,
          onValueChange = { next ->
            if (next.length <= maxLength && next.all(Char::isDigit)) {
              pin = next
              error = null
            }
          },
          label = { Text(if (minLength == maxLength) "$minLength-digit PIN" else "$minLength–$maxLength digit code") },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
          isError = error != null,
          textStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = palette.accent,
            unfocusedBorderColor = palette.glassBorder,
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            cursorColor = palette.accent
          ),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("pin_dialog_input")
        )
        if (error != null) {
          Spacer(modifier = Modifier.height(6.dp))
          Text(error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = VaultCrimson)
        }
        if (showClearAction && onClear != null) {
          Spacer(modifier = Modifier.height(6.dp))
          TextButton(onClick = onClear) {
            Text(stringResource(R.string.settings_duress_clear), color = VaultCrimson)
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = {
        if (pin.length !in minLength..maxLength) {
          error = if (minLength == maxLength) "Enter exactly $minLength digits" else "Enter $minLength–$maxLength digits"
        } else onSubmit(pin) { error = errorMismatch }
      }) {
        Text(confirmLabel, color = palette.accent)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.settings_cancel), color = TextSecondary)
      }
    }
  )
}
