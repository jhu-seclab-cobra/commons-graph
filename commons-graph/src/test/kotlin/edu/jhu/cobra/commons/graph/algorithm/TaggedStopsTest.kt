/*
 * Tests of the tagged stops and their backward trace (design-algorithm-tagged-stops.md).
 *
 * - `a value is stored once per tag at a position` -- a repeated tag changes nothing, a new tag is added
 * - `the first stop at a position reaches each reader with the reader as the tag` -- later stops do not redeliver
 * - `the trace keeps the direct stops and readers that lead to the roots` -- accepted values only
 * - `the trace checks cancellation once per pair` -- the exception ends the walk
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class TaggedStopsTest {
    // A reader delivers what [source] stops to [receiver]; positions are names.
    private data class Reader(
        val source: String,
        val receiver: String,
    )

    private val tables = HashMap<String, MutableMap<String, MutableSet<Reader?>>>()
    private val readers = HashMap<String, MutableList<Reader>>()

    private val stops =
        TaggedStops<String, String, Reader>(
            tableAt = { tables.getOrPut(it) { LinkedHashMap() } },
            readersOf = { readers[it].orEmpty() },
            receiverOf = Reader::receiver,
            sourceOf = Reader::source,
        )

    private fun reader(
        source: String,
        receiver: String,
    ) = Reader(source, receiver).also { readers.getOrPut(source) { ArrayList() } += it }

    private fun tagsAt(
        position: String,
        value: String,
    ): Set<Reader?> = tables[position]?.get(value).orEmpty()

    @Test
    fun `a value is stored once per tag at a position`() {
        val other = Reader("x", "p")
        stops.add("v", "p", null)
        stops.add("v", "p", null)
        assertEquals(setOf<Reader?>(null), tagsAt("p", "v"))
        stops.add("v", "p", other)
        assertEquals(setOf(null, other), tagsAt("p", "v"))
    }

    @Test
    fun `the first stop at a position reaches each reader with the reader as the tag`() {
        val toA = reader("s", "a")
        val toB = reader("s", "b")
        val toC = reader("a", "c")
        stops.add("v", "s", null)
        assertEquals(setOf<Reader?>(toA), tagsAt("a", "v"))
        assertEquals(setOf<Reader?>(toB), tagsAt("b", "v"))
        assertEquals(setOf<Reader?>(toC), tagsAt("c", "v"))
        // A second tag at s is stored, but only the first stop is delivered to the readers.
        reader("s", "d")
        stops.add("v", "s", Reader("x", "s"))
        assertEquals(setOf(null, Reader("x", "s")), tagsAt("s", "v"))
        assertEquals(emptySet(), tagsAt("d", "v"))
    }

    @Test
    fun `the trace keeps the direct stops and readers that lead to the roots`() {
        val toA = reader("s", "a")
        reader("s", "b")
        stops.add("v", "s", null)
        stops.add("w", "a", null)
        stops.add("u", "b", null)
        val trace = stops.trace(listOf("a"), accepted = { it != "w" }, cancel = {})
        assertEquals(setOf("v"), trace.keys)
        assertEquals(setOf("a", "s"), trace.getValue("v").positions)
        assertEquals(setOf("s"), trace.getValue("v").direct)
        assertEquals(setOf(toA), trace.getValue("v").readers)
    }

    @Test
    fun `the trace checks cancellation once per pair`() {
        reader("s", "a")
        stops.add("v", "s", null)
        var checks = 0
        stops.trace(listOf("a"), accepted = { true }, cancel = { checks++ })
        assertEquals(2, checks)
        assertFailsWith<IllegalStateException> {
            stops.trace(listOf("a"), accepted = { true }, cancel = { error("cancelled") })
        }
    }
}
