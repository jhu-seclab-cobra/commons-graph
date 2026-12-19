/*
 * Behavioral tests for keyedLookup.
 *
 * - `a non-null point read runs per key and never calls scan` -- direct lookup skips scan
 * - `a null point read calls scan once across repeated lookups` -- single scan backs every lookup
 * - `a repeated key in the scan keeps the later element` -- later element overrides earlier equal key
 * - `an absent key returns null` -- missing key yields null in both modes
 * - `an empty scan calls scan once and returns null for every key` -- empty scan yields null
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

internal class KeyedLookupTest {
    private data class Entry(
        val key: String,
        val tag: Int,
    )

    @Test
    fun `a non-null point read runs per key and never calls scan`() {
        var scanCalls = 0
        val readKeys = ArrayList<String>()
        val lookup =
            keyedLookup<String, Entry>(
                pointRead = { key ->
                    readKeys += key
                    if (key == "a") Entry("a", 1) else null
                },
                scan = {
                    scanCalls++
                    emptySequence()
                },
                keyOf = { it.key },
            )

        assertEquals(Entry("a", 1), lookup("a"))
        assertNull(lookup("b"))
        assertEquals(listOf("a", "b"), readKeys)
        assertEquals(0, scanCalls)
    }

    @Test
    fun `a null point read calls scan once across repeated lookups`() {
        var scanCalls = 0
        val lookup =
            keyedLookup<String, Entry>(
                pointRead = null,
                scan = {
                    scanCalls++
                    sequenceOf(Entry("a", 1), Entry("b", 2))
                },
                keyOf = { it.key },
            )

        assertEquals(1, scanCalls)
        assertEquals(Entry("a", 1), lookup("a"))
        assertEquals(Entry("b", 2), lookup("b"))
        assertEquals(Entry("a", 1), lookup("a"))
        assertEquals(1, scanCalls)
    }

    @Test
    fun `a repeated key in the scan keeps the later element`() {
        val lookup =
            keyedLookup(
                pointRead = null,
                scan = { sequenceOf(Entry("a", 1), Entry("b", 2), Entry("a", 3)) },
                keyOf = { it.key },
            )

        assertEquals(Entry("a", 3), lookup("a"))
        assertEquals(Entry("b", 2), lookup("b"))
    }

    @Test
    fun `an absent key returns null`() {
        val indexed =
            keyedLookup(
                pointRead = null,
                scan = { sequenceOf(Entry("a", 1)) },
                keyOf = { it.key },
            )
        val direct =
            keyedLookup<String, Entry>(
                pointRead = { null },
                scan = { emptySequence() },
                keyOf = { it.key },
            )

        assertNull(indexed("missing"))
        assertNull(direct("missing"))
    }

    @Test
    fun `an empty scan calls scan once and returns null for every key`() {
        var scanCalls = 0
        val lookup =
            keyedLookup<String, Entry>(
                pointRead = null,
                scan = {
                    scanCalls++
                    emptySequence()
                },
                keyOf = { it.key },
            )

        assertEquals(1, scanCalls)
        assertNull(lookup("a"))
        assertNull(lookup("b"))
        assertEquals(1, scanCalls)
    }
}
