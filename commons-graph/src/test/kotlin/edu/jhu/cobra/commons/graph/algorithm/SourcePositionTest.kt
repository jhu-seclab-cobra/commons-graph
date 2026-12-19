/*
 * Behavioral tests for source coordinates and position-based sorting.
 *
 * - `path compares before offset` -- lexicographic path comparison takes precedence over offset
 * - `equal paths compare by offset` -- numeric offset breaks ties on identical paths
 * - `empty path at zero sorts before non-empty paths` -- unlocated coordinate precedes any named path
 * - `sortedByPosition computes keys once and keeps encounter order on ties` -- precomputed keys and stable ties
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

internal class SourcePositionTest {
    @Test
    fun `path compares before offset`() {
        val earlierPath = SourcePosition("a.php", 500)
        val laterPath = SourcePosition("b.php", 10)
        assertTrue(earlierPath < laterPath)
    }

    @Test
    fun `equal paths compare by offset`() {
        val earlierOffset = SourcePosition("a.php", 10)
        val laterOffset = SourcePosition("a.php", 50)
        assertTrue(earlierOffset < laterOffset)
    }

    @Test
    fun `empty path at zero sorts before non-empty paths`() {
        val unlocated = SourcePosition("", 0)
        val located = SourcePosition("a.php", 0)
        assertTrue(unlocated < located)
    }

    @Test
    fun `sortedByPosition computes keys once and keeps encounter order on ties`() {
        val positions = mapOf("x" to SourcePosition("a.php", 10), "y" to SourcePosition("a.php", 10))
        val items = listOf("y" to 1, "x" to 2, "y" to 3)
        var positionCalls = 0

        val sorted =
            items.asSequence().sortedByPosition(
                position = {
                    positionCalls++
                    positions.getValue(it.first)
                },
                tie = { it.first },
            )

        assertEquals(3, positionCalls)
        assertEquals(listOf("x" to 2, "y" to 1, "y" to 3), sorted)
    }
}
