/*
 * Backward search for terminal answers.
 * - `a terminal can answer null` checks that null is a result.
 * - `an empty predecessor list gives no answer` distinguishes a present list from a terminal.
 * - `a shared state is read once even on a cycle` counts reads after repeated pushes.
 * - `answers keep their first position in pop order` checks seed and predecessor order and equal answers.
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class TerminalAnswersTest {
    @Test
    internal fun `a terminal can answer null`() {
        val answers = collectTerminalAnswers<Int, String?>(listOf(1)) { _, terminal -> terminal(null) }

        assertEquals(setOf<String?>(null), answers)
    }

    @Test
    internal fun `an empty predecessor list gives no answer`() {
        val answers = collectTerminalAnswers<Int, Int>(listOf(1)) { _, _ -> emptyList() }

        assertEquals(emptySet(), answers)
    }

    @Test
    internal fun `a shared state is read once even on a cycle`() {
        val reads = mutableListOf<Int>()
        val prior = mapOf(1 to listOf(2, 3), 3 to listOf(2), 2 to listOf(1))

        collectTerminalAnswers<Int, Int>(listOf(1)) { state, terminal ->
            reads += state
            prior[state] ?: terminal(state)
        }

        assertEquals(listOf(1, 3, 2), reads)
    }

    @Test
    internal fun `answers keep their first position in pop order`() {
        val answers = collectTerminalAnswers<Int, Int>(listOf(5, 2)) { state, terminal ->
            if (state == 2) listOf(3, 4, 6, 7) else terminal(state % 3)
        }

        assertEquals(listOf(1, 0, 2), answers.toList())
    }
}
