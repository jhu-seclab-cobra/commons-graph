/**
 * Behavioral tests for the walk over the pairs of a value and a slot of a slot path.
 *
 * - `a drain with no pair reads nothing` -- an empty queue calls no read
 * - `a pair offered twice is read once` -- the key of the value and the slot tell pairs apart
 * - `values at a null successor are delivered and the others queued` -- a position with an end edge and a slot
 * - `a value found at no slot is delivered` -- the position before an empty path has only the end edge
 * - `a position with several successors queues the value once for each` -- the order is value first, then successor
 * - `pairs are read first in first out and a read feeds the queue` -- a chain of two slots ends at the end edge
 * - `a slot with no successor entry is an error` -- the successor map is read with getValue
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class SlotWalkTest {
    private fun walk(path: SlotPath<String>) = SlotWalk<String, String, String>(path) { it.lowercase() }

    @Test
    fun `a drain with no pair reads nothing`() {
        val reads = mutableListOf<Pair<String, String>>()
        walk(SlotPath("s", mapOf("s" to setOf(null)))).drain { value, slot -> reads += value to slot }
        assertEquals(emptyList(), reads)
    }

    @Test
    fun `a pair offered twice is read once`() {
        val walk = walk(SlotPath("s", mapOf("s" to setOf(null))))
        val reads = mutableListOf<Pair<String, String>>()
        walk.offer("A", "s")
        walk.offer("a", "s")
        walk.offer("a", "t")
        walk.drain { value, slot -> reads += value to slot }
        assertEquals(listOf("A" to "s", "a" to "t"), reads)
    }

    @Test
    fun `values at a null successor are delivered and the others queued`() {
        val walk = walk(SlotPath("s", mapOf("s" to setOf(null, "t"), "t" to setOf(null))))
        val delivered = mutableListOf<String>()
        walk.advance(listOf("x", "y"), "s") { delivered += it }
        val reads = mutableListOf<Pair<String, String>>()
        walk.drain { value, slot -> reads += value to slot }
        assertEquals(listOf("x", "y"), delivered)
        assertEquals(listOf("x" to "t", "y" to "t"), reads)
    }

    @Test
    fun `a value found at no slot is delivered`() {
        val walk = walk(SlotPath())
        val delivered = mutableListOf<String>()
        walk.advance(listOf("x"), null) { delivered += it }
        walk.drain { _, _ -> error("nothing is queued") }
        assertEquals(listOf("x"), delivered)
    }

    @Test
    fun `a position with several successors queues the value once for each`() {
        val walk = walk(SlotPath("s", mapOf("s" to linkedSetOf("t", "u"), "t" to setOf(null), "u" to setOf(null))))
        walk.advance(listOf("x", "y"), "s") { error("no end edge at s") }
        val reads = mutableListOf<Pair<String, String>>()
        walk.drain { value, slot -> reads += value to slot }
        assertEquals(listOf("x" to "t", "x" to "u", "y" to "t", "y" to "u"), reads)
    }

    @Test
    fun `pairs are read first in first out and a read feeds the queue`() {
        val walk = walk(SlotPath("s", mapOf("s" to setOf("t"), "t" to setOf(null))))
        val reads = mutableListOf<Pair<String, String>>()
        val delivered = mutableListOf<String>()
        walk.offer("x", "s")
        walk.offer("y", "s")
        walk.drain { value, slot ->
            reads += value to slot
            walk.advance(listOf("$value!"), slot) { delivered += it }
        }
        assertEquals(listOf("x" to "s", "y" to "s", "x!" to "t", "y!" to "t"), reads)
        assertEquals(listOf("x!!", "y!!"), delivered)
    }

    @Test
    fun `a slot with no successor entry is an error`() {
        val walk = walk(SlotPath("s", emptyMap()))
        assertFailsWith<NoSuchElementException> { walk.advance(listOf("x"), "s") { } }
    }
}
