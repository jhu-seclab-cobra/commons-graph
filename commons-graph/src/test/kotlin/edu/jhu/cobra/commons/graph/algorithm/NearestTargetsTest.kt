/*
 * Tests of the nearest targets by reverse breadth-first search (design-algorithm-nearest-targets.md).
 *
 * - `a node gets its smallest distance and the first shortest successor` -- a diamond and a second target
 * - `a node that reaches no target is absent and gives no step` -- the head is not given either
 * - `a step equal to the one before it is dropped` -- head, projections and terminal
 * - `incoming is called once per reached node` -- counted against a hand count
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal class NearestTargetsTest {
    // 0 -> 1 -> 3, 0 -> 2 -> 3 and 4 -> 5, with 3 and 5 the targets; 6 leads nowhere. `incoming` lists, for each
    // node, the nodes that lead to it in the order the search takes them.
    private val incoming = mapOf(3 to listOf(1, 2), 1 to listOf(0), 2 to listOf(0), 5 to listOf(4))
    private val reads = mutableListOf<Int>()

    private fun nearest(targets: List<Int>) =
        nearestTargets(targets) { node ->
            reads += node
            incoming[node].orEmpty()
        }

    private fun path(
        nearest: NearestTargets<Int>,
        from: Int,
    ): List<Int> = nearest.steps(from, head = null, project = { it }, terminal = { null })

    @Test
    fun `a node gets its smallest distance and the first shortest successor`() {
        val nearest = nearest(listOf(3, 5))
        assertEquals(listOf(2, 1, 1, 0, 1, 0), (0..5).map { nearest.distanceOf(it) })
        assertEquals(listOf(0, 1, 3), path(nearest, 0))
        assertEquals(listOf(3), path(nearest, 3))
        assertEquals(listOf(4, 5), path(nearest, 4))
    }

    @Test
    fun `a node that reaches no target is absent and gives no step`() {
        val nearest = nearest(listOf(3))
        assertFalse(6 in nearest)
        assertNull(nearest.distanceOf(6))
        assertEquals(emptyList(), nearest.steps(6, head = 9, project = { it }, terminal = { it }))
        assertTrue(0 in nearest)
    }

    @Test
    fun `a step equal to the one before it is dropped`() {
        val nearest = nearest(listOf(3))
        // The nodes 0, 1 and 3 project to a, a and b; the head a and the terminal b equal their neighbours.
        val steps =
            nearest.steps(
                from = 0,
                head = "a",
                project = { if (it == 3) "b" else "a" },
                terminal = { "b" },
            )
        assertEquals(listOf("a", "b"), steps)
    }

    @Test
    fun `incoming is called once per reached node`() {
        nearest(listOf(3, 5))
        // 3, 5 are expanded first; then 1, 2 and 4, then 0 once although 1 and 2 both lead to it.
        assertEquals(listOf(3, 5, 1, 2, 4, 0), reads)
    }
}
