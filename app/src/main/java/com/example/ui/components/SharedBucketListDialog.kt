package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.model.BucketListItem
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VaultCrimson
import com.example.ui.theme.VaultEmerald
import com.example.ui.theme.VaultTheme

/**
 * Compact encrypted shared bucket list / notes checklist inside a chat.
 * Persists encrypted per contact and emits encrypted THEME_EVENT sync updates.
 */
@Composable
fun SharedBucketListDialog(
  contactAlias: String,
  items: List<BucketListItem>,
  onAddItem: (String) -> Unit,
  onToggleItem: (String) -> Unit,
  onDeleteItem: (String) -> Unit,
  onDismiss: () -> Unit
) {
  val palette = VaultTheme.palette
  var draftItem by remember { mutableStateOf("") }
  val doneCount = remember(items) { items.count { it.isDone } }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = palette.surfaceElevated,
      border = BorderStroke(1.dp, palette.glassBorder),
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 18.dp)
        .testTag("shared_bucket_list_dialog")
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(
            Icons.Rounded.Checklist,
            contentDescription = null,
            tint = VaultEmerald,
            modifier = Modifier.size(22.dp)
          )
          Spacer(modifier = Modifier.width(8.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Shared Bucket List",
              style = MaterialTheme.typography.titleMedium,
              color = TextPrimary
            )
            Text(
              text = "With $contactAlias · $doneCount/${items.size} done · E2EE",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
              color = TextSecondary
            )
          }
          IconButton(onClick = onDismiss, modifier = Modifier.testTag("bucket_list_close")) {
            Icon(Icons.Rounded.Close, contentDescription = "Close bucket list", tint = TextSecondary)
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          OutlinedTextField(
            value = draftItem,
            onValueChange = { draftItem = it.take(120) },
            placeholder = { Text("Add a movie, trip, or goal…", color = TextTertiary) },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = palette.accent,
              unfocusedBorderColor = palette.glassBorder,
              focusedTextColor = TextPrimary,
              unfocusedTextColor = TextPrimary,
              cursorColor = palette.accent
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .weight(1f)
              .testTag("bucket_list_input")
          )
          Surface(
            onClick = {
              val clean = draftItem.trim()
              if (clean.isNotEmpty()) {
                onAddItem(clean)
                draftItem = ""
              }
            },
            shape = RoundedCornerShape(12.dp),
            color = if (draftItem.isNotBlank()) palette.accent else palette.surface,
            border = BorderStroke(1.dp, if (draftItem.isNotBlank()) palette.accent else palette.glassBorder),
            modifier = Modifier
              .size(48.dp)
              .testTag("bucket_list_add_button")
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.Center
            ) {
              Icon(
                Icons.Rounded.Add,
                contentDescription = "Add item",
                tint = if (draftItem.isNotBlank()) ObsidianVoid else TextTertiary
              )
            }
          }
        }

        if (items.isEmpty()) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = palette.voidBg.copy(alpha = 0.45f),
            border = BorderStroke(0.75.dp, palette.glassBorder),
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              text = "Start a private encrypted checklist together — movies to watch, road trips, or weekend goals.",
              style = MaterialTheme.typography.bodySmall,
              color = TextTertiary,
              modifier = Modifier.padding(16.dp)
            )
          }
        } else {
          LazyColumn(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(max = 300.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            items(items, key = { it.id }) { item ->
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (item.isDone) VaultEmerald.copy(alpha = 0.08f) else palette.voidBg.copy(alpha = 0.5f),
                border = BorderStroke(
                  0.75.dp,
                  if (item.isDone) VaultEmerald.copy(alpha = 0.35f) else palette.glassBorder
                ),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { onToggleItem(item.id) }
                  .testTag("bucket_item_${item.id}")
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Icon(
                    imageVector = if (item.isDone) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = if (item.isDone) "Completed" else "Pending",
                    tint = if (item.isDone) VaultEmerald else TextSecondary,
                    modifier = Modifier.size(20.dp)
                  )
                  Spacer(modifier = Modifier.width(10.dp))
                  Text(
                    text = item.text,
                    style = MaterialTheme.typography.bodyMedium.copy(
                      textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = if (item.isDone) TextTertiary else TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                  )
                  IconButton(
                    onClick = { onDeleteItem(item.id) },
                    modifier = Modifier.testTag("bucket_delete_${item.id}")
                  ) {
                    Icon(
                      Icons.Rounded.DeleteOutline,
                      contentDescription = "Delete bucket item",
                      tint = VaultCrimson.copy(alpha = 0.85f),
                      modifier = Modifier.size(18.dp)
                    )
                  }
                }
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(2.dp))
      }
    }
  }
}
