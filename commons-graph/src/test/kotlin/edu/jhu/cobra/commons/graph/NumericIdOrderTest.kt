/*
 * Tests of the numeric ID order (design-numeric-id-order.md).
 *
 * - `a smaller number comes first even with fewer digits` -- AST_9 before AST_10
 * - `the prefix is compared before the number` -- ADG_20 before AST_3
 * - `a text that is not a number sorts last in its prefix` -- AST_10 before AST_x
 * - `the whole text breaks a tie` -- equal numbers, keyed IDs
 * - `a text without a separator is its own prefix and number text` -- no separator
 * - `the separator is a parameter` -- another character
 */
package edu.jhu.cobra.commons.graph

import kotlin.test.Test
import kotlin.test.assertEquals

internal class NumericIdOrderTest {
    private val order = numericIdOrder('_')

    private fun sorted(vararg ids: String) = ids.sortedWith(order)

    @Test
    fun `a smaller number comes first even with fewer digits`() {
        assertEquals(listOf("AST_9", "AST_10"), sorted("AST_10", "AST_9"))
    }

    @Test
    fun `the prefix is compared before the number`() {
        assertEquals(listOf("ADG_20", "AST_3"), sorted("AST_3", "ADG_20"))
    }

    @Test
    fun `a text that is not a number sorts last in its prefix`() {
        assertEquals(listOf("AST_10", "AST_x"), sorted("AST_x", "AST_10"))
    }

    @Test
    fun `the whole text breaks a tie`() {
        assertEquals(listOf("AST_a.2", "AST_b.2"), sorted("AST_b.2", "AST_a.2"))
        assertEquals(listOf("AST_05", "AST_5"), sorted("AST_5", "AST_05"))
    }

    @Test
    fun `a text without a separator is its own prefix and number text`() {
        assertEquals(listOf("12", "7x", "b"), sorted("b", "7x", "12"))
    }

    @Test
    fun `the separator is a parameter`() {
        assertEquals(listOf("n:2", "n:10"), listOf("n:10", "n:2").sortedWith(numericIdOrder(':')))
    }
}
