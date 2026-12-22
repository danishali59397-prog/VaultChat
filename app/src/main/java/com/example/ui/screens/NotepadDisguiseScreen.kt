package com.example.ui.screens

import android.content.Context
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private data class DisguiseNote(
  val id: String,
  val title: String,
  val body: String,
  val updatedAt: Long
)

private val NotesBg = Color(0xFF0C0E12)
private val NotesCard = Color(0xFF151820)
private val NotesCardBorder = Color(0xFF242A36)
private val NotesAccent = Color(0xFFF2C94C)
private val NotesText = Color(0xFFF4F6F9)
private val NotesMuted = Color(0xFF8C95A5)

private const val NOTES_PREFS_NAME = "vaultchat_disguise_notes"
private const val NOTES_PREFS_KEY = "items_json"

private fun defaultDisguiseNotes(): List<DisguiseNote> {
  val now = System.currentTimeMillis()
  return listOf(
    DisguiseNote(
      id = "default_grocery",
      title = "Grocery List",
      body = "• Milk & eggs\n• Whole wheat bread\n• Fresh tomatoes\n• Coffee beans\n• Olive oil",
      updatedAt = now - 3_600_000L * 4
    ),
    DisguiseNote(
      id = "default_reminders",
      title = "Quick Reminders",
      body = "• Call dentist before Friday\n• Pick up dry cleaning\n• Renew electricity bill",
      updatedAt = now - 86_400_000L
    ),
    DisguiseNote(
      id = "default_weekend",
      title = "Weekend Plan",
      body = "• Morning walk at the park\n• Organize desk cables\n• Read two chapters",
      updatedAt = now - 86_400_000L * 2
    )
  )
}

private fun loadDisguiseNotes(context: Context): List<DisguiseNote> {
  val prefs = context.applicationContext.getSharedPreferences(NOTES_PREFS_NAME, Context.MODE_PRIVATE)
  val raw = prefs.getString(NOTES_PREFS_KEY, null) ?: return defaultDisguiseNotes()
  return runCatching {
    val arr = JSONArray(raw)
    buildList {
      for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        add(
          DisguiseNote(
            id = o.optString("id"),
            title = o.optString("title", "Untitled"),
            body = o.optString("body", ""),
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
          )
        )
      }
    }.ifEmpty { defaultDisguiseNotes() }
  }.getOrDefault(defaultDisguiseNotes())
}

private fun saveDisguiseNotes(context: Context, notes: List<DisguiseNote>) {
  val arr = JSONArray()
  notes.forEach { note ->
    arr.put(
      JSONObject().apply {
        put("id", note.id)
        put("title", note.title)
        put("body", note.body)
        put("updatedAt", note.updatedAt)
      }
    )
  }
  context.applicationContext
    .getSharedPreferences(NOTES_PREFS_NAME, Context.MODE_PRIVATE)
    .edit()
    .putString(NOTES_PREFS_KEY, arr.toString())
    .apply()
}

/**
 * Genuine dark Notepad / Notes disguise with harmless local notes, search, and full editor.
 * Stealth unlocks (zero hints, zero error messages):
 *  - Typing Real PIN, Decoy PIN, or Panic Code into "Search notes…" triggers immediately and clears search.
 *  - Inside any note editor, entering a 4–8 digit PIN alone or tapping Save checks & clears without saving the PIN text.
 */
@Composable
fun NotepadDisguiseScreen(
  panicWipeEnabled: Boolean,
  onSubmitSecretCode: (digits: String, onMatched: () -> Unit, onNotSecret: () -> Unit) -> Unit,
  onTriggerPanicWipe: () -> Unit,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val view = LocalView.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val focusManager = LocalFocusManager.current

  var notes by remember { mutableStateOf(loadDisguiseNotes(context)) }
  var searchQuery by remember { mutableStateOf("") }
  var editingNoteId by remember { mutableStateOf<String?>(null) }
  var isCreatingNote by remember { mutableStateOf(false) }
  var draftTitle by remember { mutableStateOf("") }
  var draftBody by remember { mutableStateOf("") }

  var headerTapCount by remember { mutableIntStateOf(0) }
  var lastHeaderTapMs by remember { mutableLongStateOf(0L) }

  val isEditorOpen = isCreatingNote || editingNoteId != null

  fun clearEditorAndClose() {
    draftTitle = ""
    draftBody = ""
    editingNoteId = null
    isCreatingNote = false
  }

  DisposableEffect(Unit) {
    onDispose {
      searchQuery = ""
      clearEditorAndClose()
    }
  }

  fun persistNoteLocally() {
    val cleanTitle = draftTitle.trim().ifEmpty { "Untitled" }
    val cleanBody = draftBody.trimEnd()
    if (cleanTitle == "Untitled" && cleanBody.isBlank()) {
      clearEditorAndClose()
      return
    }
    val now = System.currentTimeMillis()
    val updated = if (editingNoteId != null) {
      notes.map {
        if (it.id == editingNoteId) it.copy(title = cleanTitle, body = cleanBody, updatedAt = now) else it
      }.sortedByDescending { it.updatedAt }
    } else {
      listOf(DisguiseNote(UUID.randomUUID().toString(), cleanTitle, cleanBody, now)) + notes
    }
    notes = updated
    saveDisguiseNotes(context, updated)
    clearEditorAndClose()
  }

  fun onSaveFromEditor() {
    val trimmedBody = draftBody.trim()
    val trimmedTitle = draftTitle.trim()
    val trailingLine = trimmedBody.lineSequence().lastOrNull()?.trim().orEmpty()
    val candidate = when {
      trimmedBody.length in 4..8 && trimmedBody.all(Char::isDigit) -> trimmedBody
      trimmedTitle.length in 4..8 && trimmedTitle.all(Char::isDigit) -> trimmedTitle
      trailingLine.length in 4..8 && trailingLine.all(Char::isDigit) -> trailingLine
      else -> null
    }
    if (candidate != null) {
      onSubmitSecretCode(
        candidate,
        {
          keyboardController?.hide()
          focusManager.clearFocus(force = true)
          draftTitle = ""
          draftBody = ""
          view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        },
        {
          persistNoteLocally()
        }
      )
    } else {
      persistNoteLocally()
    }
  }

  if (isEditorOpen) {
    BackHandler { clearEditorAndClose() }
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(NotesBg)
      .testTag("notepad_disguise_screen")
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .imePadding()
        .widthIn(max = 560.dp)
        .align(Alignment.Center)
    ) {
      if (isEditorOpen) {
        // Editor Header
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          IconButton(onClick = ::clearEditorAndClose, modifier = Modifier.testTag("notes_editor_back")) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = NotesText)
          }
          Text("Note", style = MaterialTheme.typography.titleMedium, color = NotesMuted)
          IconButton(onClick = ::onSaveFromEditor, modifier = Modifier.testTag("notes_editor_save")) {
            Icon(Icons.Rounded.Check, contentDescription = "Save note", tint = NotesAccent)
          }
        }

        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
          Box(modifier = Modifier.fillMaxWidth()) {
            if (draftTitle.isEmpty()) {
              Text(
                "Title",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                color = NotesMuted
              )
            }
            BasicTextField(
              value = draftTitle,
              onValueChange = { raw ->
                draftTitle = raw
                val trimmed = raw.trim()
                if (trimmed.length in 4..8 && trimmed.all(Char::isDigit)) {
                  onSubmitSecretCode(
                    trimmed,
                    {
                      keyboardController?.hide()
                      focusManager.clearFocus(force = true)
                      draftTitle = ""
                      draftBody = ""
                      view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    },
                    {}
                  )
                }
              },
              singleLine = true,
              textStyle = MaterialTheme.typography.headlineSmall.copy(
                fontWeight = FontWeight.SemiBold,
                color = NotesText
              ),
              cursorBrush = SolidColor(NotesAccent),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("notes_editor_title")
            )
          }

          Spacer(modifier = Modifier.height(14.dp))

          Box(
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f)
          ) {
            if (draftBody.isEmpty()) {
              Text("Start typing…", style = MaterialTheme.typography.bodyLarge, color = NotesMuted)
            }
            BasicTextField(
              value = draftBody,
              onValueChange = { raw ->
                draftBody = raw
                val trimmed = raw.trim()
                if (trimmed.length in 4..8 && trimmed.all(Char::isDigit)) {
                  onSubmitSecretCode(
                    trimmed,
                    {
                      keyboardController?.hide()
                      focusManager.clearFocus(force = true)
                      draftTitle = ""
                      draftBody = ""
                      view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    },
                    {}
                  )
                }
              },
              textStyle = MaterialTheme.typography.bodyLarge.copy(color = NotesText),
              cursorBrush = SolidColor(NotesAccent),
              modifier = Modifier
                .fillMaxSize()
                .testTag("notes_editor_body")
            )
          }
        }
      } else {
        // List Header
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = null
            ) {
              if (panicWipeEnabled) {
                val now = System.currentTimeMillis()
                headerTapCount = if (now - lastHeaderTapMs <= 900L) headerTapCount + 1 else 1
                lastHeaderTapMs = now
                if (headerTapCount >= 5) {
                  headerTapCount = 0
                  view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                  onTriggerPanicWipe()
                }
              }
            }
            .padding(horizontal = 20.dp)
            .testTag("notepad_disguise_header"),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = "Notes",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
            color = NotesText
          )
        }

        // Search Notes Bar
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .height(48.dp),
          shape = RoundedCornerShape(14.dp),
          color = NotesCard,
          border = BorderStroke(1.dp, NotesCardBorder)
        ) {
          Row(
            modifier = Modifier
              .fillMaxSize()
              .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = NotesMuted, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Box(modifier = Modifier.weight(1f)) {
              if (searchQuery.isEmpty()) {
                Text("Search notes…", style = MaterialTheme.typography.bodyMedium, color = NotesMuted)
              }
              BasicTextField(
                value = searchQuery,
                onValueChange = { raw ->
                  searchQuery = raw
                  val trimmed = raw.trim()
                  if (trimmed.length in 4..8 && trimmed.all(Char::isDigit)) {
                    onSubmitSecretCode(
                      trimmed,
                      {
                        keyboardController?.hide()
                        focusManager.clearFocus(force = true)
                        searchQuery = ""
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                      },
                      {}
                    )
                  }
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = NotesText),
                cursorBrush = SolidColor(NotesAccent),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("notes_search_input")
              )
            }
            if (searchQuery.isNotEmpty()) {
              IconButton(onClick = { searchQuery = "" }) {
                Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = NotesMuted, modifier = Modifier.size(18.dp))
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(8.dp))

        val filtered = remember(notes, searchQuery) {
          val q = searchQuery.trim().lowercase()
          if (q.isEmpty()) notes
          else notes.filter {
            it.title.lowercase().contains(q) || it.body.lowercase().contains(q)
          }
        }

        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 96.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          items(filtered, key = { it.id }) { note ->
            Surface(
              onClick = {
                editingNoteId = note.id
                isCreatingNote = false
                draftTitle = note.title
                draftBody = note.body
              },
              shape = RoundedCornerShape(16.dp),
              color = NotesCard,
              border = BorderStroke(1.dp, NotesCardBorder),
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(start = 16.dp, end = 4.dp, top = 14.dp, bottom = 14.dp),
                verticalAlignment = Alignment.Top
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = note.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = NotesText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    text = note.body.replace('\n', ' '),
                    style = MaterialTheme.typography.bodySmall,
                    color = NotesMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                  )
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = formatNoteTimestamp(note.updatedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = NotesMuted.copy(alpha = 0.72f)
                  )
                }
                IconButton(
                  onClick = {
                    val updated = notes.filterNot { it.id == note.id }
                    notes = updated
                    saveDisguiseNotes(context, updated)
                  }
                ) {
                  Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete note", tint = NotesMuted, modifier = Modifier.size(18.dp))
                }
              }
            }
          }
        }
      }
    }

    if (!isEditorOpen) {
      FloatingActionButton(
        onClick = {
          editingNoteId = null
          isCreatingNote = true
          draftTitle = ""
          draftBody = ""
        },
        containerColor = NotesAccent,
        contentColor = Color.Black,
        shape = CircleShape,
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .padding(end = 20.dp, bottom = 20.dp)
          .testTag("notes_fab_new")
      ) {
        Icon(Icons.Rounded.Add, contentDescription = "New note")
      }
    }
  }
}

private fun formatNoteTimestamp(timestampMs: Long): String {
  return SimpleDateFormat("d MMM · HH:mm", Locale.getDefault()).format(Date(timestampMs))
}
