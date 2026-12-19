/*
 * Behavioral tests for the history replay replayByLabel and the history SingleLabelHistory.
 *
 * - `replay groups inputs by label in recording order` -- oldest first, labels by their oldest pair
 * - `replay rejects a repeated pair with the message of the caller` -- IllegalStateException
 * - `a history lists its entries oldest first and equals by label and entries in order` -- order and equality
 */
package edu.jhu.cobra.commons.graph.index

import edu.jhu.cobra.commons.value.StoredTreeLink
import edu.jhu.cobra.commons.value.prepend
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

internal class HistoryReplayTest {
    private class Named(
        label: String,
        trees: StoredTreeLink<Int>,
    ) : SingleLabelHistory<String, Int>(label, trees)

    private fun <E> history(vararg oldestFirst: E): StoredTreeLink<E> {
        var root: StoredTreeLink<E>? = null
        for (entry in oldestFirst) root = root.prepend(entry)
        return checkNotNull(root)
    }

    @Test
    fun `replay groups inputs by label in recording order`() {
        val root = history("b" to 1, "a" to 2, "b" to 3, "a" to 4, "c" to 5)

        val grouped = root.replayByLabel { label, input -> "$label $input" }

        assertEquals(listOf("b", "a", "c"), grouped.keys.toList())
        assertEquals(listOf(1, 3), grouped.getValue("b"))
        assertEquals(listOf(2, 4), grouped.getValue("a"))
    }

    @Test
    fun `replay rejects a repeated pair with the message of the caller`() {
        val root = history("a" to 1, "b" to 1, "a" to 1)

        val failure = assertFailsWith<IllegalStateException> { root.replayByLabel { label, input -> "$label $input" } }

        assertEquals("a 1", failure.message)
    }

    @Test
    fun `a history lists its entries oldest first and equals by label and entries in order`() {
        val first = Named("a", history(1, 2, 3, 4))
        val sameEntries = Named("a", history(1, 2, 3, 4))

        assertEquals(listOf(1, 2, 3, 4), first.entries())
        assertEquals(4, first.newest)
        assertEquals(first, sameEntries)
        assertEquals(first.hashCode(), sameEntries.hashCode())
        assertNotEquals(first, Named("a", history(2, 1, 3, 4)))
        assertNotEquals(first, Named("b", history(1, 2, 3, 4)))
    }
}
