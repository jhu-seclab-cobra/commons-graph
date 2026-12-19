/*
 * Behavioral tests for indexSourcesByKey.
 *
 * - `a source with no record leaves no entry` -- empty outgoing sequence
 * - `a source with no eligible record leaves no entry` -- null keys only
 * - `two sources with one key appear in that key's set` -- shared key grouping
 * - `one source with a key twice appears once` -- deduplication per key
 * - `outgoing runs once per source and keyIfEligible once per record` -- call counts and order
 * - `each key set keeps source encounter order` -- LinkedHashSet ordering
 * - `the returned map and its sets are mutable` -- caller ownership
 */
package edu.jhu.cobra.commons.graph.index

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

internal class SourceKeyIndexTest {
    @Test
    fun `a source with no record leaves no entry`() {
        val index =
            indexSourcesByKey<String, Pair<String, Int>, Int>(
                sources = listOf("a", "b"),
                outgoing = { emptySequence() },
                keyIfEligible = { it.second },
            )

        assertTrue(index.isEmpty())
    }

    @Test
    fun `a source with no eligible record leaves no entry`() {
        val index =
            indexSourcesByKey<String, Pair<String, Int?>, Int>(
                sources = listOf("a"),
                outgoing = { sequenceOf("x" to null, "y" to null) },
                keyIfEligible = { it.second },
            )

        assertTrue(index.isEmpty())
    }

    @Test
    fun `two sources with one key appear in that key's set`() {
        val records =
            mapOf(
                "s1" to listOf(1, 2),
                "s2" to listOf(2, 3),
            )

        val index =
            indexSourcesByKey(
                sources = listOf("s1", "s2"),
                outgoing = { records.getValue(it).asSequence() },
                keyIfEligible = { it },
            )

        assertEquals(setOf("s1"), index.getValue(1))
        assertEquals(setOf("s1", "s2"), index.getValue(2))
        assertEquals(setOf("s2"), index.getValue(3))
        assertEquals(3, index.size)
    }

    @Test
    fun `one source with a key twice appears once`() {
        val index =
            indexSourcesByKey(
                sources = listOf("s1"),
                outgoing = { sequenceOf("r1" to 7, "r2" to 7) },
                keyIfEligible = { it.second },
            )

        assertEquals(listOf("s1"), index[7]?.toList())
    }

    @Test
    fun `outgoing runs once per source and keyIfEligible once per record`() {
        val seenSources = mutableListOf<String>()
        val seenRecords = mutableListOf<Int>()
        val records =
            mapOf(
                "a" to listOf(1, 2),
                "b" to listOf(3),
            )

        indexSourcesByKey(
            sources = listOf("a", "b"),
            outgoing = { source ->
                seenSources += source
                records.getValue(source).asSequence()
            },
            keyIfEligible = { record ->
                seenRecords += record
                record.takeIf { it % 2 == 1 }
            },
        )

        assertEquals(listOf("a", "b"), seenSources)
        assertEquals(listOf(1, 2, 3), seenRecords)
    }

    @Test
    fun `each key set keeps source encounter order`() {
        val records =
            mapOf(
                "c" to listOf(1),
                "a" to listOf(1),
                "b" to listOf(1),
            )

        val index =
            indexSourcesByKey(
                sources = listOf("c", "a", "b"),
                outgoing = { records.getValue(it).asSequence() },
                keyIfEligible = { it },
            )

        assertEquals(listOf("c", "a", "b"), index.getValue(1).toList())
    }

    @Test
    fun `the returned map and its sets are mutable`() {
        val index =
            indexSourcesByKey(
                sources = listOf("s1"),
                outgoing = { sequenceOf(1) },
                keyIfEligible = { it },
            )

        index.getValue(1) += "s2"
        index.getOrPut(2) { mutableSetOf() } += "s3"

        assertEquals(listOf("s1", "s2"), index.getValue(1).toList())
        assertEquals(setOf("s3"), index.getValue(2))
    }
}
