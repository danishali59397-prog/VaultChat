package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.inputmethod.InputMethodManager
// TODO: Re-enable FLAG_SECURE only at final release
// import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.core.security.BiometricHelper
import com.example.core.security.LockGatePrefs
import com.example.core.security.LockGateSnapshot
import com.example.core.security.ShakePanicDetector
import com.example.core.security.StealthNotificationHelper
import com.example.ui.VaultApp
import com.example.ui.VaultViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : FragmentActivity() {

  private val viewModel: VaultViewModel by viewModels()
  private var shakeDetector: ShakePanicDetector? = null
  private var isResumedForShake: Boolean = false
  private val notificationPermissionLauncher = registerForActivityResult(
    ActivityResultContracts.RequestPermission()
  ) { /* handled gracefully without UI changes */ }

  override fun onCreate(savedInstanceState: Bundle?) {
    // TODO: Re-enable FLAG_SECURE only at final release
    // window.setFlags(
    //   WindowManager.LayoutParams.FLAG_SECURE,
    //   WindowManager.LayoutParams.FLAG_SECURE
    // )
    super.onCreate(savedInstanceState)

    // Fail closed synchronously BEFORE the first Compose frame so no real screen can flash.
    val initialGate = LockGatePrefs.read(this)
    applyRecentsScreenshotPolicy(initialGate)
    viewModel.primeLockGate(initialGate)
    if (initialGate.mustStartLocked) {
      hideSoftKeyboardSync()
    }
    handleNotificationIntent(intent)
    requestPostNotificationsIfNeeded()

    shakeDetector = ShakePanicDetector(
      context = this,
      initialSensitivity = initialGate.shakeSensitivity
    ) {
      if (!viewModel.isLockedImmediate && viewModel.lockGate.value.shakeLockEnabled) {
        lockVaultImmediately()
      }
    }

    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
    )

    lifecycleScope.launch {
      repeatOnLifecycle(Lifecycle.State.STARTED) {
        viewModel.lockGate.collect { gate ->
          applyRecentsScreenshotPolicy(gate)
        }
      }
    }

    lifecycleScope.launch {
      repeatOnLifecycle(Lifecycle.State.RESUMED) {
        combine(viewModel.isLocked, viewModel.lockGate) { locked, gate ->
          locked to gate
        }.collect { (locked, gate) ->
          applyRecentsScreenshotPolicy(gate)
          shakeDetector?.sensitivity = gate.shakeSensitivity
          if (isResumedForShake && !locked && gate.shakeLockEnabled) {
            shakeDetector?.start()
          } else {
            shakeDetector?.stop()
          }
        }
      }
    }

    setContent {
      var canUseBiometrics by remember { mutableStateOf(false) }
      LaunchedEffect(Unit) {
        canUseBiometrics = withContext(Dispatchers.IO) {
          runCatching { BiometricHelper.canUseBiometrics(this@MainActivity) }.getOrDefault(false)
        }
      }
      VaultApp(
        viewModel = viewModel,
        canUseBiometrics = canUseBiometrics,
        onRequestBiometricUnlock = { onError ->
          BiometricHelper.promptUnlock(
            activity = this,
            onSuccess = { viewModel.unlockViaBiometric() },
            onError = onError
          )
        }
      )
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    viewModel.onAppStarted()
    handleNotificationIntent(intent)
  }

  private fun handleNotificationIntent(intent: Intent?) {
    val chatId = intent?.getStringExtra(StealthNotificationHelper.EXTRA_OPEN_CHAT_ID)
    if (!chatId.isNullOrBlank()) {
      viewModel.onNotificationChatRequested(chatId)
      intent.removeExtra(StealthNotificationHelper.EXTRA_OPEN_CHAT_ID)
    }
  }

  private fun requestPostNotificationsIfNeeded() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted = ContextCompat.checkSelfPermission(
        this,
        Manifest.permission.POST_NOTIFICATIONS
      ) == PackageManager.PERMISSION_GRANTED
      if (!granted) {
        viewModel.suppressAutoLockForSystemPicker()
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    }
  }

  private fun applyRecentsScreenshotPolicy(gate: LockGateSnapshot) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val protect = gate.isDisguiseActive || gate.appLockEnabled
      setRecentsScreenshotEnabled(!protect)
    }
  }

  private fun shouldLockForLifecycle(gate: LockGateSnapshot): Boolean =
    gate.isDisguiseActive || (gate.appLockEnabled && gate.lockOnBackground)

  private fun hideSoftKeyboardSync() {
    val decor = window?.decorView ?: return
    currentFocus?.clearFocus()
    runCatching {
      WindowInsetsControllerCompat(window, decor).hide(WindowInsetsCompat.Type.ime())
    }
    runCatching {
      getSystemService(InputMethodManager::class.java)
        ?.hideSoftInputFromWindow(decor.windowToken, 0)
    }
  }

  private fun lockVaultImmediately() {
    hideSoftKeyboardSync()
    viewModel.lockVaultNow()
    hideSoftKeyboardSync()
  }

  override fun onUserLeaveHint() {
    super.onUserLeaveHint()
    if (!isChangingConfigurations && !viewModel.isAutoLockSuppressed()) {
      val gate = LockGatePrefs.read(this)
      applyRecentsScreenshotPolicy(gate)
      if (shouldLockForLifecycle(gate)) {
        lockVaultImmediately()
      }
    }
  }

  override fun onRestart() {
    super.onRestart()
    val gate = LockGatePrefs.read(this)
    applyRecentsScreenshotPolicy(gate)
    if (!isChangingConfigurations && !viewModel.isAutoLockSuppressed() && shouldLockForLifecycle(gate)) {
      lockVaultImmediately()
    }
  }

  override fun onStart() {
    super.onStart()
    // Fail closed BEFORE the window becomes visible on warm resume or launcher alias switches.
    val gate = LockGatePrefs.read(this)
    applyRecentsScreenshotPolicy(gate)
    viewModel.onAppStarted()
    if (viewModel.isLockedImmediate) {
      hideSoftKeyboardSync()
    }
  }

  override fun onResume() {
    super.onResume()
    isResumedForShake = true
    viewModel.onAppResumed()
    if (viewModel.isLockedImmediate) {
      hideSoftKeyboardSync()
    }
    val gate = viewModel.lockGate.value
    applyRecentsScreenshotPolicy(gate)
    shakeDetector?.sensitivity = gate.shakeSensitivity
    if (!viewModel.isLockedImmediate && gate.shakeLockEnabled) {
      shakeDetector?.start()
    } else {
      shakeDetector?.stop()
    }
  }

  override fun onPause() {
    isResumedForShake = false
    shakeDetector?.stop()
    // Flip lock synchronously on pause so Recents/app-switch never captures VaultChat content.
    viewModel.onAppPaused()
    if (viewModel.isLockedImmediate) {
      hideSoftKeyboardSync()
    }
    super.onPause()
  }

  override fun onStop() {
    isResumedForShake = false
    shakeDetector?.stop()
    if (!isChangingConfigurations && !viewModel.isAutoLockSuppressed()) {
      val gate = LockGatePrefs.read(this)
      if (shouldLockForLifecycle(gate)) {
        lockVaultImmediately()
      }
    }
    viewModel.onAppBackgrounded()
    super.onStop()
  }

  override fun onDestroy() {
    isResumedForShake = false
    shakeDetector?.stop()
    shakeDetector = null
    super.onDestroy()
  }
}
