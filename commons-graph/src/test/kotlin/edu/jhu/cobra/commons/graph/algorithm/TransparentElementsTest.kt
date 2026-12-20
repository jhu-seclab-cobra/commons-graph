/*
 * Expansion of selected list elements.
 * - `no selection keeps the original list with repeats` checks identity and skips key reads.
 * - `only input occurrences are tested and expanded` checks one level and the number of calls.
 * - `a caller can expand recursively` checks replacement through a second list.
 * - `the first element of each key wins after replacement` checks duplicates across the replacement.
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

internal class TransparentElementsTest {
    @Test
    internal fun `no selection keeps the original list with repeats`() {
        val items = listOf(1, 1)
        val result = items.expandTransparentBy({ false }, { error("unexpected key") }) { error("unexpected expansion") }

        assertSame(items, result)
    }

    @Test
    internal fun `only input occurrences are tested and expanded`() {
        val tested = mutableListOf<Int>()
        val expanded = mutableListOf<Int>()
        val result = listOf(1, 2, 2, 3).expandTransparentBy(
            transparent = { item ->
                tested += item
                item % 2 == 0
            },
            keyOf = { it },
        ) { item ->
            expanded += item
            sequenceOf(4)
        }

        assertEquals(listOf(1, 2, 2, 3), tested)
        assertEquals(listOf(2, 2), expanded)
        assertEquals(listOf(1, 4, 3), result)
    }

    @Test
    internal fun `a caller can expand recursively`() {
        val children = mapOf(1 to listOf(2, 3), 2 to listOf(4))
        fun read(item: Int): List<Int> =
            children.getValue(item).expandTransparentBy(children::containsKey, { it }) { read(it).asSequence() }

        assertEquals(listOf(4, 3), read(1))
    }

    @Test
    internal fun `the first element of each key wins after replacement`() {
        val items = listOf("a1", "a2", "group", "b2")
        val result = items.expandTransparentBy({ it == "group" }, { it.first() }) { sequenceOf("b1", "a3") }

        assertEquals(listOf("a1", "b1"), result)
    }
}
