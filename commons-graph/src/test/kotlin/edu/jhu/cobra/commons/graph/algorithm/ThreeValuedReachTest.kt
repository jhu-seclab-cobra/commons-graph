/*
 * Tests of the three-valued reachability (design-algorithm-three-valued-reach.md).
 *
 * - `a reached goal is true` -- path of two steps, every state complete
 * - `a goal behind an incomplete state is true` -- the incomplete state is expanded
 * - `a miss with an incomplete state is null` -- incomplete middle state, and an incomplete start
 * - `a miss with every state complete is false` -- no goal
 * - `a cycle ends the search` -- a graph with a cycle and no goal, false then null
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class ThreeValuedReachTest {
    private fun reach(
        graph: Map<Int, List<Int>>,
        incomplete: Set<Int> = emptySet(),
    ): Boolean? =
        reachesOrUnknown(
            start = 0,
            neighbors = { graph[it].orEmpty() },
            isGoal = { it == 9 },
            isIncomplete = { it in incomplete },
        )

    @Test
    fun `a reached goal is true`() {
        assertEquals(true, reach(mapOf(0 to listOf(1), 1 to listOf(9))))
    }

    @Test
    fun `a goal behind an incomplete state is true`() {
        assertEquals(true, reach(mapOf(0 to listOf(1), 1 to listOf(9)), incomplete = setOf(1)))
    }

    @Test
    fun `a miss with an incomplete state is null`() {
        assertEquals(null, reach(mapOf(0 to listOf(1), 1 to listOf(2)), incomplete = setOf(2)))
        assertEquals(null, reach(mapOf(0 to listOf(1)), incomplete = setOf(0)))
    }

    @Test
    fun `a miss with every state complete is false`() {
        assertEquals(false, reach(mapOf(0 to listOf(1, 2), 1 to listOf(3))))
    }

    @Test
    fun `a cycle ends the search`() {
        val cycle = mapOf(0 to listOf(1), 1 to listOf(0))

        assertEquals(false, reach(cycle))
        assertEquals(null, reach(cycle, incomplete = setOf(1)))
    }
}
