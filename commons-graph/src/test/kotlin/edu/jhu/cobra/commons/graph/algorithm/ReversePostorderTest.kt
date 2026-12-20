/*
 * Reverse finish order from one root.
 * - `a chain starts at the root` checks the direction of the result.
 * - `siblings finish in successor order` checks reversal across a branch.
 * - `a cycle leaves the root marked` checks discovery before descent.
 * - `a shared key has one iterator` checks the first path and successor requests.
 * - `a deep chain finishes iteratively` checks independence from call stack depth.
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class ReversePostorderTest {
    @Test
    fun `a chain starts at the root`() {
        assertEquals(listOf(0, 1, 2), reversePostorder(0) { if (it < 2) listOf(it + 1) else emptyList() })
    }

    @Test
    fun `siblings finish in successor order`() {
        assertEquals(listOf(0, 2, 1), reversePostorder(0) { if (it == 0) listOf(1, 2) else emptyList() })
    }

    @Test
    fun `a cycle leaves the root marked`() {
        assertEquals(listOf(0, 1), reversePostorder(0) { listOf(1 - it) })
    }

    @Test
    fun `a shared key has one iterator`() {
        val edges = mapOf(0 to listOf(1, 2), 1 to listOf(3), 2 to listOf(3))
        val reads = mutableListOf<Int>()
        val order = reversePostorder(0) { key ->
            reads += key
            edges[key].orEmpty()
        }
        assertEquals(listOf(0, 2, 1, 3), order)
        assertEquals(listOf(0, 1, 3, 2), reads)
    }

    @Test
    fun `a deep chain finishes iteratively`() {
        val depth = 100_000
        val order = reversePostorder(1) { if (it < depth) listOf(it + 1) else emptyList() }
        assertEquals(depth, order.size)
        assertEquals(depth, order.last())
    }
}
