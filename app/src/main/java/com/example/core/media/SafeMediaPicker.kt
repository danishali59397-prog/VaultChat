package com.example.core.media

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue

/**
 * Safe zero-permission media/file picker launcher with a 3-step fallback chain:
 * 1) [ActivityResultContracts.OpenDocument]
 * 2) [ActivityResultContracts.GetContent]
 * 3) [Intent.createChooser] wrapping [Intent.ACTION_GET_CONTENT]
 *
 * Prevents "Could not open video picker" and ActivityNotFoundException crashes across budget/OEM Android builds.
 */
class SafeMediaPickerLauncher internal constructor(
  private val launchOpenDoc: (String, String) -> Unit
) {
  fun launch(mimeType: String, label: String) {
    launchOpenDoc(mimeType, label)
  }
}

@Composable
fun rememberSafeMediaPicker(
  onUriSelected: (Uri) -> Unit,
  onFailure: (String) -> Unit
): SafeMediaPickerLauncher {
  val latestOnUri by rememberUpdatedState(onUriSelected)
  val latestOnFailure by rememberUpdatedState(onFailure)
  var activeLabel by remember { mutableStateOf("file picker") }

  val openDocLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null) {
      runCatching { latestOnUri(uri) }
        .onFailure { latestOnFailure("Could not read selected item") }
    }
  }

  val getContentLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.GetContent()
  ) { uri ->
    if (uri != null) {
      runCatching { latestOnUri(uri) }
        .onFailure { latestOnFailure("Could not read selected item") }
    }
  }

  val chooserLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult()
  ) { result ->
    val uri = result.data?.data
    if (uri != null) {
      runCatching { latestOnUri(uri) }
        .onFailure { latestOnFailure("Could not read selected item") }
    }
  }

  return remember(openDocLauncher, getContentLauncher, chooserLauncher) {
    SafeMediaPickerLauncher { mimeType, label ->
      activeLabel = label
      val step1 = runCatching {
        openDocLauncher.launch(arrayOf(mimeType))
      }
      if (step1.isSuccess) return@SafeMediaPickerLauncher

      val step2 = runCatching {
        getContentLauncher.launch(mimeType)
      }
      if (step2.isSuccess) return@SafeMediaPickerLauncher

      val step3 = runCatching {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
          type = mimeType
          addCategory(Intent.CATEGORY_OPENABLE)
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooserTitle = when {
          mimeType.startsWith("video/") -> "Select Video"
          mimeType.startsWith("image/") -> "Select Image"
          mimeType.startsWith("audio/") -> "Select Audio"
          else -> label
        }
        chooserLauncher.launch(Intent.createChooser(intent, chooserTitle))
      }
      if (step3.isFailure) {
        latestOnFailure("Could not open $activeLabel")
      }
    }
  }
}
