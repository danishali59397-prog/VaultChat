package com.example.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import com.example.core.media.rememberSafeMediaPicker
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import com.example.ui.theme.VaultCrimson
import com.example.ui.theme.VaultEmerald
import com.example.ui.theme.VaultTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PersonalVaultScreen(
  state: PersonalVaultState,
  loadBitmap: suspend (PersonalVaultMedia, Boolean) -> Bitmap?,
  onImportMedia: (Uri, Boolean) -> Unit,
  onDeleteMedia: (String) -> Unit,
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
  var editingNote by remember { mutableStateOf<PersonalVaultNote?>(null) }
  var showNoteEditor by remember { mutableStateOf(false) }
  var showBookmarkDialog by remember { mutableStateOf(false) }

  val photoPicker = rememberSafeMediaPicker(
    onUriSelected = { uri -> onImportMedia(uri, false) },
    onFailure = onShowToast
  )

  val videoPicker = rememberSafeMediaPicker(
    onUriSelected = { uri -> onImportMedia(uri, true) },
    onFailure = onShowToast
  )

  Box(
    modifier = modifier
      .fillMaxSize()
      .windowInsetsPadding(WindowInsets.statusBars)
      .testTag("personal_vault_screen")
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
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
              "AES-256-GCM · Hardware Keystore",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
              color = VaultEmerald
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
              title = "No Encrypted Media",
              subtitle = "Import photos or videos securely using the Android Photo Picker. Encrypted copies live only inside your Vault."
            )
          } else {
            LazyVerticalGrid(
              columns = GridCells.Fixed(3),
              contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 96.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxSize()
            ) {
              items(state.media, key = { it.id }) { item ->
                VaultMediaTile(
                  item = item,
                  loadBitmap = { loadBitmap(item, false) },
                  onClick = { viewerItem = item }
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

  if (showMediaChoice) {
    AlertDialog(
      onDismissRequest = { showMediaChoice = false },
      containerColor = palette.surfaceElevated,
      title = { Text("Import Encrypted Media", color = TextPrimary) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            "Zero storage permissions required. Files are encrypted with AES-256-GCM inside app-private storage.",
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
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = palette.accent)
              Spacer(modifier = Modifier.width(12.dp))
              Text("Import Photo", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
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
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Rounded.Videocam, contentDescription = null, tint = palette.accent)
              Spacer(modifier = Modifier.width(12.dp))
              Text("Import Video", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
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

@Composable
private fun VaultMediaTile(
  item: PersonalVaultMedia,
  loadBitmap: suspend () -> Bitmap?,
  onClick: () -> Unit
) {
  val palette = VaultTheme.palette
  var thumb by remember(item.id) { mutableStateOf<Bitmap?>(null) }
  LaunchedEffect(item.id) {
    if (!item.isVideo) thumb = loadBitmap()
  }

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = palette.surfaceElevated.copy(alpha = 0.7f),
    border = BorderStroke(0.75.dp, palette.glassBorder),
    modifier = Modifier
      .aspectRatio(1f)
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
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
    }
  }
}

@Composable
private fun VaultMediaViewerDialog(
  item: PersonalVaultMedia,
  loadFullBitmap: suspend () -> Bitmap?,
  onDelete: () -> Unit,
  onDismiss: () -> Unit
) {
  var bitmap by remember(item.id) { mutableStateOf<Bitmap?>(null) }
  LaunchedEffect(item.id) {
    if (!item.isVideo) bitmap = loadFullBitmap()
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color.Black.copy(alpha = 0.96f))
        .padding(16.dp)
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .align(Alignment.TopCenter),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          item.displayName,
          color = TextPrimary,
          style = MaterialTheme.typography.titleSmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onDelete) {
          Icon(Icons.Rounded.DeleteForever, contentDescription = "Shred item", tint = VaultCrimson)
        }
        IconButton(onClick = onDismiss) {
          Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextPrimary)
        }
      }

      Box(modifier = Modifier.align(Alignment.Center)) {
        val bmp = bitmap
        if (bmp != null) {
          Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = item.displayName,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().padding(vertical = 56.dp)
          )
        } else {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
              if (item.isVideo) Icons.Rounded.Videocam else Icons.Rounded.Lock,
              contentDescription = null,
              tint = VaultEmerald,
              modifier = Modifier.size(48.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              if (item.isVideo) "Encrypted video sealed (${item.sizeBytes / 1024} KB)" else "Decrypting securely…",
              style = MaterialTheme.typography.bodyMedium,
              color = TextSecondary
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
