package com.oni3xe.cybrsms.data

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** Contact name lookups are one provider query per address; run them side by side. */
object NameLookup {
    const val MIN_PARALLEL = 8
    const val LANES = 4

    fun split(addresses: List<String>): List<List<String>> {
        val unique = addresses.distinct()
        if (unique.size < MIN_PARALLEL) return listOf(unique)
        return unique.chunked((unique.size + LANES - 1) / LANES)
    }

    suspend fun resolve(
        addresses: List<String>,
        lookup: (List<String>) -> Map<String, String>,
    ): Map<String, String> = coroutineScope {
        val parts = split(addresses)
        if (parts.size == 1) return@coroutineScope lookup(parts[0])
        val merged = LinkedHashMap<String, String>()
        for (part in parts.map { async { lookup(it) } }.awaitAll()) merged.putAll(part)
        merged
    }
}
