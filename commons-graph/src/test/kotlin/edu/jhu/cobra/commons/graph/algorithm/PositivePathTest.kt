/*
 * Tests of the positive-length search with counted neighbor and test calls (design-positive-search.md).
 *
 * - `the search stops at the first match and tests the neighbors of a node before the next expansion` -- queue order
 * - `a neighbor reached twice is tested once and expanded once` -- two paths to one neighbor, no match
 * - `a cycle back to the start is a path of positive length` -- the start is tested as a neighbor
 * - `the start is expanded once and never tested unless a neighbor reaches it` -- no match, a cycle through the start
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class PositivePathTest {
    private val expanded = mutableListOf<Int>()
    private val tested = mutableListOf<Int>()

    private fun search(
        graph: Map<Int, List<Int>>,
        matching: Set<Int> = emptySet(),
    ): Boolean =
        hasPositivePathTo(
            start = 0,
            neighbors = { node ->
                expanded += node
                graph[node].orEmpty()
            },
            matches = { node ->
                tested += node
                node in matching
            },
        )

    @Test
    fun `the search stops at the first match and tests the neighbors of a node before the next expansion`() {
        val graph = mapOf(0 to listOf(1, 2), 1 to listOf(3, 4), 2 to listOf(5))

        assertTrue(search(graph, matching = setOf(3, 5)))
        assertEquals(listOf(0, 1), expanded)
        assertEquals(listOf(1, 2, 3), tested)
    }

    @Test
    fun `a neighbor reached twice is tested once and expanded once`() {
        val graph = mapOf(0 to listOf(1, 2), 1 to listOf(3), 2 to listOf(3, 1))

        assertFalse(search(graph))
        assertEquals(listOf(0, 1, 2, 3), expanded)
        assertEquals(listOf(1, 2, 3), tested)
    }

    @Test
    fun `a cycle back to the start is a path of positive length`() {
        assertTrue(search(mapOf(0 to listOf(1), 1 to listOf(0)), matching = setOf(0)))
        assertEquals(listOf(1, 0), tested)
    }

    @Test
    fun `the start is expanded once and never tested unless a neighbor reaches it`() {
        assertFalse(search(mapOf(0 to listOf(1), 1 to listOf(2), 2 to listOf(0)), matching = setOf(9)))
        assertEquals(listOf(0, 1, 2), expanded)
        assertEquals(listOf(1, 2, 0), tested)
    }
}
