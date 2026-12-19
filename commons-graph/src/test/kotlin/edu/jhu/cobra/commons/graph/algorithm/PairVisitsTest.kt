/*
 * Tests of the unordered pair enumeration (design-algorithm-pair-visits.md).
 *
 * - `eligible items are paired with later eligible items and then with the other items` -- the visit order
 * - `with every item eligible the pairs are the row order of i below j` -- the all eligible case
 * - `with no item eligible nothing is visited` -- two other items are never paired
 * - `a visit that returns false ends the enumeration` -- the result is false and no later pair is visited
 * - `fewer than two items have no pair` -- and the result is true
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class PairVisitsTest {
    private fun visits(
        items: List<Int>,
        eligible: (Int) -> Boolean,
        stopAt: Pair<Int, Int>? = null,
    ): Pair<Boolean, List<Pair<Int, Int>>> {
        val seen = mutableListOf<Pair<Int, Int>>()
        val complete =
            visitPairs(items, eligible) { first, second ->
                seen += first to second
                (first to second) != stopAt
            }
        return complete to seen
    }

    @Test
    fun `eligible items are paired with later eligible items and then with the other items`() {
        val (complete, seen) = visits(listOf(1, 2, 3, 4, 5), { it % 2 == 1 })
        assertTrue(complete)
        assertEquals(listOf(1 to 3, 1 to 5, 1 to 2, 1 to 4, 3 to 5, 3 to 2, 3 to 4, 5 to 2, 5 to 4), seen)
    }

    @Test
    fun `with every item eligible the pairs are the row order of i below j`() {
        val (complete, seen) = visits(listOf(1, 2, 3), { true })
        assertTrue(complete)
        assertEquals(listOf(1 to 2, 1 to 3, 2 to 3), seen)
    }

    @Test
    fun `with no item eligible nothing is visited`() {
        val (complete, seen) = visits(listOf(1, 2, 3), { false })
        assertTrue(complete)
        assertEquals(emptyList(), seen)
    }

    @Test
    fun `a visit that returns false ends the enumeration`() {
        val (complete, seen) = visits(listOf(1, 2, 3, 4, 5), { it % 2 == 1 }, stopAt = 1 to 2)
        assertFalse(complete)
        assertEquals(listOf(1 to 3, 1 to 5, 1 to 2), seen)
    }

    @Test
    fun `fewer than two items have no pair`() {
        assertEquals(true to emptyList(), visits(emptyList(), { true }))
        assertEquals(true to emptyList(), visits(listOf(1), { true }))
    }
}
