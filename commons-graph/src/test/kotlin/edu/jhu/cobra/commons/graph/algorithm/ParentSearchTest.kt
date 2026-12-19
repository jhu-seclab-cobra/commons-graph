/*
 * Tests of the memoized search up a parent chain (design-parent-chain.md).
 *
 * - `a decisive key answers and every walked key keeps the answer` -- decision at the middle of a chain
 * - `the chain end answers with the default and every walked key keeps it` -- no decisive key
 * - `a negative answer is cached and ends a later search` -- false is an answer
 * - `a cached key ends the search and runs no step` -- a second search from a deeper key
 * - `each uncached key runs one decision and one parent step` -- counts on one chain
 * - `the decision of a key runs before its parent step` -- the order the callers rely on
 * - `a search from a cached start runs no step and writes nothing` -- the cache is unchanged
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class ParentSearchTest {
    // The chain 4 -> 3 -> 2 -> 1 -> 0; key 0 has no parent.
    private val up = { key: Int -> (key - 1).takeIf { it >= 0 } }

    @Test
    fun `a decisive key answers and every walked key keeps the answer`() {
        val cache = HashMap<Int, String>()

        val answer = memoizedParentSearch(4, cache, { if (it == 2) "two" else null }, up) { "end" }

        assertEquals("two", answer)
        assertEquals(mapOf(4 to "two", 3 to "two", 2 to "two"), cache)
    }

    @Test
    fun `the chain end answers with the default and every walked key keeps it`() {
        val cache = HashMap<Int, Int>()

        val answer = memoizedParentSearch(2, cache, { null }, up) { last -> last + 100 }

        assertEquals(100, answer)
        assertEquals(mapOf(2 to 100, 1 to 100, 0 to 100), cache)
    }

    @Test
    fun `a negative answer is cached and ends a later search`() {
        val cache = HashMap<Int, Boolean>()
        memoizedParentSearch(3, cache, { null }, up) { false }
        var steps = 0

        val answer =
            memoizedParentSearch(5, cache, { null }, { key -> up(key).also { steps++ } }) { true }

        assertEquals(false, answer)
        assertEquals(2, steps)
        assertEquals(false, cache[5])
        assertEquals(false, cache[4])
    }

    @Test
    fun `a cached key ends the search and runs no step`() {
        val cache = hashMapOf(2 to "cached")
        val decided = mutableListOf<Int>()
        val stepped = mutableListOf<Int>()

        val answer =
            memoizedParentSearch(
                4,
                cache,
                { key ->
                    decided += key
                    null
                },
                { key -> up(key).also { stepped += key } },
            ) { "end" }

        assertEquals("cached", answer)
        assertEquals(listOf(4, 3), decided)
        assertEquals(listOf(4, 3), stepped)
        assertEquals(mapOf(4 to "cached", 3 to "cached", 2 to "cached"), cache)
    }

    @Test
    fun `each uncached key runs one decision and one parent step`() {
        val cache = HashMap<Int, Int>()
        var decisions = 0
        var steps = 0

        memoizedParentSearch(
            4,
            cache,
            {
                decisions++
                null
            },
            { key -> up(key).also { steps++ } },
        ) { 7 }

        assertEquals(5, decisions)
        assertEquals(5, steps)
    }

    @Test
    fun `the decision of a key runs before its parent step`() {
        val events = mutableListOf<String>()

        memoizedParentSearch(
            1,
            HashMap<Int, Int>(),
            { key -> (if (key == 0) 9 else null).also { events += "decide $key" } },
            { key -> up(key).also { events += "parent $key" } },
        ) { 0 }

        assertEquals(listOf("decide 1", "parent 1", "decide 0"), events)
    }

    @Test
    fun `a search from a cached start runs no step and writes nothing`() {
        val cache = hashMapOf(4 to "cached")
        var calls = 0

        val answer =
            memoizedParentSearch(
                4,
                cache,
                {
                    calls++
                    null
                },
                { up(it).also { calls++ } },
            ) { "end" }

        assertEquals("cached", answer)
        assertEquals(0, calls)
        assertEquals(mapOf(4 to "cached"), cache)
    }
}
