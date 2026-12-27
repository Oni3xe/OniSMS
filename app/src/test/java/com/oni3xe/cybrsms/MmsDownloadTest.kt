package com.oni3xe.cybrsms

import android.app.Activity
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.Telephony
import android.telephony.SmsManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.oni3xe.cybrsms.data.MmsRepository
import com.oni3xe.cybrsms.mms.MmsTransfer
import com.oni3xe.cybrsms.mms.MmsTx
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

/** In-memory stand-in for the telephony MMS provider: rows, addr and part tables, part bytes. */
class FakeMmsProvider : ContentProvider() {
    data class Row(val id: Long, val values: ContentValues)

    val messages = ArrayList<Row>()
    val addrs = ArrayList<Pair<Long, ContentValues>>()
    val parts = ArrayList<Row>()
    val partBytes = HashMap<Long, ByteArray>()
    private var nextMsg = 1L
    private var nextPart = 100L

    override fun onCreate() = true

    override fun insert(uri: Uri, values: ContentValues?): Uri? {
        val v = ContentValues(values ?: ContentValues())
        val seg = uri.pathSegments
        return when {
            uri.authority == "mms" && seg.size == 2 && seg[1] == "part" -> {
                val id = nextPart++
                v.put(Telephony.Mms.Part.MSG_ID, seg[0].toLong())
                parts += Row(id, v)
                Uri.parse("content://mms/part/$id")
            }
            uri.authority == "mms" && seg.size == 2 && seg[1] == "addr" -> {
                addrs += seg[0].toLong() to v
                uri
            }
            uri.authority == "mms" -> {
                val id = nextMsg++
                messages += Row(id, v)
                Uri.parse("content://mms/$id")
            }
            else -> null
        }
    }

    override fun openFile(uri: Uri, mode: String): android.os.ParcelFileDescriptor {
        val id = uri.lastPathSegment!!.toLong()
        val f = File(context!!.cacheDir, "fake-part-$id")
        if (mode.contains("w")) {
            return android.os.ParcelFileDescriptor.open(
                f,
                android.os.ParcelFileDescriptor.MODE_WRITE_ONLY or android.os.ParcelFileDescriptor.MODE_CREATE or
                    android.os.ParcelFileDescriptor.MODE_TRUNCATE,
            ).also { pfd ->
                // Copy back on close.
                written[id] = f
            }
        }
        f.writeBytes(partBytes[id] ?: ByteArray(0))
        return android.os.ParcelFileDescriptor.open(f, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
    }

    private val written = HashMap<Long, File>()

    fun flushWrites() {
        for ((id, f) in written) if (f.exists()) partBytes[id] = f.readBytes()
    }

    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun getType(uri: Uri): String? = null
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class MmsDownloadTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var provider: FakeMmsProvider

    @Before fun setUp() {
        provider = Robolectric.setupContentProvider(FakeMmsProvider::class.java, "mms")
        File(context.filesDir, "mms").deleteRecursively()
    }

    private fun downloadFile(name: String, bytes: ByteArray): File {
        val f = MmsRepository.pduFile(context, name)
        f.writeBytes(bytes)
        return f
    }

    private fun downloaded(file: File, token: String, from: String = "+15551212") =
        Intent(MmsTransfer.ACTION_DOWNLOADED)
            .putExtra(MmsTransfer.EXTRA_PATH, file.absolutePath)
            .putExtra(MmsTransfer.EXTRA_FROM, from)
            .putExtra(MmsTransfer.EXTRA_TX, token)

    @Test fun downloadedPduIsReadBeforeTheFileIsDeletedAndStored() {
        val image = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3, 0xFF.toByte(), 0xD9.toByte())
        val file = downloadFile("dl-ok.mms", retrieve(from = "+15551212/TYPE=PLMN", text = "hi", image = image))
        MmsTx.begin("tx-ok")

        MmsTransfer.onDownloaded(context, downloaded(file, "tx-ok"), Activity.RESULT_OK)
        provider.flushWrites()

        assertEquals("one inbox row", 1, provider.messages.size)
        val row = provider.messages[0].values
        assertEquals(Telephony.Mms.MESSAGE_BOX_INBOX, row.getAsInteger(Telephony.Mms.MESSAGE_BOX))
        assertTrue("sender stored", provider.addrs.any { it.second.getAsString(Telephony.Mms.Addr.ADDRESS) == "+15551212" })
        val imagePart = provider.parts.firstOrNull { it.values.getAsString(Telephony.Mms.Part.CONTENT_TYPE).startsWith("image/") }
        assertTrue("image part stored", imagePart != null)
        assertArrayEquals(image, provider.partBytes[imagePart!!.id])
        assertFalse("temp file cleaned up", file.exists())
        assertTrue("stored transaction is remembered", MmsTx.seen(context, "tx-ok"))
        assertFalse("in-flight claim released", MmsTx.begin("tx-ok").not())
        MmsTx.end("tx-ok")
    }

    @Test fun failedDownloadCleansUpAndLeavesTheTransactionRetryable() {
        val file = downloadFile("dl-fail.mms", ByteArray(0))
        MmsTx.begin("tx-fail")

        MmsTransfer.onDownloaded(context, downloaded(file, "tx-fail"), SmsManager.MMS_ERROR_HTTP_FAILURE)

        assertTrue(provider.messages.isEmpty())
        assertFalse("temp file cleaned up", file.exists())
        assertFalse("failed transaction not marked seen", MmsTx.seen(context, "tx-fail"))
        assertTrue("carrier retry can start a new download", MmsTx.begin("tx-fail"))
        MmsTx.end("tx-fail")
    }

    @Test fun inFlightClaimDedupesConcurrentPushesUntilReleased() {
        assertTrue(MmsTx.begin("tx-dup"))
        assertFalse(MmsTx.begin("tx-dup"))
        MmsTx.end("tx-dup")
        assertTrue(MmsTx.begin("tx-dup"))
        MmsTx.end("tx-dup")
    }

    @Test fun legacySeenFileDoesNotBlockRetries() {
        val legacy = File(context.filesDir, "mms/seen.txt").apply { parentFile?.mkdirs() }
        legacy.writeText("tx-legacy")
        assertFalse(MmsTx.seen(context, "tx-legacy"))
    }

    @Test fun blankSenderFallsBackToNotificationSenderThenUnknown() {
        assertEquals("+15551212", MmsRepository.senderOf("+15551212/TYPE=PLMN", ""))
        assertEquals("+15559999", MmsRepository.senderOf("", "+15559999/TYPE=PLMN"))
        assertEquals("+15559999", MmsRepository.senderOf("insert-address-token", "+15559999"))
        assertEquals(MmsRepository.UNKNOWN_SENDER, MmsRepository.senderOf("", ""))
        assertEquals(MmsRepository.UNKNOWN_SENDER, MmsRepository.senderOf("insert-address-token", "insert-address-token"))
    }

    @Test fun retrievedMmsWithoutAnySenderIsStillStored() {
        val file = downloadFile("dl-anon.mms", retrieve(from = null, text = "anon", image = null))
        MmsTransfer.onDownloaded(context, downloaded(file, "tx-anon", from = ""), Activity.RESULT_OK)

        assertEquals(1, provider.messages.size)
        assertTrue(provider.addrs.any { it.second.getAsString(Telephony.Mms.Addr.ADDRESS) == MmsRepository.UNKNOWN_SENDER })
        assertTrue(MmsTx.seen(context, "tx-anon"))
    }

    /** Minimal m-retrieve-conf with an optional From, a text part and an optional JPEG part. */
    private fun retrieve(from: String?, text: String, image: ByteArray?): ByteArray {
        val out = ByteArrayOutputStream()
        fun u(v: Int) = out.write(v)
        fun text0(value: String) { out.write(value.toByteArray()); u(0) }
        fun uintvar(v: Int) { u(v) }
        u(0x8C); u(0x84) // X-Mms-Message-Type: m-retrieve-conf
        u(0x98); text0("tx")
        u(0x8D); u(0x90)
        if (from != null) {
            val addr = from.toByteArray()
            u(0x89); u(1 + addr.size + 1); u(0x80); out.write(addr); u(0)
        }
        u(0x84); u(0xB3) // Content-Type: application/vnd.wap.multipart.related
        val parts = ArrayList<Pair<ByteArray, ByteArray>>()
        parts += byteArrayOf(0x83.toByte()) to text.toByteArray() // text/plain
        if (image != null) parts += byteArrayOf(0x9E.toByte()) to image // image/jpeg
        uintvar(parts.size)
        for ((ct, data) in parts) {
            uintvar(ct.size)
            uintvar(data.size)
            out.write(ct)
            out.write(data)
        }
        return out.toByteArray()
    }
}
