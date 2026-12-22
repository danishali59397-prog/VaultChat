package com.example

import android.os.Bundle
// TODO: Re-enable FLAG_SECURE only at final release
// import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.core.security.BiometricHelper
import com.example.ui.VaultApp
import com.example.ui.VaultViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : FragmentActivity() {

  private val viewModel: VaultViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    // TODO: Re-enable FLAG_SECURE only at final release
    // window.setFlags(
    //   WindowManager.LayoutParams.FLAG_SECURE,
    //   WindowManager.LayoutParams.FLAG_SECURE
    // )
    super.onCreate(savedInstanceState)

    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
    )

    lifecycle.addObserver(
      LifecycleEventObserver { _, event ->
        when (event) {
          Lifecycle.Event.ON_STOP -> viewModel.onAppBackgrounded()
          Lifecycle.Event.ON_START,
          Lifecycle.Event.ON_RESUME -> viewModel.onAppResumed()
          else -> Unit
        }
      }
    )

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
}
