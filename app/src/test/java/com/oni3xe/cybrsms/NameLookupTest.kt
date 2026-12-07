package com.oni3xe.cybrsms

import com.oni3xe.cybrsms.data.NameLookup
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class NameLookupTest {
    @Test fun smallListsStayInOneLane() {
        assertEquals(1, NameLookup.split(listOf("a", "b", "a")).size)
        assertEquals(listOf("a", "b"), NameLookup.split(listOf("a", "b", "a"))[0])
    }

    @Test fun bigListsSplitIntoLanesWithoutLosingAddresses() {
        val addresses = (1..37).map { "n$it" } + "n1"
        val parts = NameLookup.split(addresses)
        assertEquals(NameLookup.LANES, parts.size)
        assertEquals(addresses.distinct(), parts.flatten())
    }

    @Test fun resolveMergesEveryLane() = runBlocking {
        val addresses = (1..30).map { "n$it" }
        val out = NameLookup.resolve(addresses) { part -> part.associateWith { "name-$it" } }
        assertEquals(30, out.size)
        assertEquals("name-n17", out["n17"])
    }

    @Test fun resolveWithNoAddressesIsEmpty() = runBlocking {
        assertEquals(emptyMap<String, String>(), NameLookup.resolve(emptyList()) { emptyMap() })
    }
}
