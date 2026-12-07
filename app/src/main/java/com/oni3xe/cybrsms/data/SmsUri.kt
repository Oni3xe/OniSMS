package com.oni3xe.cybrsms.data

/**
 * Parsed `sms:` / `smsto:` (and the MMS scheme aliases Android requires) compose target.
 * [body] prefers the `sms_body` extra, then the URI `body` query, then a shared text extra.
 */
data class SmsCompose(
    val addresses: List<String>,
    val body: String,
) {
    val address: String get() = addresses.joinToString(",")
    val hasTarget: Boolean get() = addresses.isNotEmpty() || body.isNotEmpty()
}

object SmsUri {
    private val SCHEMES = setOf("sms", "smsto", "mms", "mmsto")

    fun parse(uri: String?, smsBody: String? = null, text: String? = null): SmsCompose {
        val addresses = ArrayList<String>()
        var queryBody: String? = null
        val raw = uri?.trim().orEmpty()
        if (raw.isNotEmpty()) {
            val schemeEnd = raw.indexOf(':')
            val scheme = if (schemeEnd > 0) raw.substring(0, schemeEnd).lowercase() else ""
            if (scheme in SCHEMES) {
                val rest = raw.substring(schemeEnd + 1)
                val cut = rest.indexOf('?')
                val ssp = if (cut >= 0) rest.substring(0, cut) else rest
                val query = if (cut >= 0) rest.substring(cut + 1) else ""
                val path = ssp.removePrefix("//")
                for (part in path.split(',', ';')) {
                    val value = percentDecode(part.trim(), plusAsSpace = false)
                    if (value.isNotEmpty()) addresses += value
                }
                queryBody = queryParameter(query, "body")
            }
        }
        val body = firstNonBlank(smsBody, queryBody, text)
        return SmsCompose(addresses, body)
    }

    private fun firstNonBlank(vararg values: String?): String {
        for (value in values) {
            if (!value.isNullOrEmpty()) return value
        }
        return ""
    }

    private fun queryParameter(query: String, name: String): String? {
        if (query.isEmpty()) return null
        for (pair in query.split('&')) {
            val eq = pair.indexOf('=')
            val key = if (eq >= 0) pair.substring(0, eq) else pair
            if (percentDecode(key, plusAsSpace = true) == name) {
                return if (eq >= 0) percentDecode(pair.substring(eq + 1), plusAsSpace = true) else ""
            }
        }
        return null
    }

    internal fun percentDecode(value: String, plusAsSpace: Boolean = false): String {
        if (value.isEmpty() || (value.indexOf('%') < 0 && !(plusAsSpace && value.indexOf('+') >= 0))) return value
        val bytes = ArrayList<Byte>(value.length)
        var i = 0
        while (i < value.length) {
            val c = value[i]
            when {
                c == '%' && i + 2 < value.length && value[i + 1].isHex() && value[i + 2].isHex() -> {
                    bytes.add(value.substring(i + 1, i + 3).toInt(16).toByte())
                    i += 3
                }
                c == '+' && plusAsSpace -> {
                    bytes.add(' '.code.toByte())
                    i += 1
                }
                else -> {
                    // Keep the char as UTF-8 bytes so multi-byte paths decode cleanly.
                    val encoded = c.toString().toByteArray(Charsets.UTF_8)
                    for (b in encoded) bytes.add(b)
                    i += 1
                }
            }
        }
        return ByteArray(bytes.size) { bytes[it] }.toString(Charsets.UTF_8)
    }

    private fun Char.isHex(): Boolean =
        this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'
}
