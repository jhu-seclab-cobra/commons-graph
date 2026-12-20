/*
 * Tests of the depth-first walk over supplied children.
 *
 * - `the start items and children are popped last first` -- pop order of a small tree
 * - `children are read once and only when the next item is asked` -- an early stop leaves later children unread
 * - `an item without a key is yielded at each reach` -- no seen set
 * - `a key is marked when its item is popped` -- a pushed twice item is yielded once, its second pop reads no children
 * - `a pruned child is neither yielded nor entered` -- the supplied children decide
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class DepthFirstWalkTest {
    private val tree = mapOf(1 to listOf(2, 3), 2 to listOf(4, 5), 3 to listOf(6))

    @Test
    fun `the start items and children are popped last first`() {
        val walked = depthFirstSequence(listOf(1)) { tree[it].orEmpty().asSequence() }.toList()
        assertEquals(listOf(1, 3, 6, 2, 5, 4), walked)
        val severalStarts = depthFirstSequence(listOf(7, 8)) { emptySequence() }.toList()
        assertEquals(listOf(8, 7), severalStarts)
    }

    @Test
    fun `children are read once and only when the next item is asked`() {
        val reads = mutableListOf<Int>()
        val walk =
            depthFirstSequence(listOf(1)) {
                reads += it
                tree[it].orEmpty().asSequence()
            }
        assertEquals(1, walk.first())
        assertEquals(emptyList(), reads)
        assertEquals(listOf(1, 3), walk.take(2).toList())
        assertEquals(listOf(1), reads)
    }

    @Test
    fun `an item without a key is yielded at each reach`() {
        val diamond = mapOf(1 to listOf(2, 3), 2 to listOf(4), 3 to listOf(4))
        assertEquals(listOf(1, 3, 4, 2, 4), depthFirstSequence(listOf(1)) { diamond[it].orEmpty().asSequence() }.toList())
    }

    @Test
    fun `a key is marked when its item is popped`() {
        val diamond = mapOf(1 to listOf(2, 3), 2 to listOf(4), 3 to listOf(4), 4 to listOf(5))
        val reads = mutableListOf<Int>()
        val walked =
            depthFirstSequence(
                start = listOf(1),
                children = {
                    reads += it
                    diamond[it].orEmpty().asSequence()
                },
                keyOf = { it },
            ).toList()
        assertEquals(listOf(1, 3, 4, 5, 2), walked)
        assertEquals(listOf(1, 3, 4, 5, 2), reads)
    }

    @Test
    fun `a pruned child is neither yielded nor entered`() {
        val walked =
            depthFirstSequence(listOf(1)) { tree[it].orEmpty().asSequence().filterNot { child -> child == 2 } }.toList()
        assertEquals(listOf(1, 3, 6), walked)
    }
}
