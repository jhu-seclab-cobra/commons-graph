/*
 * Tests of the backward search with an answer cache (design-closures.md).
 *
 * - `a match stores true along the path back to the start and nothing else` -- a side branch stays out of the cache
 * - `no match stores false for every key the search reached` -- start included
 * - `a later search stops at a cached key` -- a cached false is skipped, a cached true is a match without a test
 * - `a cached start answers without a read` -- no predecessor call
 * - `the start is not tested and a key is tested once` -- two paths to one predecessor
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class BackwardSearchTest {
    // Predecessors by key: 1 follows 2 and 3; 2 follows 4; 3 follows 4; 4 follows 5; 5 and 6 follow nothing.
    private val before = mapOf(1 to listOf(2, 3), 2 to listOf(4), 3 to listOf(4), 4 to listOf(5))

    // A match test that records each key it is asked about and accepts none.
    private fun rejecting(tested: MutableList<Int>): (Int) -> Boolean =
        { key ->
            tested += key
            false
        }

    @Test
    fun `a match stores true along the path back to the start and nothing else`() {
        val cache = HashMap<Int, Boolean>()

        val found = memoizedBackwardSearch(1, cache, { before[it].orEmpty() }) { it == 4 }

        assertEquals(true, found)
        assertEquals(mapOf(1 to true, 2 to true, 4 to true), cache)
    }

    @Test
    fun `no match stores false for every key the search reached`() {
        val cache = HashMap<Int, Boolean>()

        val found = memoizedBackwardSearch(1, cache, { before[it].orEmpty() }) { false }

        assertEquals(false, found)
        assertEquals(mapOf(1 to false, 2 to false, 3 to false, 4 to false, 5 to false), cache)
    }

    @Test
    fun `a later search stops at a cached key`() {
        val cache = hashMapOf(2 to false, 3 to true)
        val tested = mutableListOf<Int>()

        val found = memoizedBackwardSearch(1, cache, { before[it].orEmpty() }, rejecting(tested))

        assertEquals(true, found)
        assertEquals(emptyList(), tested)
        assertEquals(mapOf(1 to true, 2 to false, 3 to true), cache)
    }

    @Test
    fun `a cached start answers without a read`() {
        val cache = hashMapOf(1 to false)
        var reads = 0

        val found =
            memoizedBackwardSearch(
                1,
                cache,
                {
                    reads++
                    before[it].orEmpty()
                },
            ) { true }

        assertEquals(false, found)
        assertEquals(0, reads)
    }

    @Test
    fun `the start is not tested and a key is tested once`() {
        val tested = mutableListOf<Int>()

        memoizedBackwardSearch(1, HashMap(), { before[it].orEmpty() }, rejecting(tested))

        assertEquals(listOf(2, 3, 4, 5), tested)
    }
}
