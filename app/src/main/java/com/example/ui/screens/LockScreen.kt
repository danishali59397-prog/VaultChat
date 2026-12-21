package com.example.ui.screens

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.LockUiState
import com.example.ui.components.VaultBadge
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianGlassBorder
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VaultAmber
import com.example.ui.theme.VaultCrimson
import com.example.ui.theme.VaultCyan
import kotlin.math.roundToInt

@Composable
fun LockScreen(
  state: LockUiState,
  vaultId: String,
  hasDuressPin: Boolean,
  panicWipeEnabled: Boolean = false,
  biometricEnabled: Boolean = false,
  canUseBiometrics: Boolean = false,
  onRequestBiometricUnlock: ((String) -> Unit) -> Unit = {},
  onTriggerPanicWipe: () -> Unit = {},
  onDigit: (String) -> Unit,
  onBackspace: () -> Unit,
  modifier: Modifier = Modifier
) {
  val view = LocalView.current
  val shakeOffset = remember { Animatable(0f) }
  var headerTapCount by remember { mutableIntStateOf(0) }
  var lastHeaderTapMs by remember { mutableLongStateOf(0L) }

  LaunchedEffect(state is LockUiState.Locked, biometricEnabled, canUseBiometrics) {
    if (state is LockUiState.Locked && biometricEnabled && canUseBiometrics) {
      onRequestBiometricUnlock {}
    }
  }

  val enteredCount = when (state) {
    is LockUiState.SetupPin -> state.entered.length
    is LockUiState.Locked -> state.entered.length
    else -> 0
  }

  val errorMessage = when (state) {
    is LockUiState.SetupPin -> state.error
    is LockUiState.Locked -> state.error
    else -> null
  }

  LaunchedEffect(errorMessage, (state as? LockUiState.Locked)?.failedAttempts) {
    if (errorMessage != null) {
      val rejectConstant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        HapticFeedbackConstants.REJECT
      } else {
        HapticFeedbackConstants.LONG_PRESS
      }
      view.performHapticFeedback(rejectConstant)
      repeat(3) { i ->
        shakeOffset.animateTo(if (i % 2 == 0) 20f else -20f, spring(stiffness = 1400f))
      }
      shakeOffset.animateTo(0f, spring(stiffness = 800f))
    }
  }

  val title = when (state) {
    is LockUiState.SetupPin -> if (state.firstPin == null) {
      stringResource(R.string.lock_setup_title)
    } else {
      stringResource(R.string.lock_confirm_title)
    }
    else -> stringResource(R.string.lock_title)
  }

  val subtitle = when (state) {
    is LockUiState.SetupPin -> if (state.firstPin == null) {
      stringResource(R.string.lock_setup_subtitle)
    } else {
      stringResource(R.string.lock_confirm_subtitle)
    }
    else -> stringResource(R.string.lock_subtitle)
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(ObsidianVoid)
  ) {
    // Generated Obsidian Glass concentric ring backdrop
    Image(
      painter = painterResource(id = R.drawable.img_vault_lock_bg),
      contentDescription = null,
      contentScale = ContentScale.Crop,
      alpha = 0.62f,
      modifier = Modifier.fillMaxSize()
    )

    // Vignette gradient overlay for razor-sharp contrast
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(
              ObsidianVoid.copy(alpha = 0.55f),
              ObsidianVoid.copy(alpha = 0.35f),
              ObsidianVoid.copy(alpha = 0.85f),
              ObsidianVoid
            )
          )
        )
    )

    Column(
      modifier = Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .widthIn(max = 460.dp)
        .align(Alignment.Center)
        .padding(horizontal = 24.dp, vertical = 20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.SpaceBetween
    ) {
      // Top Security Badge (invisible 5-rapid-tap Panic Wipe when armed)
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
          .padding(top = 12.dp)
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null
          ) {
            if (panicWipeEnabled) {
              val now = System.currentTimeMillis()
              if (now - lastHeaderTapMs <= 900L) headerTapCount += 1 else headerTapCount = 1
              lastHeaderTapMs = now
              if (headerTapCount >= 5) {
                headerTapCount = 0
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                onTriggerPanicWipe()
              }
            }
          }
      ) {
        VaultBadge(
          label = stringResource(R.string.lock_badge_flag_secure),
          icon = Icons.Rounded.Shield,
          tint = VaultAmber
        )

        Spacer(modifier = Modifier.height(28.dp))

        // Glowing glass vault emblem
        Box(
          modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .background(
              Brush.linearGradient(
                colors = listOf(
                  VaultCyan.copy(alpha = 0.18f),
                  ObsidianSurfaceElevated.copy(alpha = 0.9f)
                )
              )
            )
            .border(1.dp, VaultCyan.copy(alpha = 0.45f), CircleShape),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Rounded.Lock,
            contentDescription = stringResource(R.string.lock_title),
            tint = VaultCyan,
            modifier = Modifier.size(30.dp)
          )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
          text = title,
          style = MaterialTheme.typography.headlineMedium,
          color = TextPrimary
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(horizontal = 12.dp)
        )

        if (vaultId.isNotBlank()) {
          Spacer(modifier = Modifier.height(10.dp))
          Text(
            text = vaultId,
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
            color = VaultCyan.copy(alpha = 0.85f)
          )
        }
      }

      // PIN Indicator Dots + Error feedback
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
          .offset { IntOffset(shakeOffset.value.roundToInt(), 0) }
          .padding(vertical = 12.dp)
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(20.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          repeat(4) { index ->
            val filled = index < enteredCount
            val dotColor by animateColorAsState(
              targetValue = when {
                errorMessage != null -> VaultCrimson
                filled -> VaultCyan
                else -> Color.Transparent
              },
              label = "pin_dot_color"
            )
            val borderColor by animateColorAsState(
              targetValue = when {
                errorMessage != null -> VaultCrimson.copy(alpha = 0.8f)
                filled -> VaultCyan
                else -> ObsidianGlassBorder.copy(alpha = 0.65f)
              },
              label = "pin_dot_border"
            )
            Box(
              modifier = Modifier
                .size(16.dp)
                .clip(CircleShape)
                .background(dotColor)
                .border(1.5.dp, borderColor, CircleShape)
            )
          }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
          text = errorMessage ?: if (state is LockUiState.Locked && !hasDuressPin) {
            stringResource(R.string.lock_hint_default_duress)
          } else {
            " "
          },
          style = MaterialTheme.typography.bodySmall,
          color = if (errorMessage != null) VaultCrimson else TextTertiary,
          textAlign = TextAlign.Center
        )
      }

      // Precision Glass Keypad
      Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 12.dp)
      ) {
        val rows = listOf(
          listOf("1", "2", "3"),
          listOf("4", "5", "6"),
          listOf("7", "8", "9")
        )
        rows.forEach { row ->
          Row(
            horizontalArrangement = Arrangement.spacedBy(22.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            row.forEach { digit ->
              PinKeyButton(
                label = digit,
                onClick = {
                  view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                  onDigit(digit)
                },
                modifier = Modifier.testTag("pin_key_$digit")
              )
            }
          }
        }

        // Bottom Row: biometric (if enabled), 0, backspace
        Row(
          horizontalArrangement = Arrangement.spacedBy(22.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          if (state is LockUiState.Locked && biometricEnabled && canUseBiometrics) {
            Surface(
              modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .clickable(
                  interactionSource = remember { MutableInteractionSource() },
                  indication = ripple(bounded = true, color = VaultCyan),
                  onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onRequestBiometricUnlock {}
                  }
                )
                .testTag("pin_key_biometric"),
              shape = CircleShape,
              color = VaultCyan.copy(alpha = 0.14f),
              border = BorderStroke(1.dp, VaultCyan.copy(alpha = 0.45f))
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Rounded.Fingerprint,
                  contentDescription = "Unlock with biometrics",
                  tint = VaultCyan,
                  modifier = Modifier.size(28.dp)
                )
              }
            }
          } else {
            Spacer(modifier = Modifier.size(72.dp))
          }
          PinKeyButton(
            label = "0",
            onClick = {
              view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
              onDigit("0")
            },
            modifier = Modifier.testTag("pin_key_0")
          )
          Surface(
            modifier = Modifier
              .size(72.dp)
              .clip(CircleShape)
              .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = VaultCyan),
                onClick = {
                  view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                  onBackspace()
                }
              )
              .testTag("pin_key_backspace"),
            shape = CircleShape,
            color = Color.Transparent
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.Backspace,
                contentDescription = stringResource(R.string.lock_keypad_delete),
                tint = TextSecondary,
                modifier = Modifier.size(24.dp)
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun PinKeyButton(
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    modifier = modifier
      .size(72.dp)
      .clip(CircleShape)
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = ripple(bounded = true, color = VaultCyan),
        onClick = onClick
      ),
    shape = CircleShape,
    color = ObsidianSurfaceElevated.copy(alpha = 0.56f),
    border = BorderStroke(1.dp, ObsidianGlassBorder)
  ) {
    Box(contentAlignment = Alignment.Center) {
      Text(
        text = label,
        style = MaterialTheme.typography.headlineMedium.copy(
          fontFamily = JetBrainsMonoFamily,
          fontSize = 24.sp,
          fontWeight = FontWeight.Medium
        ),
        color = TextPrimary
      )
    }
  }
}
