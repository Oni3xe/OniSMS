package com.oni3xe.cybrsms.data

/**
 * GSM 03.38 / UCS-2 SMS segment planning. Used to show a segment count and to decide
 * between [android.telephony.SmsManager.sendTextMessage] and sendMultipartTextMessage.
 */
object SmsSegments {
    const val GSM_SINGLE = 160
    const val GSM_MULTI = 153
    const val UCS_SINGLE = 70
    const val UCS_MULTI = 67

    enum class Encoding { GSM7, UCS2 }

    data class Plan(
        val encoding: Encoding,
        val units: Int,
        val singleLimit: Int,
        val multiLimit: Int,
        val segments: Int,
    )

    fun plan(text: String): Plan {
        if (text.isEmpty()) {
            return Plan(Encoding.GSM7, 0, GSM_SINGLE, GSM_MULTI, 0)
        }
        return if (isGsm(text)) {
            val units = gsmSeptets(text)
            Plan(Encoding.GSM7, units, GSM_SINGLE, GSM_MULTI, segmentCount(units, GSM_SINGLE, GSM_MULTI))
        } else {
            val units = text.length
            Plan(Encoding.UCS2, units, UCS_SINGLE, UCS_MULTI, segmentCount(units, UCS_SINGLE, UCS_MULTI))
        }
    }

    fun segmentCount(text: String): Int = plan(text).segments

    fun isGsm(text: String): Boolean {
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            if (gsmCost(cp) < 0) return false
            i += Character.charCount(cp)
        }
        return true
    }

    /** Split [text] into payload parts that each fit one segment. */
    fun parts(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        val plan = plan(text)
        if (plan.segments <= 1) return listOf(text)
        val limit = plan.multiLimit
        val out = ArrayList<String>(plan.segments)
        var i = 0
        while (i < text.length) {
            var units = 0
            var end = i
            while (end < text.length) {
                val cp = text.codePointAt(end)
                val width = if (plan.encoding == Encoding.GSM7) {
                    gsmCost(cp).coerceAtLeast(1)
                } else {
                    Character.charCount(cp)
                }
                if (units + width > limit) break
                units += width
                end += Character.charCount(cp)
            }
            if (end == i) {
                // A single code point wider than the limit (should not happen for GSM/UCS-2).
                end = i + Character.charCount(text.codePointAt(i))
            }
            out += text.substring(i, end)
            i = end
        }
        return out
    }

    /**
     * Parts for sendMultipartTextMessage. Uses the platform splitter when it works. On some
     * builds (GrapheneOS, some OEMs) [android.telephony.SmsManager.divideMessage] reads the SIM
     * GID1 through TelephonyManager.getGroupIdLevel1 for UCS-2 text and throws
     * SecurityException("getGroupIdLevel1") without READ_PHONE_STATE, which this app does not
     * request. That metadata read is unrelated to sending, so fall back to [parts].
     */
    fun split(text: String, platform: (String) -> List<String>?): List<String> {
        val divided = try {
            platform(text)
        } catch (_: SecurityException) {
            null
        }
        return if (divided.isNullOrEmpty()) parts(text) else divided
    }

    fun needsMultipart(text: String): Boolean = plan(text).segments > 1

    private fun segmentCount(units: Int, single: Int, multi: Int): Int = when {
        units <= 0 -> 0
        units <= single -> 1
        else -> (units + multi - 1) / multi
    }

    internal fun gsmSeptets(text: String): Int {
        var total = 0
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val cost = gsmCost(cp)
            if (cost < 0) return -1
            total += cost
            i += Character.charCount(cp)
        }
        return total
    }

    /** Septet cost in the GSM 03.38 default alphabet; 2 for the escape table; -1 if not GSM. */
    private fun gsmCost(cp: Int): Int {
        if (cp <= 0x7F && BASIC[cp]) return 1
        // Remaining basic-set characters outside ASCII.
        if (cp in BASIC_EXTRA) return 1
        if (cp in EXTENDED) return 2
        return -1
    }

    private val BASIC: BooleanArray = BooleanArray(128).also { bits ->
        // ETSI GSM 03.38 default alphabet, 7-bit ASCII-range members.
        val ascii = "@$ _!\"#%\u0026'()*+,-./0123456789:;<=>?ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"
        for (ch in ascii) bits[ch.code] = true
        bits['\n'.code] = true
        bits['\r'.code] = true
        bits[' '.code] = true
    }

    private val BASIC_EXTRA: Set<Int> = setOf(
        0x00A3, // £
        0x00A5, // ¥
        0x00E8, // è
        0x00E9, // é
        0x00F9, // ù
        0x00EC, // ì
        0x00F2, // ò
        0x00C7, // Ç
        0x00D8, // Ø
        0x00F8, // ø
        0x00C5, // Å
        0x00E5, // å
        0x0394, // Δ
        0x03A6, // Φ
        0x0393, // Γ
        0x039B, // Λ
        0x03A9, // Ω
        0x03A0, // Π
        0x03A8, // Ψ
        0x03A3, // Σ
        0x0398, // Θ
        0x039E, // Ξ
        0x00C6, // Æ
        0x00E6, // æ
        0x00DF, // ß
        0x00C9, // É
        0x00A4, // ¤
        0x00A1, // ¡
        0x00C4, // Ä
        0x00D6, // Ö
        0x00D1, // Ñ
        0x00DC, // Ü
        0x00A7, // §
        0x00BF, // ¿
        0x00E4, // ä
        0x00F6, // ö
        0x00F1, // ñ
        0x00FC, // ü
        0x00E0, // à
    )

    private val EXTENDED: Set<Int> = setOf(
        0x000C, // form feed
        0x005E, // ^
        0x007B, // {
        0x007D, // }
        0x005C, // \
        0x005B, // [
        0x007E, // ~
        0x005D, // ]
        0x007C, // |
        0x20AC, // €
    )
}
