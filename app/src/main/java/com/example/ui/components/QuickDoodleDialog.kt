package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoFixOff
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VaultAmber
import com.example.ui.theme.VaultCyan
import com.example.ui.theme.VaultTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

private data class DoodleStroke(
  val points: List<Offset>,
  val color: Color,
  val isEraser: Boolean,
  val widthPx: Float
)

/**
 * Super-lightweight Canvas doodle pad (4 colors + eraser + undo + clear).
 * Stores vector strokes in memory (zero bitmap churn while drawing) and exports
 * a small compressed WebP/PNG sticker on [Dispatchers.IO].
 */
@Composable
fun QuickDoodleDialog(
  onDismiss: () -> Unit,
  onSendDoodleBytes: (ByteArray) -> Unit
) {
  val palette = VaultTheme.palette
  val scope = rememberCoroutineScope()
  val doodleColors = remember {
    listOf(
      VaultCyan,
      Color(0xFFFF5C8A),
      VaultAmber,
      Color(0xFFF5F7FA)
    )
  }

  var selectedColor by remember { mutableStateOf(doodleColors.first()) }
  var isEraser by remember { mutableStateOf(false) }
  var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }
  var activePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
  val strokes = remember { mutableStateListOf<DoodleStroke>() }
  var exporting by remember { mutableStateOf(false) }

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
        .testTag("quick_doodle_dialog")
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Quick Doodle Sticker", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text("Draw & send as encrypted WebP sticker", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
          }
          IconButton(onClick = onDismiss) {
            Icon(Icons.Rounded.Close, contentDescription = "Close doodle", tint = TextSecondary)
          }
        }

        // Drawing Surface
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(18.dp))
            .background(ObsidianVoid)
            .border(1.dp, palette.glassBorder, RoundedCornerShape(18.dp))
            .onSizeChanged { canvasSize = it }
            .pointerInput(selectedColor, isEraser) {
              detectDragGestures(
                onDragStart = { offset ->
                  activePoints = listOf(offset)
                },
                onDrag = { change, _ ->
                  change.consume()
                  activePoints = activePoints + change.position
                },
                onDragEnd = {
                  if (activePoints.size >= 2) {
                    strokes.add(
                      DoodleStroke(
                        points = activePoints,
                        color = selectedColor,
                        isEraser = isEraser,
                        widthPx = if (isEraser) 30f else 11f
                      )
                    )
                  }
                  activePoints = emptyList()
                },
                onDragCancel = {
                  activePoints = emptyList()
                }
              )
            }
            .testTag("doodle_canvas")
        ) {
          Canvas(
            modifier = Modifier
              .fillMaxSize()
              .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
          ) {
            fun drawStroke(s: DoodleStroke) {
              if (s.points.size < 2) return
              val p = Path().apply {
                moveTo(s.points.first().x, s.points.first().y)
                for (i in 1 until s.points.size) {
                  lineTo(s.points[i].x, s.points[i].y)
                }
              }
              drawPath(
                path = p,
                color = if (s.isEraser) Color.Transparent else s.color,
                style = Stroke(width = s.widthPx, cap = StrokeCap.Round, join = StrokeJoin.Round),
                blendMode = if (s.isEraser) BlendMode.Clear else BlendMode.SrcOver
              )
            }
            strokes.forEach(::drawStroke)
            if (activePoints.size >= 2) {
              drawStroke(
                DoodleStroke(
                  points = activePoints,
                  color = selectedColor,
                  isEraser = isEraser,
                  widthPx = if (isEraser) 30f else 11f
                )
              )
            }
          }
        }

        // Toolbar: 4 Colors + Eraser + Undo + Clear
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            doodleColors.forEach { color ->
              val selected = !isEraser && selectedColor == color
              Surface(
                onClick = {
                  selectedColor = color
                  isEraser = false
                },
                shape = CircleShape,
                color = color,
                border = BorderStroke(if (selected) 3.dp else 1.dp, if (selected) palette.accent else palette.glassBorder),
                modifier = Modifier.size(34.dp)
              ) {}
            }
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
              onClick = { isEraser = !isEraser },
              modifier = Modifier.testTag("doodle_eraser")
            ) {
              Icon(
                Icons.Rounded.AutoFixOff,
                contentDescription = "Eraser",
                tint = if (isEraser) palette.accent else TextSecondary
              )
            }
            IconButton(
              enabled = strokes.isNotEmpty(),
              onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) },
              modifier = Modifier.testTag("doodle_undo")
            ) {
              Icon(
                Icons.AutoMirrored.Rounded.Undo,
                contentDescription = "Undo stroke",
                tint = if (strokes.isNotEmpty()) TextPrimary else TextSecondary.copy(alpha = 0.4f)
              )
            }
            IconButton(
              enabled = strokes.isNotEmpty(),
              onClick = { strokes.clear() },
              modifier = Modifier.testTag("doodle_clear")
            ) {
              Icon(
                Icons.Rounded.DeleteSweep,
                contentDescription = "Clear canvas",
                tint = if (strokes.isNotEmpty()) TextPrimary else TextSecondary.copy(alpha = 0.4f)
              )
            }
          }
        }

        Button(
          enabled = strokes.isNotEmpty() && !exporting,
          onClick = {
            exporting = true
            val snapshot = strokes.toList()
            val w = canvasSize.width.coerceAtLeast(1)
            val h = canvasSize.height.coerceAtLeast(1)
            scope.launch {
              val bytes = renderDoodleToCompressedBytes(snapshot, w, h)
              exporting = false
              onSendDoodleBytes(bytes)
              onDismiss()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = ObsidianVoid),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("doodle_send_button")
        ) {
          Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(if (exporting) "Encrypting Sticker…" else "Send Doodle Sticker")
        }
      }
    }
  }
}

private suspend fun renderDoodleToCompressedBytes(
  strokes: List<DoodleStroke>,
  srcWidth: Int,
  srcHeight: Int
): ByteArray = withContext(Dispatchers.IO) {
  val outSize = 512
  val bitmap = Bitmap.createBitmap(outSize, outSize, Bitmap.Config.ARGB_8888)
  val canvas = AndroidCanvas(bitmap)
  canvas.drawColor(AndroidColor.TRANSPARENT)

  val scaleX = outSize.toFloat() / srcWidth.toFloat()
  val scaleY = outSize.toFloat() / srcHeight.toFloat()
  val strokeScale = (scaleX + scaleY) / 2f

  val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeCap = Paint.Cap.ROUND
    strokeJoin = Paint.Join.ROUND
  }
  val clearXfer = PorterDuffXfermode(PorterDuff.Mode.CLEAR)

  for (stroke in strokes) {
    if (stroke.points.size < 2) continue
    paint.strokeWidth = stroke.widthPx * strokeScale
    if (stroke.isEraser) {
      paint.xfermode = clearXfer
    } else {
      paint.xfermode = null
      paint.color = stroke.color.toArgb()
    }
    val path = AndroidPath().apply {
      moveTo(stroke.points.first().x * scaleX, stroke.points.first().y * scaleY)
      for (i in 1 until stroke.points.size) {
        lineTo(stroke.points[i].x * scaleX, stroke.points[i].y * scaleY)
      }
    }
    canvas.drawPath(path, paint)
  }

  val buffer = ByteArrayOutputStream()
  val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
    Bitmap.CompressFormat.WEBP_LOSSY
  } else {
    @Suppress("DEPRECATION")
    Bitmap.CompressFormat.WEBP
  }
  val ok = bitmap.compress(format, 84, buffer)
  if (!ok) {
    buffer.reset()
    bitmap.compress(Bitmap.CompressFormat.PNG, 90, buffer)
  }
  bitmap.recycle()
  buffer.toByteArray()
}
