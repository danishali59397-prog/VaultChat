package com.example.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.net.Uri
import com.example.domain.model.StickerBorderStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * Off-main-thread photo-to-sticker cropper and border compositor.
 * Outputs compact 512x512 rounded PNG bytes ready for immediate AES-256-GCM encryption.
 */
object StickerProcessor {

  private const val OUTPUT_SIZE = 512
  private const val MAX_INPUT_BYTES = 12 * 1024 * 1024

  suspend fun createStickerFromUri(
    context: Context,
    uri: Uri,
    borderStyle: StickerBorderStyle
  ): Result<ByteArray> = withContext(Dispatchers.IO) {
    runCatching {
      val rawBytes = context.contentResolver.openInputStream(uri)?.use { input ->
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8 * 1024)
        var total = 0
        while (true) {
          val read = input.read(buf)
          if (read <= 0) break
          total += read
          if (total > MAX_INPUT_BYTES) throw IllegalArgumentException("Source image too large")
          out.write(buf, 0, read)
        }
        out.toByteArray()
      } ?: error("Cannot read selected image")

      val decoded = decodeSampledBitmap(rawBytes, OUTPUT_SIZE * 2)
      rawBytes.fill(0)
      requireNotNull(decoded) { "Unsupported image format" }

      val cropped = renderRoundedSticker(decoded, borderStyle)
      decoded.recycle()

      val pngOut = ByteArrayOutputStream()
      cropped.compress(Bitmap.CompressFormat.PNG, 92, pngOut)
      cropped.recycle()
      pngOut.toByteArray()
    }
  }

  private fun decodeSampledBitmap(data: ByteArray, targetSize: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
    var inSample = 1
    while (bounds.outWidth / inSample > targetSize || bounds.outHeight / inSample > targetSize) {
      inSample *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = inSample }
    return BitmapFactory.decodeByteArray(data, 0, data.size, opts)
  }

  fun renderRoundedSticker(source: Bitmap, style: StickerBorderStyle): Bitmap {
    val size = OUTPUT_SIZE
    val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    val padding = 20f
    val cornerRadius = 86f
    val rect = RectF(padding, padding, size - padding, size - padding)

    // Clip rounded square sticker silhouette
    val clipPath = Path().apply {
      addRoundRect(rect, cornerRadius, cornerRadius, Path.Direction.CW)
    }

    canvas.save()
    canvas.clipPath(clipPath)

    // Center-crop source bitmap
    val minSide = minOf(source.width, source.height)
    val srcX = (source.width - minSide) / 2
    val srcY = (source.height - minSide) / 2
    val srcSquare = Bitmap.createBitmap(source, srcX, srcY, minSide, minSide)
    val scaled = Bitmap.createScaledBitmap(srcSquare, size, size, true)
    if (srcSquare !== source) srcSquare.recycle()
    canvas.drawBitmap(scaled, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    scaled.recycle()
    canvas.restore()

    // Crisp Obsidian Glass outer border frame
    val borderColor = when (style) {
      StickerBorderStyle.CYAN_GLOW -> 0xFF2EE6D6.toInt()
      StickerBorderStyle.EMERALD_RING -> 0xFF34D399.toInt()
      StickerBorderStyle.OBSIDIAN_EDGE -> 0xFFEAF0F7.toInt()
      StickerBorderStyle.AMBER_GOLD -> 0xFFF5B041.toInt()
    }
    val outerShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      this.style = Paint.Style.STROKE
      strokeWidth = 22f
      color = 0x9907090D.toInt()
    }
    canvas.drawRoundRect(rect, cornerRadius, cornerRadius, outerShadow)

    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      this.style = Paint.Style.STROKE
      strokeWidth = 11f
      color = borderColor
    }
    canvas.drawRoundRect(rect, cornerRadius, cornerRadius, strokePaint)
    return output
  }
}
