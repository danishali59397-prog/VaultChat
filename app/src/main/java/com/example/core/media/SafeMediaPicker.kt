package com.example.core.media

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

private const val TAG = "SafeMediaPicker"

/**
 * Activity-root host holding a single, never-disposed set of SAF media/document launchers.
 * Provided via [LocalSafeMediaPicker] at the very top level of `VaultApp` — strictly outside
 * `Crossfade`, `NavHost`, `ModalBottomSheet`, `AlertDialog`, and any conditional `if` block —
 * so launchers can never be disposed/unregistered when a sheet or dialog dismisses.
 */
class SafeMediaPickerHost internal constructor(
  private val launchOpenPicker: (
    mimeType: String,
    label: String,
    onUri: (Uri) -> Unit,
    onFailure: (String) -> Unit
  ) -> Unit,
  private val launchCreateDoc: (
    suggestedFileName: String,
    mimeType: String,
    onUri: (Uri) -> Unit,
    onFailure: (String) -> Unit
  ) -> Unit
) {
  fun launchPicker(
    mimeType: String,
    label: String,
    onUriSelected: (Uri) -> Unit,
    onFailure: (String) -> Unit
  ) {
    launchOpenPicker(mimeType, label, onUriSelected, onFailure)
  }

  fun launchCreateDocument(
    suggestedFileName: String,
    mimeType: String = "application/octet-stream",
    onUriSelected: (Uri) -> Unit,
    onFailure: (String) -> Unit
  ) {
    launchCreateDoc(suggestedFileName, mimeType, onUriSelected, onFailure)
  }
}

val LocalSafeMediaPicker = staticCompositionLocalOf<SafeMediaPickerHost?> { null }

/**
 * Thin handle returned by [rememberSafeMediaPicker]. Always delegates to the hoisted
 * root-level [SafeMediaPickerHost] so zero child screens register disposable launchers.
 */
class SafeMediaPickerLauncher internal constructor(
  private val delegate: (String, String) -> Unit
) {
  fun launch(mimeType: String, label: String) {
    delegate(mimeType, label)
  }
}

private class PendingPickerCallbacks(
  var onUri: ((Uri) -> Unit)? = null,
  var onFailure: ((String) -> Unit)? = null,
  var label: String = "file picker"
)

private fun formatError(label: String, error: Throwable): String {
  val simple = error::class.java.simpleName.ifBlank { "Exception" }
  val msg = error.message?.takeIf { it.isNotBlank() } ?: "Could not open $label"
  return "$simple: $msg"
}

private fun extractUriFromIntent(data: Intent?): Uri? {
  if (data == null) return null
  data.data?.let { return it }
  val clip = data.clipData ?: return null
  if (clip.itemCount > 0) {
    return clip.getItemAt(0)?.uri
  }
  return null
}

/**
 * Must be called ONCE at the top level of `VaultApp` (strictly outside `Crossfade`, `NavHost`,
 * `ModalBottomSheet`, `AlertDialog`, or any conditional branch).
 */
@Composable
fun rememberRootSafeMediaPickerHost(
  onBeforeLaunch: () -> Unit = {}
): SafeMediaPickerHost {
  val latestOnBeforeLaunch by rememberUpdatedState(onBeforeLaunch)
  val pendingOpen = remember { PendingPickerCallbacks() }
  val pendingCreate = remember { PendingPickerCallbacks() }
  var hostErrorFallback by remember { mutableStateOf<((String) -> Unit)?>(null) }

  fun deliverOpenUri(uri: Uri?) {
    if (uri == null) return
    val callback = pendingOpen.onUri
    val fail = pendingOpen.onFailure ?: hostErrorFallback
    val label = pendingOpen.label
    if (callback == null) return
    try {
      callback(uri)
    } catch (e: Exception) {
      Log.e(TAG, "Failed delivering selected URI for $label", e)
      fail?.invoke(formatError(label, e))
    }
  }

  fun deliverCreateUri(uri: Uri?) {
    if (uri == null) return
    val callback = pendingCreate.onUri
    val fail = pendingCreate.onFailure ?: hostErrorFallback
    val label = pendingCreate.label
    if (callback == null) return
    try {
      callback(uri)
    } catch (e: Exception) {
      Log.e(TAG, "Failed delivering created URI for $label", e)
      fail?.invoke(formatError(label, e))
    }
  }

  val openDocLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    deliverOpenUri(uri)
  }

  val getContentLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.GetContent()
  ) { uri ->
    deliverOpenUri(uri)
  }

  val chooserLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult()
  ) { result ->
    if (result.resultCode == Activity.RESULT_OK) {
      deliverOpenUri(extractUriFromIntent(result.data))
    }
  }

  val createDocLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/octet-stream")
  ) { uri ->
    deliverCreateUri(uri)
  }

  val createFallbackLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult()
  ) { result ->
    if (result.resultCode == Activity.RESULT_OK) {
      deliverCreateUri(extractUriFromIntent(result.data))
    }
  }

  return remember(
    openDocLauncher,
    getContentLauncher,
    chooserLauncher,
    createDocLauncher,
    createFallbackLauncher
  ) {
    SafeMediaPickerHost(
      launchOpenPicker = { mimeType, label, onUri, onFailure ->
        pendingOpen.onUri = onUri
        pendingOpen.onFailure = onFailure
        pendingOpen.label = label
        hostErrorFallback = onFailure
        latestOnBeforeLaunch()

        var lastError: Throwable? = null

        // Step 1: ActivityResultContracts.OpenDocument with single MIME array
        try {
          openDocLauncher.launch(arrayOf(mimeType))
          return@SafeMediaPickerHost
        } catch (e: Exception) {
          Log.e(TAG, "Step 1 OpenDocument failed for $mimeType ($label)", e)
          lastError = e
        }

        // Step 2: ActivityResultContracts.GetContent with MIME string
        try {
          getContentLauncher.launch(mimeType)
          return@SafeMediaPickerHost
        } catch (e: Exception) {
          Log.e(TAG, "Step 2 GetContent failed for $mimeType ($label)", e)
          lastError = e
        }

        // Step 3: Explicit Intent.createChooser wrapping ACTION_GET_CONTENT
        try {
          val chooserTitle = when {
            mimeType.startsWith("video/") -> "Select Video"
            mimeType.startsWith("image/") -> "Select Image"
            mimeType.startsWith("audio/") -> "Select Audio"
            else -> "Select File"
          }
          val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = mimeType
            addCategory(Intent.CATEGORY_OPENABLE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
          }
          chooserLauncher.launch(Intent.createChooser(intent, chooserTitle))
          return@SafeMediaPickerHost
        } catch (e: Exception) {
          Log.e(TAG, "Step 3 ACTION_GET_CONTENT chooser failed for $mimeType ($label)", e)
          lastError = e
        }

        val err = lastError
        if (err != null) {
          Log.e(TAG, "All picker fallbacks failed for $mimeType ($label)", err)
          onFailure(formatError(label, err))
        } else {
          onFailure("Could not open $label")
        }
      },
      launchCreateDoc = { suggestedFileName, mimeType, onUri, onFailure ->
        pendingCreate.onUri = onUri
        pendingCreate.onFailure = onFailure
        pendingCreate.label = "file saver"
        hostErrorFallback = onFailure
        latestOnBeforeLaunch()

        var lastError: Throwable? = null
        try {
          createDocLauncher.launch(suggestedFileName)
          return@SafeMediaPickerHost
        } catch (e: Exception) {
          Log.e(TAG, "CreateDocument failed for $suggestedFileName", e)
          lastError = e
        }

        try {
          val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = mimeType
            putExtra(Intent.EXTRA_TITLE, suggestedFileName)
          }
          createFallbackLauncher.launch(Intent.createChooser(intent, "Save Backup"))
          return@SafeMediaPickerHost
        } catch (e: Exception) {
          Log.e(TAG, "ACTION_CREATE_DOCUMENT chooser failed for $suggestedFileName", e)
          lastError = e
        }

        val err = lastError
        if (err != null) {
          onFailure(formatError("file saver", err))
        } else {
          onFailure("Could not open file saver")
        }
      }
    )
  }
}

@Composable
fun rememberSafeMediaPicker(
  onUriSelected: (Uri) -> Unit,
  onFailure: (String) -> Unit
): SafeMediaPickerLauncher {
  val host = LocalSafeMediaPicker.current
  val latestOnUri by rememberUpdatedState(onUriSelected)
  val latestOnFailure by rememberUpdatedState(onFailure)

  return remember(host) {
    SafeMediaPickerLauncher { mimeType, label ->
      if (host != null) {
        host.launchPicker(
          mimeType = mimeType,
          label = label,
          onUriSelected = { uri -> latestOnUri(uri) },
          onFailure = { msg -> latestOnFailure(msg) }
        )
      } else {
        val err = IllegalStateException("SafeMediaPickerHost is not mounted at app root")
        Log.e(TAG, "Missing LocalSafeMediaPicker host when launching $label ($mimeType)", err)
        latestOnFailure(formatError(label, err))
      }
    }
  }
}
