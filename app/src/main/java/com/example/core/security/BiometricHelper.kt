package com.example.core.security

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * Hardware-backed Fingerprint / Face unlock helper using AndroidX BiometricPrompt (API 24+).
 */
object BiometricHelper {

  private const val ALLOWED_AUTHENTICATORS = BIOMETRIC_STRONG or BIOMETRIC_WEAK

  fun canUseBiometrics(context: Context): Boolean {
    val manager = BiometricManager.from(context)
    return manager.canAuthenticate(ALLOWED_AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS
  }

  fun promptUnlock(
    activity: FragmentActivity,
    title: String = "Unlock VaultChat",
    subtitle: String = "Verify your fingerprint or face to decrypt local storage",
    negativeButtonText: String = "Use PIN",
    onSuccess: () -> Unit,
    onError: (String) -> Unit
  ) {
    if (!canUseBiometrics(activity)) {
      onError("Biometric unlock is not available on this device")
      return
    }
    val executor = ContextCompat.getMainExecutor(activity)
    val callback = object : BiometricPrompt.AuthenticationCallback() {
      override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
        onSuccess()
      }

      override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
        if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
          errorCode != BiometricPrompt.ERROR_USER_CANCELED
        ) {
          onError(errString.toString())
        }
      }
    }

    val prompt = BiometricPrompt(activity, executor, callback)
    val promptInfo = BiometricPrompt.PromptInfo.Builder()
      .setTitle(title)
      .setSubtitle(subtitle)
      .setAllowedAuthenticators(ALLOWED_AUTHENTICATORS)
      .setNegativeButtonText(negativeButtonText)
      .build()

    prompt.authenticate(promptInfo)
  }
}
