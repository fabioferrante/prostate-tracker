package com.prostatetracker.core.model.agenda

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class VersionVectorTest {

    @Test
    fun `empty vector properties and canonical json`() {
        val empty = VersionVector.EMPTY
        assertTrue(empty.isEmpty)
        assertFalse(empty.isNotEmpty)
        assertEquals("{}", empty.toCanonicalJson())
        assertEquals(empty, VersionVector.fromJson("{}"))
        assertEquals(empty, VersionVector.fromJson("  {  }  "))
    }

    @Test
    fun `increment advances only target device counter and preserves others`() {
        val v1 = VersionVector.EMPTY.increment("dev-a")
        val v2 = v1.increment("dev-a")
        val v3 = v2.increment("dev-b")

        assertEquals(mapOf("dev-a" to 1L), v1.entries)
        assertEquals(mapOf("dev-a" to 2L), v2.entries)
        assertEquals(mapOf("dev-a" to 2L, "dev-b" to 1L), v3.entries)
        assertTrue(v3.isNotEmpty)
    }

    @Test
    fun `compareToCausal detects EQUAL BEFORE AFTER and CONCURRENT accurately`() {
        val a1 = VersionVector.of(mapOf("A" to 1L))
        val a1b1 = VersionVector.of(mapOf("A" to 1L, "B" to 1L))
        val a2 = VersionVector.of(mapOf("A" to 2L))
        val a3 = VersionVector.of(mapOf("A" to 3L))
        val a1b1c1 = VersionVector.of(mapOf("A" to 1L, "B" to 1L, "C" to 1L))
        val a1c1 = VersionVector.of(mapOf("A" to 1L, "C" to 1L))

        assertEquals(VersionVectorRelation.EQUAL, a1b1.compareToCausal(VersionVector.of(mapOf("B" to 1L, "A" to 1L))))
        assertEquals(VersionVectorRelation.BEFORE, a1.compareToCausal(a1b1))
        assertEquals(VersionVectorRelation.AFTER, a1b1.compareToCausal(a1))
        assertEquals(VersionVectorRelation.CONCURRENT, a2.compareToCausal(a1b1))
        assertEquals(VersionVectorRelation.CONCURRENT, a3.compareToCausal(a1b1))
        assertEquals(VersionVectorRelation.CONCURRENT, a1b1.compareToCausal(a1c1))
        assertEquals(VersionVectorRelation.BEFORE, a1b1.compareToCausal(a1b1c1))
        assertEquals(VersionVectorRelation.BEFORE, a1c1.compareToCausal(a1b1c1))
    }

    @Test
    fun `join computes element-wise maximum and dominates both inputs after increment`() {
        val vLocal = VersionVector.of(mapOf("A" to 3L, "C" to 1L))
        val vRemote = VersionVector.of(mapOf("A" to 1L, "B" to 2L))

        val joined = vLocal.join(vRemote)
        assertEquals(mapOf("A" to 3L, "B" to 2L, "C" to 1L), joined.entries)
        assertEquals(VersionVectorRelation.AFTER, joined.compareToCausal(vLocal))
        assertEquals(VersionVectorRelation.AFTER, joined.compareToCausal(vRemote))

        val resolved = joined.increment("A")
        assertEquals(mapOf("A" to 4L, "B" to 2L, "C" to 1L), resolved.entries)
        assertEquals(VersionVectorRelation.AFTER, resolved.compareToCausal(vLocal))
        assertEquals(VersionVectorRelation.AFTER, resolved.compareToCausal(vRemote))
    }

    @Test
    fun `canonical json serialization is deterministic regardless of insertion order`() {
        val v1 = VersionVector.of(linkedMapOf("dev-z" to 10L, "dev-a" to 2L, "dev-m" to 5L))
        val v2 = VersionVector.of(linkedMapOf("dev-a" to 2L, "dev-m" to 5L, "dev-z" to 10L))

        assertEquals(v1, v2)
        assertEquals("""{"dev-a":2,"dev-m":5,"dev-z":10}""", v1.toCanonicalJson())
        assertEquals(v1.toCanonicalJson(), v2.toCanonicalJson())
        assertEquals(v1, VersionVector.fromJson(v1.toCanonicalJson()))
    }

    @Test
    fun `json roundtrip handles escaped characters in keys`() {
        val original = VersionVector.of(mapOf("dev\"a\\b" to 7L))
        val json = original.toCanonicalJson()
        assertEquals(original, VersionVector.fromJson(json))
    }

    @Test
    fun `fromJson rejects malformed json, blank keys, duplicates, and non-positive values`() {
        val invalidPayloads = listOf(
            "",
            "[]",
            "{",
            """{"":1}""",
            """{"   ":1}""",
            """{"dev-a":0}""",
            """{"dev-a":-5}""",
            """{"dev-a":1.5}""",
            """{"dev-a":"1"}""",
            """{"dev-a":1,}""",
            """{"dev-a":1,"dev-a":2}""",
            """{"dev-a":1} trailing""",
            """{"dev-a":01}""",
        )

        for (payload in invalidPayloads) {
            assertThrows(IllegalArgumentException::class.java, {
                VersionVector.fromJson(payload)
            }, "Expected failure for payload: $payload")
        }
    }

    @Test
    fun `accepts 64 entries and blocks 65th entry with VersionVectorLimitExceededException without dropping`() {
        val maxEntriesMap = (1..VersionVector.MAX_ENTRIES).associate { i -> "dev-$i" to i.toLong() }
        val vector64 = VersionVector.of(maxEntriesMap)
        assertEquals(64, vector64.size)

        // Incrementing an existing device stays at 64 entries and succeeds
        val incrementedExisting = vector64.increment("dev-1")
        assertEquals(64, incrementedExisting.size)
        assertEquals(2L, incrementedExisting.entries["dev-1"])

        // Adding a 65th device via increment throws without dropping any existing entry
        val incrementEx = assertThrows(VersionVectorLimitExceededException::class.java) {
            vector64.increment("dev-65")
        }
        assertEquals(65, incrementEx.actualSize)
        assertEquals(64, incrementEx.maxEntries)
        assertEquals(64, vector64.size)

        // Constructor rejects 65 entries
        val entries65 = maxEntriesMap + ("dev-65" to 1L)
        assertThrows(VersionVectorLimitExceededException::class.java) {
            VersionVector.of(entries65)
        }

        // join rejects union > 64 entries
        val vectorOther = VersionVector.of(mapOf("dev-65" to 1L))
        assertThrows(VersionVectorLimitExceededException::class.java) {
            vector64.join(vectorOther)
        }

        // fromJson rejects 65 entries
        val json65 = (1..65).joinToString(prefix = "{", postfix = "}") { i -> "\"dev-$i\":1" }
        assertThrows(VersionVectorLimitExceededException::class.java) {
            VersionVector.fromJson(json65)
        }
    }
}
