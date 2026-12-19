/*
 * Tests of the single-parent chain (design-algorithm-single-parent-chain.md).
 *
 * - `a chain of single parents ends at the root` -- states in order, end ROOT
 * - `a parent whose key was met before ends the walk and is not given` -- a cycle, end REPEATED
 * - `a state with two parents ends the walk after that state` -- end FORKED
 * - `unavailable parents end the walk after that state` -- end UNAVAILABLE
 * - `the parents of a state are asked only when the next state is asked for` -- a consumer that stops at a match
 * - `an uncounted start is given again when the walk returns to it` -- countsStart false
 * - `the end is unknown until the states are exhausted` -- null before the last state
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

internal class SingleParentChainTest {
    private val asked = mutableListOf<Int>()

    private fun chain(
        links: Map<Int, List<Int>?>,
        countsStart: Boolean = true,
    ) = SingleParentChain(0, keyOf = { it }, countsStart = countsStart) { state ->
        asked += state
        links[state]
    }

    @Test
    fun `a chain of single parents ends at the root`() {
        val chain = chain(mapOf(0 to listOf(1), 1 to listOf(2), 2 to emptyList()))

        assertEquals(listOf(0, 1, 2), chain.states.toList())
        assertEquals(SingleParentChain.End.ROOT, chain.end)
        assertEquals(listOf(0, 1, 2), asked)
    }

    @Test
    fun `a parent whose key was met before ends the walk and is not given`() {
        val chain = chain(mapOf(0 to listOf(1), 1 to listOf(2), 2 to listOf(1)))

        assertEquals(listOf(0, 1, 2), chain.states.toList())
        assertEquals(SingleParentChain.End.REPEATED, chain.end)
        assertEquals(listOf(0, 1, 2), asked)
    }

    @Test
    fun `a state with two parents ends the walk after that state`() {
        val chain = chain(mapOf(0 to listOf(1), 1 to listOf(2, 3)))

        assertEquals(listOf(0, 1), chain.states.toList())
        assertEquals(SingleParentChain.End.FORKED, chain.end)
    }

    @Test
    fun `unavailable parents end the walk after that state`() {
        val chain = chain(mapOf(0 to listOf(1), 1 to null))

        assertEquals(listOf(0, 1), chain.states.toList())
        assertEquals(SingleParentChain.End.UNAVAILABLE, chain.end)
    }

    @Test
    fun `the parents of a state are asked only when the next state is asked for`() {
        val chain = chain(mapOf(0 to listOf(1), 1 to listOf(2), 2 to emptyList()))

        assertEquals(true, chain.states.any { it == 1 })
        assertEquals(listOf(0), asked)
        assertNull(chain.end)
    }

    @Test
    fun `an uncounted start is given again when the walk returns to it`() {
        val links = mapOf(0 to listOf(1), 1 to listOf(0))

        val counted = chain(links)
        assertEquals(listOf(0, 1), counted.states.toList())
        assertEquals(SingleParentChain.End.REPEATED, counted.end)

        val uncounted = chain(links, countsStart = false)
        assertEquals(listOf(0, 1, 0), uncounted.states.toList())
        assertEquals(SingleParentChain.End.REPEATED, uncounted.end)
    }

    @Test
    fun `the end is unknown until the states are exhausted`() {
        val chain = chain(mapOf(0 to listOf(1), 1 to emptyList()))
        val iterator = chain.states.iterator()

        assertEquals(0, iterator.next())
        assertNull(chain.end)
        assertEquals(1, iterator.next())
        assertNull(chain.end)
        assertEquals(false, iterator.hasNext())
        assertEquals(SingleParentChain.End.ROOT, chain.end)
    }
}
