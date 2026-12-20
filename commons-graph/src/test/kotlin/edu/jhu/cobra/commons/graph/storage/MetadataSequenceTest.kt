/*
 * Tests of the metadata sequence (design-metadata-sequence.md).
 *
 * - `the first text is the stored count and the entry holds the next count` -- from 0 and from a stored count
 * - `the count is read once` -- a lowered entry does not lower later texts
 * - `closing the saved count restores the count and closes the other` -- with the node counters
 * - `two sequences with different keys keep separate counts` -- keys
 * - `the law keeps the larger count` -- shared law
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.PropertyChange
import edu.jhu.cobra.commons.graph.WriterChange
import edu.jhu.cobra.commons.value.intVal
import kotlin.test.Test
import kotlin.test.assertEquals

internal class MetadataSequenceTest {
    private val storage = NativeStorageImpl()

    private fun sequence(key: String = "seq") = MetadataSequence(storage, key) { "s$it" }

    @Test
    fun `the first text is the stored count and the entry holds the next count`() {
        val fresh = sequence()
        assertEquals(listOf("s0", "s1"), listOf(fresh.next(), fresh.next()))
        assertEquals(2L.intVal, storage.getMeta("seq"))
        storage.setMeta("other", 7.intVal)
        assertEquals("s7", sequence("other").next())
        assertEquals(8L.intVal, storage.getMeta("other"))
    }

    @Test
    fun `the count is read once`() {
        val sequence = sequence()
        sequence.next()
        sequence.next()
        storage.setMeta("seq", 0.intVal)
        assertEquals("s2", sequence.next())
        assertEquals(3L.intVal, storage.getMeta("seq"))
    }

    @Test
    fun `closing the saved count restores the count and closes the other`() {
        val counters = MetadataCounters(storage, "root") { root, scope -> "$root:$scope" }
        val sequence = sequence()
        sequence.next()
        counters.next()
        sequence.saveCount(counters.saveCounts()).use {
            sequence.next()
            sequence.next()
            counters.next()
        }
        assertEquals("s1", sequence.next())
        assertEquals(2L, counters.next())
    }

    @Test
    fun `two sequences with different keys keep separate counts`() {
        val a = sequence("a")
        val b = sequence("b")
        a.next()
        a.next()
        assertEquals("s0", b.next())
        assertEquals("s2", a.next())
    }

    @Test
    fun `the law keeps the larger count`() {
        val law = MetadataSequence.LARGEST_COUNT
        assertEquals(9.intVal, law.merge(5.intVal, listOf<PropertyChange>(WriterChange(null, 9.intVal))))
    }
}
