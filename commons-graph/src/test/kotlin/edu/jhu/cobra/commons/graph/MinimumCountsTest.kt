/*
 * Minimum counts over the maps containing each key.
 * - `one source contributes only requested keys` checks selection.
 * - `the smaller recorded count wins` checks minima in both source orders.
 * - `a missing entry contributes no count` checks keys held by one map each.
 * - `the comparator orders the result` checks iteration order.
 * - `a missing key fails by name` checks the failure type and message.
 */
package edu.jhu.cobra.commons.graph

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class MinimumCountsTest {
    @Test
    fun `one source contributes only requested keys`() {
        val source = mapOf("a" to Int.MAX_VALUE, "b" to 2)
        assertEquals(mapOf("a" to Int.MAX_VALUE), minimumCounts(setOf("a"), listOf(source), naturalOrder()))
    }

    @Test
    fun `the smaller recorded count wins`() {
        val sources = listOf(mapOf("a" to 3), mapOf("a" to 1))
        assertEquals(mapOf("a" to 1), minimumCounts(setOf("a"), sources, naturalOrder()))
        assertEquals(mapOf("a" to 1), minimumCounts(setOf("a"), sources.reversed(), naturalOrder()))
    }

    @Test
    fun `a missing entry contributes no count`() {
        val sources = listOf(mapOf("a" to 4), mapOf("b" to 2))
        assertEquals(mapOf("a" to 4, "b" to 2), minimumCounts(setOf("a", "b"), sources, naturalOrder()))
    }

    @Test
    fun `the comparator orders the result`() {
        val source = mapOf("a" to 1, "b" to 2)
        val counts = minimumCounts(source.keys, listOf(source), reverseOrder())
        assertEquals(listOf("b", "a"), counts.keys.toList())
    }

    @Test
    fun `a missing key fails by name`() {
        val failure = assertFailsWith<NoSuchElementException> {
            minimumCounts(setOf("absent"), listOf(mapOf("other" to 0)), naturalOrder())
        }
        assertContains(failure.message.orEmpty(), "absent")
    }
}
