package com.oni3xe.cybrsms.mms

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

internal object MmsFiles {
    fun authority(context: Context): String = context.packageName + ".files"

    fun uri(context: Context, file: File): Uri = FileProvider.getUriForFile(context, authority(context), file)

    fun grant(context: Context, uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        for (pkg in TELEPHONY_PACKAGES) {
            runCatching { context.grantUriPermission(pkg, uri, flags) }
        }
    }

    fun revoke(context: Context, uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { context.revokeUriPermission(uri, flags) }
    }

    private val TELEPHONY_PACKAGES = listOf(
        "com.android.phone",
        "com.android.mms",
        "com.android.providers.telephony",
        "com.android.mms.service",
    )
}
