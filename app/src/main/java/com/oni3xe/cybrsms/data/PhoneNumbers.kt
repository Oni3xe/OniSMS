package com.oni3xe.cybrsms.data

/**
 * Normalizes an SMS address for comparison and search.
 * Digit-only (and optional leading +) numbers are stripped of separators.
 * Alphanumeric sender IDs are trimmed and compared case-insensitively.
 */
object PhoneNumbers {
    fun normalize(address: String): String {
        val trimmed = address.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.any { it.isLetter() }) return trimmed
        val plus = trimmed.startsWith('+')
        val digits = trimmed.filter { it.isDigit() }
        return if (plus) "+$digits" else digits
    }

    fun sameAddress(a: String, b: String): Boolean {
        val left = normalize(a)
        val right = normalize(b)
        if (left.isEmpty() || right.isEmpty()) return left == right
        if (left.any { it.isLetter() } || right.any { it.isLetter() }) {
            return left.equals(right, ignoreCase = true)
        }
        val ld = left.trimStart('+')
        val rd = right.trimStart('+')
        if (ld == rd) return true
        // Match on a shared national tail when one side includes a country code.
        val tail = minOf(10, ld.length, rd.length)
        return tail >= 7 && ld.takeLast(tail) == rd.takeLast(tail)
    }

    fun lastDigits(address: String, count: Int = 10): String {
        val digits = normalize(address).filter { it.isDigit() }
        return if (digits.length <= count) digits else digits.takeLast(count)
    }
}
