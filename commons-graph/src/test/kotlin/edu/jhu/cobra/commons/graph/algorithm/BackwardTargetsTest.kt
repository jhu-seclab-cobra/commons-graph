/*
 * Tests of backwardTargets (design-algorithm-backward-targets.md).
 *
 * - `a target before the last jump of its key is marked` -- the jump starts later
 * - `a target after the last jump of its key is not marked` -- the jump starts earlier
 * - `a jump that starts where the target starts does not mark it` -- the comparison is strict
 * - `a target whose key no jump has is not marked` -- no jump of the key
 * - `the largest start of several jumps of one key decides` -- two jumps of one key
 * - `targets of one key are answered each by its own start, in order` -- two targets of one key
 * - `a body of thousands of targets and jumps is answered in one pass over each` -- growth check
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

internal class BackwardTargetsTest {
    private data class Stmt(
        val key: String,
        val start: Long,
    )

    private fun marks(
        jumps: List<Stmt>,
        targets: List<Stmt>,
    ) = backwardTargets(jumps, targets, Stmt::key, Stmt::key, Stmt::start)

    @Test
    fun `a target before the last jump of its key is marked`() {
        assertEquals(listOf(true), marks(listOf(Stmt("a", 9)), listOf(Stmt("a", 3))))
    }

    @Test
    fun `a target after the last jump of its key is not marked`() {
        assertEquals(listOf(false), marks(listOf(Stmt("a", 3)), listOf(Stmt("a", 9))))
    }

    @Test
    fun `a jump that starts where the target starts does not mark it`() {
        assertEquals(listOf(false), marks(listOf(Stmt("a", 5)), listOf(Stmt("a", 5))))
    }

    @Test
    fun `a target whose key no jump has is not marked`() {
        assertEquals(listOf(false, true), marks(listOf(Stmt("b", 9)), listOf(Stmt("a", 1), Stmt("b", 1))))
    }

    @Test
    fun `the largest start of several jumps of one key decides`() {
        val jumps = listOf(Stmt("a", 8), Stmt("a", 2))
        assertEquals(listOf(true, false), marks(jumps, listOf(Stmt("a", 5), Stmt("a", 8))))
    }

    @Test
    fun `targets of one key are answered each by its own start, in order`() {
        val answers = marks(listOf(Stmt("a", 6)), listOf(Stmt("a", 9), Stmt("a", 1), Stmt("a", 6), Stmt("a", 5)))
        assertEquals(listOf(false, true, false, true), answers)
    }

    @Test
    fun `a body of thousands of targets and jumps is answered in one pass over each`() {
        val size = 5_000
        var keyCalls = 0
        val targets = List(size) { Stmt("l$it", 2L * it) }
        val jumps = List(size) { Stmt("l$it", 2L * it + 1) }
        val counted = { stmt: Stmt ->
            keyCalls++
            stmt.key
        }
        val answers = backwardTargets(jumps, targets, counted, counted, Stmt::start)
        assertTrue(answers.all { it })
        assertEquals(2 * size, keyCalls)
    }
}
