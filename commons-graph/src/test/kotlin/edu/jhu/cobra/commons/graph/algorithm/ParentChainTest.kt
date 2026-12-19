/*
 * Tests of the walks along a parent chain (design-parent-chain.md).
 *
 * - `a visit gets the start and each parent in order` -- the chain 3, 2, 1, 0
 * - `an absent start is an empty chain` -- no visit, no match, a count of zero
 * - `the first accepted item ends the walk and later parents are not read` -- one parent read per item before the match
 * - `no accepted item gives null after the whole chain` -- every item tested once
 * - `the count stops before the boundary item and reads no parent of it` -- boundary inside the chain
 * - `the count of a chain without a boundary is its length` -- the chain end stops the count
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

internal class ParentChainTest {
    // The chain 3 -> 2 -> 1 -> 0; key 0 has no parent.
    private val up = { key: Int -> (key - 1).takeIf { it >= 0 } }

    @Test
    fun `a visit gets the start and each parent in order`() {
        val visited = mutableListOf<Int>()

        forEachOnChain(3, up) { visited += it }

        assertEquals(listOf(3, 2, 1, 0), visited)
    }

    @Test
    fun `an absent start is an empty chain`() {
        val visited = mutableListOf<Int>()

        forEachOnChain(null, up) { visited += it }

        assertEquals(emptyList(), visited)
        assertNull(firstOnChain(null, up) { true })
        assertEquals(0, countOnChain(null, up) { false })
    }

    @Test
    fun `the first accepted item ends the walk and later parents are not read`() {
        val read = mutableListOf<Int>()

        val found = firstOnChain(3, { key -> up(key).also { read += key } }) { it == 2 }

        assertEquals(2, found)
        assertEquals(listOf(3), read)
    }

    @Test
    fun `no accepted item gives null after the whole chain`() {
        val tested = mutableListOf<Int>()

        val found =
            firstOnChain(3, up) { key ->
                tested += key
                false
            }

        assertNull(found)
        assertEquals(listOf(3, 2, 1, 0), tested)
    }

    @Test
    fun `the count stops before the boundary item and reads no parent of it`() {
        val read = mutableListOf<Int>()

        val count = countOnChain(3, { key -> up(key).also { read += key } }) { it == 1 }

        assertEquals(2, count)
        assertEquals(listOf(3, 2), read)
    }

    @Test
    fun `the count of a chain without a boundary is its length`() {
        assertEquals(4, countOnChain(3, up) { false })
    }
}
