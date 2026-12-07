package com.oni3xe.cybrsms.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream

internal fun readCapped(stream: InputStream, max: Int): ByteArray? {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(8192)
    var total = 0
    while (true) {
        val n = stream.read(buf)
        if (n < 0) break
        total += n
        if (total > max) return null
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}

/** Downscale and JPEG-compress [bytes] until the encoded size fits [budget]. */
object MmsBitmap {
    private const val MAX_EDGE = 1600

    fun compress(bytes: ByteArray, budget: Int): ByteArray {
        val decoded = decode(bytes) ?: return if (bytes.size <= budget) bytes else ByteArray(0)
        var current = decoded
        try {
            val plan = MmsImageBudget.fit(current.width, current.height, budget)
            current = scale(current, plan.width, plan.height)
            var quality = plan.quality
            var encoded = jpeg(current, quality)
            var spins = 0
            while (encoded.size > budget && spins < 10 && current.width > 16 && current.height > 16) {
                spins++
                if (quality > 45) {
                    quality -= 8
                } else {
                    current = scale(current, (current.width * 4) / 5, (current.height * 4) / 5)
                    quality = 70
                }
                encoded = jpeg(current, quality)
            }
            return encoded
        } finally {
            if (!current.isRecycled) current.recycle()
        }
    }

    /** Decode for display. Pixels stay as the decoder produced them; Compose scales the result. */
    fun decodeUntouched(bytes: ByteArray): Bitmap? {
        if (bytes.isEmpty()) return null
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample(bounds.outWidth, bounds.outHeight)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        val orientation = runCatching {
            ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        return orient(bitmap, orientation)
    }

    private fun sample(width: Int, height: Int): Int {
        var size = 1
        while (width / size > MAX_EDGE * 2 || height / size > MAX_EDGE * 2) size *= 2
        return size
    }

    private fun orient(src: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return src
        }
        val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
        if (out != src) src.recycle()
        return out
    }

    private fun scale(src: Bitmap, width: Int, height: Int): Bitmap {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        if (src.width == w && src.height == h) return src
        val out = Bitmap.createScaledBitmap(src, w, h, true)
        if (out != src) src.recycle()
        return out
    }

    private fun jpeg(bitmap: Bitmap, quality: Int): ByteArray {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(30, 95), stream)
        return stream.toByteArray()
    }
}
