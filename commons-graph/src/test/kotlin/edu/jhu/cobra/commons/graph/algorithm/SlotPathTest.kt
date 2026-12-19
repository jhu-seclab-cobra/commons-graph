/**
 * Behavioral tests for the finite path through slots: prepending slots and concatenating two paths.
 *
 * - `the default path is empty` -- no start and no successors
 * - `prepending slots to the empty path ends at the last slot` -- a, b yields a to b to the end edge
 * - `prepending a slot the path holds unions its successors` -- a gains the end edge and itself
 * - `an empty prefix gives the suffix` -- the very same path comes back
 * - `the end edges of the prefix lead to the start of the suffix` -- a to b then c yields a to b to c
 * - `a suffix that repeats a prefix slot closes a cycle` -- the repeated slot unions both successor sets
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

internal class SlotPathTest {

    @Test
    fun `the default path is empty`() {
        val path = SlotPath<String>()
        assertNull(path.first)
        assertEquals(emptyMap(), path.next)
    }

    @Test
    fun `prepending slots to the empty path ends at the last slot`() {
        val path = prependSlots(listOf("a", "b"), SlotPath())
        assertEquals(SlotPath("a", mapOf("a" to setOf("b"), "b" to setOf(null))), path)
    }

    @Test
    fun `prepending a slot the path holds unions its successors`() {
        val suffix = SlotPath("a", mapOf("a" to setOf<String?>(null)))
        val path = prependSlots(listOf("b", "a"), suffix)
        assertEquals(SlotPath("b", mapOf("a" to setOf("a", null), "b" to setOf("a"))), path)
    }

    @Test
    fun `an empty prefix gives the suffix`() {
        val suffix = prependSlots(listOf("a"), SlotPath())
        assertSame(suffix, concatenateSlots(SlotPath(), suffix))
    }

    @Test
    fun `the end edges of the prefix lead to the start of the suffix`() {
        val prefix = prependSlots(listOf("a", "b"), SlotPath())
        val suffix = prependSlots(listOf("c"), SlotPath())
        val path = concatenateSlots(prefix, suffix)
        assertEquals(SlotPath("a", mapOf("a" to setOf("b"), "b" to setOf("c"), "c" to setOf(null))), path)
    }

    @Test
    fun `a suffix that repeats a prefix slot closes a cycle`() {
        val prefix = prependSlots(listOf("a", "b"), SlotPath())
        val suffix = prependSlots(listOf("a", "c"), SlotPath())
        val path = concatenateSlots(prefix, suffix)
        assertEquals(SlotPath("a", mapOf("a" to setOf("b", "c"), "b" to setOf("a"), "c" to setOf(null))), path)
    }
}
