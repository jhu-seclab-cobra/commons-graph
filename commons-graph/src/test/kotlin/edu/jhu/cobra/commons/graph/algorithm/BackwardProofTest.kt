/*
 * Tests of the bounded backward proof (design-algorithm-backward-proof.md).
 *
 * - `the proof holds when every path ends at a goal` -- two paths to one goal
 * - `a point that is not admitted fails the proof` -- admit false on a middle point
 * - `open predecessors fail the proof` -- null from a point
 * - `a proof that never reaches a goal fails` -- an empty list ends the path, no goal
 * - `a goal point expands nothing` -- predecessors of the goal are not asked
 * - `a point seen before is spent once` -- a diamond
 * - `an exhausted budget fails the proof` -- spend false at the second point
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class BackwardProofTest {
    private val spent = mutableListOf<Int>()
    private val expanded = mutableListOf<Int>()
    private var budget = Int.MAX_VALUE

    private fun prove(
        before: Map<Int, List<Int>?>,
        admitted: (Int) -> Boolean = { true },
    ): Boolean =
        provesBackwardToGoal(
            start = 0,
            isGoal = { it == 9 },
            admit = {
                spent += it
                admitted(it)
            },
            predecessors = {
                expanded += it
                before[it]
            },
            spend = { budget-- > 0 },
        )

    @Test
    fun `the proof holds when every path ends at a goal`() {
        assertTrue(prove(mapOf(0 to listOf(1, 2), 1 to listOf(9), 2 to listOf(9))))
        assertEquals(listOf(0, 2, 9, 1), spent)
    }

    @Test
    fun `a point that is not admitted fails the proof`() {
        assertFalse(prove(mapOf(0 to listOf(1), 1 to listOf(9)), admitted = { it != 1 }))
        assertEquals(listOf(0, 1), spent)
    }

    @Test
    fun `open predecessors fail the proof`() {
        assertFalse(prove(mapOf(0 to listOf(1, 2), 1 to listOf(9), 2 to null)))
        assertEquals(listOf(0, 2), spent)
    }

    @Test
    fun `a proof that never reaches a goal fails`() {
        assertFalse(prove(mapOf(0 to listOf(1), 1 to emptyList())))
        assertEquals(listOf(0, 1), expanded)
    }

    @Test
    fun `a goal point expands nothing`() {
        assertTrue(prove(mapOf(0 to listOf(9), 9 to null)))
        assertEquals(listOf(0), expanded)
    }

    @Test
    fun `a point seen before is spent once`() {
        assertTrue(prove(mapOf(0 to listOf(1, 2), 1 to listOf(3), 2 to listOf(3), 3 to listOf(9))))
        assertEquals(1, spent.count { it == 3 })
    }

    @Test
    fun `an exhausted budget fails the proof`() {
        budget = 1

        assertFalse(prove(mapOf(0 to listOf(9))))
        assertEquals(listOf(0), spent)
    }
}
