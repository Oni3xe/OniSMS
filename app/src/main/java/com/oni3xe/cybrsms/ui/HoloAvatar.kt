package com.oni3xe.cybrsms.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.oni3xe.chromekit.ChamferShape
import com.oni3xe.chromekit.Tokens
import com.oni3xe.chromekit.theme.CybrTheme
import com.oni3xe.cybrsms.data.PhoneNumbers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Shown when a contact has no photo. The chromekit font, in the theme accent. */
internal const val AVATAR_MARK = "[ X ]"

@Composable
fun HoloAvatar(
    address: String,
    allowContacts: Boolean,
    modifier: Modifier = Modifier,
    edge: Dp = 40.dp,
) {
    val context = LocalContext.current.applicationContext
    // A cached answer (photo or "no photo") is the first frame, so a row scrolling back in neither
    // flickers nor queries the contacts provider again.
    val load by produceState<AvatarLoad>(
        when {
            !allowContacts -> AvatarLoad.Empty
            else -> AvatarImages.cached(address) ?: AvatarLoad.Pending
        },
        address,
        allowContacts,
    ) {
        value = if (!allowContacts) {
            AvatarLoad.Empty
        } else {
            AvatarImages.cached(address) ?: withContext(Dispatchers.IO) {
                AvatarImages.load(context, address)
            }
        }
    }
    val shape = ChamferShape(Tokens.Shape.CHAMFER_DP.dp)
    val colors = CybrTheme.tokens.colors
    val frame = load
    Box(
        modifier
            .size(edge)
            .clip(shape)
            .background(colors.surface2)
            .border(Tokens.Shape.BORDER_DP.dp, colors.redDim, shape),
        contentAlignment = Alignment.Center,
    ) {
        when (frame) {
            is AvatarLoad.Photo -> ContactPhoto(frame.image, Modifier.fillMaxSize())
            AvatarLoad.Empty -> Text(
                AVATAR_MARK,
                style = CybrTheme.tokens.type.caption,
                color = colors.red,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
            AvatarLoad.Pending -> Unit
        }
    }
}

private sealed interface AvatarLoad {
    data object Pending : AvatarLoad
    data object Empty : AvatarLoad
    data class Photo(val image: ImageBitmap) : AvatarLoad
}

private object AvatarImages {
    private val photos = android.util.LruCache<String, Bitmap>(24)

    /** Addresses already looked up with no photo, so scrolling past them never asks again. */
    private val misses = java.util.Collections.newSetFromMap(
        object : LinkedHashMap<String, Boolean>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?) = size > 256
        },
    )

    fun cached(address: String): AvatarLoad? {
        val key = PhoneNumbers.normalize(address)
        photos.get(key)?.let { return AvatarLoad.Photo(it.asImageBitmap()) }
        return if (synchronized(misses) { key in misses }) AvatarLoad.Empty else null
    }

    fun load(context: Context, address: String): AvatarLoad {
        val key = PhoneNumbers.normalize(address)
        photos.get(key)?.let { return AvatarLoad.Photo(it.asImageBitmap()) }
        val photo = readPhoto(context, address)
        if (photo == null) {
            synchronized(misses) { misses.add(key) }
            return AvatarLoad.Empty
        }
        photos.put(key, photo)
        return AvatarLoad.Photo(photo.asImageBitmap())
    }

    private fun readPhoto(context: Context, address: String): Bitmap? {
        if (address.isBlank()) return null
        val lookup = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(address),
        )
        val photo = runCatching {
            context.contentResolver.query(
                lookup,
                arrayOf(ContactsContract.PhoneLookup.PHOTO_URI),
                null,
                null,
                null,
            )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        }.getOrNull()
        if (photo.isNullOrBlank()) return null
        return runCatching {
            context.contentResolver.openInputStream(Uri.parse(photo))?.use { decodePhoto(it) }
        }.getOrNull()
    }

    /** Decode cap so a camera-sized contact photo is not held whole. The pixels stay the photo. */
    private fun decodePhoto(stream: java.io.InputStream): Bitmap? {
        val bytes = stream.readBytes()
        if (bytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, MAX_PHOTO_EDGE)
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun sampleSize(width: Int, height: Int, maxEdge: Int): Int {
        if (width <= 0 || height <= 0 || maxEdge <= 0) return 1
        var sample = 1
        val longest = maxOf(width, height)
        while (longest / sample > maxEdge && sample < 32) sample *= 2
        return sample
    }

    private const val MAX_PHOTO_EDGE = 512
}
