package com.example.ui.screens

import android.app.Activity
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.example.core.media.rememberSafeMediaPicker
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults.SecondaryIndicator
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.model.PersonalVaultBookmark
import com.example.domain.model.PersonalVaultMedia
import com.example.domain.model.PersonalVaultNote
import com.example.domain.model.PersonalVaultState
import com.example.ui.components.ObsidianGlassCard
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VaultAmber
import com.example.ui.theme.VaultCrimson
import com.example.ui.theme.VaultEmerald
import com.example.ui.theme.VaultTheme
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun resolveDeletableMediaStoreUri(context: Context, sourceUri: Uri, isVideo: Boolean): Uri? {
  val authority = sourceUri.authority.orEmpty()
  if (authority == MediaStore.AUTHORITY || sourceUri.toString().startsWith("content://media/")) {
    return sourceUri
  }
  if (authority == "com.android.providers.media.documents") {
    return runCatching {
      val docId = DocumentsContract.getDocumentId(sourceUri)
      val parts = docId.split(":")
      if (parts.size == 2) {
        val type = parts[0]
        val id = parts[1].toLongOrNull() ?: return null
        val collection = when (type) {
          "image" -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
          "video" -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
          else -> if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        ContentUris.withAppendedId(collection, id)
      } else null
    }.getOrNull()
  }
  // Fallback: attempt querying MediaStore _ID directly if provider exposes it
  return runCatching {
    context.contentResolver.query(
      sourceUri,
      arrayOf(MediaStore.MediaColumns._ID),
      null,
      null,
      null
    )?.use { cursor ->
      if (cursor.moveToFirst()) {
        val id = cursor.getLong(0)
        val collection = if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        ContentUris.withAppendedId(collection, id)
      } else null
    }
  }.getOrNull()
}

@Composable
fun PersonalVaultScreen(
  state: PersonalVaultState,
  loadBitmap: suspend (PersonalVaultMedia, Boolean) -> Bitmap?,
  onImportMedia: (Uri, Boolean, (Result<PersonalVaultMedia>) -> Unit) -> Unit,
  onRestoreMediaToGallery: (PersonalVaultMedia, (Boolean) -> Unit) -> Unit = { _, done -> done(false) },
  onDecryptVideoToTempFile: suspend (PersonalVaultMedia, ((Float) -> Unit)?) -> Result<File> = { _, _ -> Result.failure(IllegalStateException("Video playback unavailable")) },
  onShredTempFile: (File?) -> Unit = {},
  onDeleteMedia: (String) -> Unit,
  onDeleteMediaBulk: (Set<String>) -> Unit = {},
  onRestoreMediaBulk: (List<PersonalVaultMedia>, (Int, Int) -> Unit, (Int, Int) -> Unit) -> Unit = { _, _, done -> done(0, 0) },
  onUpsertNote: (String?, String, String) -> Unit,
  onDeleteNote: (String) -> Unit,
  onAddBookmark: (String, String, (Boolean) -> Unit) -> Unit,
  onDeleteBookmark: (String) -> Unit,
  onSuppressAutoLock: () -> Unit,
  onBack: () -> Unit,
  onShowToast: (String) -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = VaultTheme.palette
  val context = LocalContext.current
  var activeTab by remember { mutableIntStateOf(0) }
  var viewerItem by remember { mutableStateOf<PersonalVaultMedia?>(null) }
  var showMediaChoice by remember { mutableStateOf(false) }
  var isImporting by remember { mutableStateOf(false) }
  var editingNote by remember { mutableStateOf<PersonalVaultNote?>(null) }
  var showNoteEditor by remember { mutableStateOf(false) }
  var showBookmarkDialog by remember { mutableStateOf(false) }
  var isSelectMode by remember { mutableStateOf(false) }
  var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
  var isBulkRestoring by remember { mutableStateOf(false) }
  var bulkRestoreProgress by remember { mutableStateOf(0 to 0) }
  var showBulkDeleteConfirm by remember { mutableStateOf(false) }

  LaunchedEffect(activeTab, state.media.size) {
    if (activeTab != 0) {
      isSelectMode = false
      selectedIds = emptySet()
    } else {
      val valid = state.media.map { it.id }.toSet()
      val filtered = selectedIds.intersect(valid)
      if (filtered.size != selectedIds.size) selectedIds = filtered
      if (valid.isEmpty()) isSelectMode = false
    }
  }

  // Root-level ActivityResult launcher for Android 11+ MediaStore.createDeleteRequest()
  val galleryDeleteLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartIntentSenderForResult()
  ) { result ->
    if (result.resultCode == Activity.RESULT_OK) {
      onShowToast("Original removed from Gallery · hidden safely in Vault")
    } else {
      onShowToast("Encrypted copy saved — original stayed in Gallery")
    }
  }

  val handlePickedMedia: (Uri, Boolean) -> Unit = { uri, isVideo ->
    isImporting = true
    onImportMedia(uri, isVideo) { res ->
      isImporting = false
      res.onSuccess {
        // After encrypted copy is confirmed saved, prompt real system Gallery deletion (Android 11+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
          val mediaStoreUri = resolveDeletableMediaStoreUri(context, uri, isVideo)
          if (mediaStoreUri != null) {
            runCatching {
              val pi = MediaStore.createDeleteRequest(context.contentResolver, listOf(mediaStoreUri))
              onSuppressAutoLock()
              galleryDeleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
            }.onFailure {
              onShowToast("Saved in Vault — delete original manually from Gallery if needed")
            }
          } else {
            onShowToast("Saved in Vault — delete original manually from Files/Gallery")
          }
        }
      }
    }
  }

  val photoPicker = rememberSafeMediaPicker(
    onUriSelected = { uri -> handlePickedMedia(uri, false) },
    onFailure = onShowToast
  )

  val videoPicker = rememberSafeMediaPicker(
    onUriSelected = { uri -> handlePickedMedia(uri, true) },
    onFailure = onShowToast
  )

  Box(
    modifier = modifier
      .fillMaxSize()
      .windowInsetsPadding(WindowInsets.statusBars)
      .testTag("personal_vault_screen")
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      if (isSelectMode && activeTab == 0) {
        val allSelected = state.media.isNotEmpty() && selectedIds.size == state.media.size
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          IconButton(
            onClick = {
              isSelectMode = false
              selectedIds = emptySet()
            },
            modifier = Modifier.testTag("pv_cancel_select_button")
          ) {
            Icon(Icons.Rounded.Close, contentDescription = "Exit selection", tint = TextPrimary)
          }
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = "${selectedIds.size} selected",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = TextPrimary,
            modifier = Modifier.weight(1f)
          )
          TextButton(
            onClick = {
              selectedIds = if (allSelected) emptySet() else state.media.map { it.id }.toSet()
            },
            modifier = Modifier.testTag("pv_select_all_button")
          ) {
            Text(
              text = if (allSelected) "Deselect All" else "Select All",
              color = palette.accent,
              fontWeight = FontWeight.SemiBold
            )
          }
        }
      } else {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          IconButton(onClick = onBack, modifier = Modifier.testTag("personal_vault_back")) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
          }
          Spacer(modifier = Modifier.width(4.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text("Personal Vault", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                Icons.Rounded.EnhancedEncryption,
                contentDescription = null,
                tint = VaultEmerald,
                modifier = Modifier.size(13.dp)
              )
              Spacer(modifier = Modifier.width(5.dp))
              Text(
                "AES-256-GCM · Fast Thumbnail Cache",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = VaultEmerald
              )
            }
          }
          if (activeTab == 0 && state.media.isNotEmpty()) {
            TextButton(
              onClick = {
                isSelectMode = true
                selectedIds = emptySet()
              },
              modifier = Modifier.testTag("pv_select_mode_button")
            ) {
              Text(
                text = "Select",
                color = palette.accent,
                fontWeight = FontWeight.SemiBold
              )
            }
          }
        }
      }

      if (isImporting) {
        Surface(
          color = palette.accent.copy(alpha = 0.14f),
          border = BorderStroke(0.75.dp, palette.accent.copy(alpha = 0.4f)),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            CircularProgressIndicator(
              color = palette.accent,
              strokeWidth = 2.dp,
              modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              "Encrypting & generating vault thumbnail…",
              style = MaterialTheme.typography.bodySmall,
              color = TextPrimary
            )
          }
        }
      }

      val tabs = listOf(
        "Media (${state.media.size})",
        "Notes (${state.notes.size})",
        "Links (${state.bookmarks.size})"
      )
      TabRow(
        selectedTabIndex = activeTab,
        containerColor = Color.Transparent,
        contentColor = palette.accent,
        indicator = { positions ->
          SecondaryIndicator(
            modifier = Modifier.tabIndicatorOffset(positions[activeTab]),
            color = palette.accent
          )
        }
      ) {
        tabs.forEachIndexed { idx, label ->
          Tab(
            selected = activeTab == idx,
            onClick = { activeTab = idx },
            text = {
              Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = if (activeTab == idx) palette.accent else TextSecondary
              )
            },
            modifier = Modifier.testTag("pv_tab_$idx")
          )
        }
      }

      when (activeTab) {
        0 -> {
          if (state.media.isEmpty()) {
            VaultEmptyState(
              icon = Icons.Rounded.PhotoLibrary,
              title = "No Hidden Media",
              subtitle = "Import photos or videos to encrypt them inside VaultChat and remove the originals from your phone's Gallery. Restore them anytime with one tap."
            )
          } else {
            LazyVerticalGrid(
              columns = GridCells.Fixed(3),
              contentPadding = PaddingValues(
                start = 14.dp,
                end = 14.dp,
                top = 14.dp,
                bottom = if (isSelectMode) 128.dp else 96.dp
              ),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxSize()
            ) {
              items(state.media, key = { it.id }) { item ->
                val isSelected = item.id in selectedIds
                VaultMediaTile(
                  item = item,
                  isSelectMode = isSelectMode,
                  isSelected = isSelected,
                  loadBitmap = { loadBitmap(item, false) },
                  onClick = {
                    if (isSelectMode) {
                      selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                    } else {
                      viewerItem = item
                    }
                  },
                  onLongClick = {
                    isSelectMode = true
                    selectedIds = selectedIds + item.id
                  }
                )
              }
            }
          }
        }

        1 -> {
          if (state.notes.isEmpty()) {
            VaultEmptyState(
              icon = Icons.Rounded.Description,
              title = "No Private Notes",
              subtitle = "Store passwords, recovery words, or personal thoughts sealed with AES-256-GCM."
            )
          } else {
            LazyColumn(
              contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 96.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.fillMaxSize()
            ) {
              items(state.notes, key = { it.id }) { note ->
                VaultNoteCard(
                  note = note,
                  onEdit = {
                    editingNote = note
                    showNoteEditor = true
                  },
                  onDelete = { onDeleteNote(note.id) }
                )
              }
            }
          }
        }

        else -> {
          if (state.bookmarks.isEmpty()) {
            VaultEmptyState(
              icon = Icons.Rounded.Bookmark,
              title = "No Private Bookmarks",
              subtitle = "Keep sensitive http/https web links hidden inside your encrypted vault."
            )
          } else {
            LazyColumn(
              contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 96.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.fillMaxSize()
            ) {
              items(state.bookmarks, key = { it.id }) { bm ->
                VaultBookmarkCard(
                  bookmark = bm,
                  onOpen = {
                    runCatching {
                      if (!PersonalVaultState.isSafeWebUrl(bm.url)) {
                        error("Unsafe link blocked")
                      }
                      context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(bm.url)))
                    }.onFailure {
                      onShowToast("Could not open link safely")
                    }
                  },
                  onDelete = { onDeleteBookmark(bm.id) }
                )
              }
            }
          }
        }
      }
    }

    if (isSelectMode && activeTab == 0) {
      Surface(
        color = palette.surfaceElevated.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, palette.glassBorder),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .navigationBarsPadding()
          .testTag("pv_bulk_action_bar")
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          if (isBulkRestoring) {
            val (doneCount, totalCount) = bulkRestoreProgress
            val progressFrac = if (totalCount > 0) doneCount.toFloat() / totalCount.toFloat() else 0f
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = "Restoring $doneCount / $totalCount to Gallery…",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                color = VaultEmerald
              )
              LinearProgressIndicator(
                progress = { progressFrac },
                color = VaultEmerald,
                trackColor = palette.voidBg,
                modifier = Modifier
                  .fillMaxWidth()
                  .height(6.dp)
                  .clip(CircleShape)
              )
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Button(
              enabled = selectedIds.isNotEmpty() && !isBulkRestoring,
              onClick = {
                val chosen = state.media.filter { it.id in selectedIds }
                if (chosen.isNotEmpty()) {
                  isBulkRestoring = true
                  bulkRestoreProgress = 0 to chosen.size
                  onRestoreMediaBulk(
                    chosen,
                    { done, total -> bulkRestoreProgress = done to total },
                    { _, _ ->
                      isBulkRestoring = false
                      isSelectMode = false
                      selectedIds = emptySet()
                    }
                  )
                }
              },
              colors = ButtonDefaults.buttonColors(
                containerColor = VaultEmerald,
                contentColor = ObsidianVoid
              ),
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier
                .weight(1.35f)
                .height(48.dp)
                .testTag("pv_bulk_restore_button")
            ) {
              Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "Restore (${selectedIds.size})",
                maxLines = 1,
                fontWeight = FontWeight.SemiBold
              )
            }
            OutlinedButton(
              enabled = selectedIds.isNotEmpty() && !isBulkRestoring,
              onClick = { showBulkDeleteConfirm = true },
              border = BorderStroke(1.dp, VaultCrimson.copy(alpha = 0.7f)),
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("pv_bulk_delete_button")
            ) {
              Icon(
                Icons.Rounded.DeleteForever,
                contentDescription = null,
                tint = VaultCrimson,
                modifier = Modifier.size(18.dp)
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "Delete (${selectedIds.size})",
                color = VaultCrimson,
                maxLines = 1,
                fontWeight = FontWeight.SemiBold
              )
            }
          }
        }
      }
    } else {
      FloatingActionButton(
        onClick = {
          when (activeTab) {
            0 -> showMediaChoice = true
            1 -> {
              editingNote = null
              showNoteEditor = true
            }
            else -> showBookmarkDialog = true
          }
        },
        containerColor = palette.accent,
        contentColor = ObsidianVoid,
        shape = CircleShape,
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .padding(end = 22.dp, bottom = 26.dp)
          .testTag("pv_fab_add")
      ) {
        Icon(Icons.Rounded.Add, contentDescription = "Add encrypted item")
      }
    }
  }

  if (showBulkDeleteConfirm) {
    val count = selectedIds.size
    AlertDialog(
      onDismissRequest = { showBulkDeleteConfirm = false },
      containerColor = palette.surfaceElevated,
      title = { Text("Delete $count vault item${if (count == 1) "" else "s"}?", color = TextPrimary) },
      text = {
        Text(
          "Selected encrypted copies will be shredded from your Personal Vault permanently. Export to Gallery first if you want to keep them.",
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            showBulkDeleteConfirm = false
            onDeleteMediaBulk(selectedIds)
            selectedIds = emptySet()
            isSelectMode = false
          },
          modifier = Modifier.testTag("pv_bulk_delete_confirm")
        ) {
          Text("Shred Permanently", color = VaultCrimson, fontWeight = FontWeight.SemiBold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showBulkDeleteConfirm = false }) {
          Text("Cancel", color = TextSecondary)
        }
      }
    )
  }

  if (showMediaChoice) {
    AlertDialog(
      onDismissRequest = { showMediaChoice = false },
      containerColor = palette.surfaceElevated,
      title = { Text("Hide Photo or Video", color = TextPrimary) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            "Saves an encrypted copy with an instant thumbnail inside VaultChat, then asks Android to delete the original from your Gallery (Android 11+).",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
          )
          Surface(
            onClick = {
              onSuppressAutoLock()
              photoPicker.launch("image/*", "photo picker")
              showMediaChoice = false
            },
            shape = RoundedCornerShape(12.dp),
            color = palette.accent.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth().testTag("pv_import_photo")
          ) {
            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = palette.accent)
              Spacer(modifier = Modifier.width(12.dp))
              Text("Hide Photo", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            }
          }
          Surface(
            onClick = {
              onSuppressAutoLock()
              videoPicker.launch("video/*", "video picker")
              showMediaChoice = false
            },
            shape = RoundedCornerShape(12.dp),
            color = palette.voidBg.copy(alpha = 0.6f),
            border = BorderStroke(1.dp, palette.glassBorder),
            modifier = Modifier.fillMaxWidth().testTag("pv_import_video")
          ) {
            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Rounded.Videocam, contentDescription = null, tint = palette.accent)
              Spacer(modifier = Modifier.width(12.dp))
              Text("Hide Video", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showMediaChoice = false }) {
          Text("Cancel", color = TextSecondary)
        }
      }
    )
  }

  viewerItem?.let { item ->
    VaultMediaViewerDialog(
      item = item,
      loadFullBitmap = { loadBitmap(item, true) },
      onDecryptVideoToTempFile = { onProgress -> onDecryptVideoToTempFile(item, onProgress) },
      onShredTempFile = onShredTempFile,
      onRestoreToGallery = { onDone -> onRestoreMediaToGallery(item, onDone) },
      onDelete = {
        viewerItem = null
        onDeleteMedia(item.id)
      },
      onDismiss = { viewerItem = null }
    )
  }

  if (showNoteEditor) {
    NoteEditorDialog(
      existing = editingNote,
      onDismiss = { showNoteEditor = false },
      onSave = { title, body ->
        onUpsertNote(editingNote?.id, title, body)
        showNoteEditor = false
      }
    )
  }

  if (showBookmarkDialog) {
    BookmarkEditorDialog(
      onDismiss = { showBookmarkDialog = false },
      onSave = { title, url, onDone ->
        onAddBookmark(title, url) { ok ->
          if (ok) showBookmarkDialog = false
          onDone(ok)
        }
      }
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VaultMediaTile(
  item: PersonalVaultMedia,
  isSelectMode: Boolean,
  isSelected: Boolean,
  loadBitmap: suspend () -> Bitmap?,
  onClick: () -> Unit,
  onLongClick: () -> Unit
) {
  val palette = VaultTheme.palette
  var thumb by remember(item.id) { mutableStateOf<Bitmap?>(null) }
  LaunchedEffect(item.id) {
    thumb = loadBitmap()
  }

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = palette.surfaceElevated.copy(alpha = 0.7f),
    border = BorderStroke(
      width = if (isSelected) 2.2.dp else 0.75.dp,
      color = if (isSelected) VaultEmerald else palette.glassBorder
    ),
    modifier = Modifier
      .aspectRatio(1f)
      .clip(RoundedCornerShape(12.dp))
      .combinedClickable(
        onClick = onClick,
        onLongClick = onLongClick
      )
      .testTag("pv_media_tile_${item.id}")
  ) {
    Box(contentAlignment = Alignment.Center) {
      val bmp = thumb
      if (bmp != null) {
        Image(
          bitmap = bmp.asImageBitmap(),
          contentDescription = item.displayName,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize()
        )
        if (item.isVideo) {
          Box(
            modifier = Modifier
              .size(34.dp)
              .clip(CircleShape)
              .background(Color.Black.copy(alpha = 0.58f)),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = Icons.Rounded.PlayCircle,
              contentDescription = "Play encrypted video",
              tint = Color.White,
              modifier = Modifier.size(22.dp)
            )
          }
        }
      } else {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Icon(
            imageVector = if (item.isVideo) Icons.Rounded.PlayCircle else Icons.Rounded.Lock,
            contentDescription = item.displayName,
            tint = palette.accent,
            modifier = Modifier.size(30.dp)
          )
          if (item.isVideo) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              "VIDEO",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
              color = TextSecondary
            )
          }
        }
      }
      if (isSelected) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(VaultEmerald.copy(alpha = 0.16f))
        )
      }
      if (isSelectMode) {
        Box(
          modifier = Modifier
            .align(Alignment.TopStart)
            .padding(6.dp)
            .size(24.dp)
            .clip(CircleShape)
            .background(if (isSelected) ObsidianVoid else Color.Black.copy(alpha = 0.48f))
            .border(
              width = if (isSelected) 0.dp else 1.5.dp,
              color = if (isSelected) Color.Transparent else Color.White.copy(alpha = 0.85f),
              shape = CircleShape
            ),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = if (isSelected) "Selected" else "Not selected",
            tint = if (isSelected) VaultEmerald else Color.White,
            modifier = Modifier.size(22.dp)
          )
        }
      }
      // Subtle encrypted lock badge corner
      Box(
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .padding(5.dp)
          .clip(CircleShape)
          .background(Color.Black.copy(alpha = 0.55f))
          .padding(3.dp)
      ) {
        Icon(
          imageVector = Icons.Rounded.Lock,
          contentDescription = null,
          tint = VaultEmerald,
          modifier = Modifier.size(11.dp)
        )
      }
    }
  }
}

@Composable
private fun VaultMediaViewerDialog(
  item: PersonalVaultMedia,
  loadFullBitmap: suspend () -> Bitmap?,
  onDecryptVideoToTempFile: suspend (((Float) -> Unit)?) -> Result<File>,
  onShredTempFile: (File?) -> Unit,
  onRestoreToGallery: ((Boolean) -> Unit) -> Unit,
  onDelete: () -> Unit,
  onDismiss: () -> Unit
) {
  val palette = VaultTheme.palette
  var bitmap by remember(item.id) { mutableStateOf<Bitmap?>(null) }
  var tempVideoFile by remember(item.id) { mutableStateOf<File?>(null) }
  var videoError by remember(item.id) { mutableStateOf<String?>(null) }
  var isLoading by remember(item.id) { mutableStateOf(true) }
  var decryptProgress by remember(item.id) { mutableFloatStateOf(0f) }
  var showPct by remember(item.id) { mutableStateOf(false) }
  var isRestoring by remember(item.id) { mutableStateOf(false) }

  var scale by remember(item.id) { mutableFloatStateOf(1f) }
  var offset by remember(item.id) { mutableStateOf(Offset.Zero) }

  val latestShred by rememberUpdatedState(onShredTempFile)

  LaunchedEffect(isLoading) {
    if (isLoading) {
      showPct = false
      kotlinx.coroutines.delay(1_000L)
      if (isLoading) showPct = true
    } else {
      showPct = false
    }
  }

  LaunchedEffect(item.id) {
    isLoading = true
    decryptProgress = 0f
    videoError = null
    if (item.isVideo) {
      val res = onDecryptVideoToTempFile { p -> decryptProgress = p }
      res.onSuccess { tempVideoFile = it }
        .onFailure { videoError = it.message ?: "Unable to decrypt video" }
    } else {
      bitmap = loadFullBitmap()
    }
    isLoading = false
  }

  DisposableEffect(item.id) {
    onDispose {
      tempVideoFile?.let { latestShred(it) }
      tempVideoFile = null
    }
  }

  Dialog(
    onDismissRequest = {
      tempVideoFile?.let { latestShred(it) }
      tempVideoFile = null
      onDismiss()
    },
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color.Black)
        .windowInsetsPadding(WindowInsets.statusBars)
        .navigationBarsPadding()
        .testTag("pv_media_viewer")
    ) {
      Box(modifier = Modifier.fillMaxSize().padding(top = 56.dp, bottom = 76.dp), contentAlignment = Alignment.Center) {
        when {
          isLoading -> {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
              if (item.isVideo && showPct && decryptProgress > 0f) {
                CircularProgressIndicator(
                  progress = { decryptProgress.coerceIn(0f, 1f) },
                  color = palette.accent,
                  trackColor = Color.White.copy(alpha = 0.2f)
                )
                Text(
                  "Decrypting ${(decryptProgress * 100).toInt().coerceIn(0, 100)}%…",
                  style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                  color = TextPrimary
                )
              } else {
                CircularProgressIndicator(color = palette.accent)
                Text(
                  if (item.isVideo) "Decrypting video…" else "Decrypting photo…",
                  style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                  color = TextSecondary
                )
              }
            }
          }
          item.isVideo && videoError != null -> {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Rounded.Videocam, contentDescription = null, tint = VaultAmber, modifier = Modifier.size(38.dp))
              Text(videoError.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            }
          }
          item.isVideo && tempVideoFile != null -> {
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
                    videoError = "Playback failed for this format"
                    true
                  }
                }
              },
              modifier = Modifier.fillMaxWidth()
            )
          }
          bitmap != null -> {
            val bmp = bitmap ?: return@Box
            Image(
              bitmap = bmp.asImageBitmap(),
              contentDescription = item.displayName,
              contentScale = ContentScale.Fit,
              modifier = Modifier
                .fillMaxSize()
                .pointerInput(item.id) {
                  detectTransformGestures { _, pan, zoom, _ ->
                    val next = (scale * zoom).coerceIn(1f, 4f)
                    scale = next
                    offset = if (next > 1f) offset + pan else Offset.Zero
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
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Icon(Icons.Rounded.Lock, contentDescription = null, tint = VaultEmerald, modifier = Modifier.size(44.dp))
              Spacer(modifier = Modifier.height(8.dp))
              Text("Unable to decrypt item", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
          }
        }
      }

      // Top Header Bar with Quick Download / Restore Icon, Shred & Close
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .align(Alignment.TopCenter)
          .background(Color.Black.copy(alpha = 0.65f))
          .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          item.displayName,
          color = TextPrimary,
          style = MaterialTheme.typography.titleSmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f).padding(start = 6.dp)
        )
        IconButton(
          enabled = !isRestoring,
          onClick = {
            isRestoring = true
            onRestoreToGallery { isRestoring = false }
          },
          modifier = Modifier.testTag("pv_restore_download_icon")
        ) {
          Icon(
            Icons.Rounded.Download,
            contentDescription = "Restore to Gallery",
            tint = if (isRestoring) TextTertiary else VaultEmerald
          )
        }
        IconButton(onClick = onDelete, modifier = Modifier.testTag("pv_shred_item_icon")) {
          Icon(Icons.Rounded.DeleteForever, contentDescription = "Shred item", tint = VaultCrimson)
        }
        IconButton(
          onClick = {
            tempVideoFile?.let { latestShred(it) }
            tempVideoFile = null
            onDismiss()
          },
          modifier = Modifier.testTag("pv_close_viewer_icon")
        ) {
          Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextPrimary)
        }
      }

      // Prominent Bottom Restore / Export to Gallery Action Button
      Surface(
        color = Color.Black.copy(alpha = 0.72f),
        modifier = Modifier
          .fillMaxWidth()
          .align(Alignment.BottomCenter)
          .padding(horizontal = 16.dp, vertical = 12.dp)
      ) {
        Button(
          enabled = !isRestoring,
          onClick = {
            isRestoring = true
            onRestoreToGallery { isRestoring = false }
          },
          colors = ButtonDefaults.buttonColors(
            containerColor = VaultEmerald,
            contentColor = ObsidianVoid
          ),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .testTag("pv_restore_to_gallery_button")
        ) {
          if (isRestoring) {
            CircularProgressIndicator(
              color = ObsidianVoid,
              strokeWidth = 2.dp,
              modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Restoring to Gallery…", fontWeight = FontWeight.SemiBold)
          } else {
            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              "Restore / Export to Gallery",
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
            )
          }
        }
      }
    }
  }
}

@Composable
private fun VaultNoteCard(
  note: PersonalVaultNote,
  onEdit: () -> Unit,
  onDelete: () -> Unit
) {
  val dateLabel = remember(note.updatedAt) {
    SimpleDateFormat("MMM d · HH:mm", Locale.getDefault()).format(Date(note.updatedAt))
  }
  ObsidianGlassCard(
    shape = RoundedCornerShape(16.dp),
    modifier = Modifier.fillMaxWidth().clickable(onClick = onEdit)
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      verticalAlignment = Alignment.Top
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(note.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (note.body.isNotBlank()) {
          Spacer(modifier = Modifier.height(4.dp))
          Text(note.body, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(dateLabel, style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily), color = TextTertiary)
      }
      IconButton(onClick = onDelete) {
        Icon(Icons.Rounded.DeleteForever, contentDescription = "Delete note", tint = VaultCrimson.copy(alpha = 0.85f))
      }
    }
  }
}

@Composable
private fun VaultBookmarkCard(
  bookmark: PersonalVaultBookmark,
  onOpen: () -> Unit,
  onDelete: () -> Unit
) {
  val palette = VaultTheme.palette
  ObsidianGlassCard(
    shape = RoundedCornerShape(16.dp),
    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen)
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(bookmark.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(bookmark.url, style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily), color = TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
      IconButton(onClick = onOpen) {
        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open link", tint = palette.accent)
      }
      IconButton(onClick = onDelete) {
        Icon(Icons.Rounded.DeleteForever, contentDescription = "Delete bookmark", tint = VaultCrimson.copy(alpha = 0.85f))
      }
    }
  }
}

@Composable
private fun VaultEmptyState(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  subtitle: String
) {
  Column(
    modifier = Modifier.fillMaxSize().padding(32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    Icon(icon, contentDescription = null, tint = TextTertiary, modifier = Modifier.size(48.dp))
    Spacer(modifier = Modifier.height(14.dp))
    Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = TextPrimary)
    Spacer(modifier = Modifier.height(6.dp))
    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
  }
}

@Composable
private fun NoteEditorDialog(
  existing: PersonalVaultNote?,
  onDismiss: () -> Unit,
  onSave: (String, String) -> Unit
) {
  val palette = VaultTheme.palette
  var title by remember { mutableStateOf(existing?.title.orEmpty()) }
  var body by remember { mutableStateOf(existing?.body.orEmpty()) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = palette.surfaceElevated,
    title = { Text(if (existing == null) "New Encrypted Note" else "Edit Encrypted Note", color = TextPrimary) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("Title") },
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
        OutlinedTextField(
          value = body,
          onValueChange = { body = it },
          label = { Text("Encrypted content") },
          minLines = 4,
          maxLines = 8,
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
    },
    confirmButton = {
      TextButton(onClick = { onSave(title, body) }) {
        Text("Save", color = palette.accent)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel", color = TextSecondary)
      }
    }
  )
}

@Composable
private fun BookmarkEditorDialog(
  onDismiss: () -> Unit,
  onSave: (String, String, (Boolean) -> Unit) -> Unit
) {
  val palette = VaultTheme.palette
  var title by remember { mutableStateOf("") }
  var url by remember { mutableStateOf("") }
  var error by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = palette.surfaceElevated,
    title = { Text("Add Private Bookmark", color = TextPrimary) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("Label (optional)") },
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
        OutlinedTextField(
          value = url,
          onValueChange = { url = it; error = null },
          label = { Text("https://example.com") },
          singleLine = true,
          isError = error != null,
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = palette.accent,
            unfocusedBorderColor = palette.glassBorder,
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary
          ),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth()
        )
        if (error != null) {
          Text(error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = VaultCrimson)
        }
      }
    },
    confirmButton = {
      TextButton(onClick = {
        onSave(title, url) { ok ->
          if (!ok) error = "Enter a valid http:// or https:// URL"
        }
      }) {
        Text("Save", color = palette.accent)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel", color = TextSecondary)
      }
    }
  )
}
