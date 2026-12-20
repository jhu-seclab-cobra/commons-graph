/*
 * Tests of the prefix tree and its shape (design-algorithm-prefix-tree.md).
 *
 * - `sequences with a common prefix share one node for the prefix` -- node count and children by key
 * - `keys compare by equals and hashCode` -- equal keys that are different objects reuse one child
 * - `an empty sequence adds no node and no sequence leaves the root alone` -- the root without children
 * - `equal trees have equal shapes` -- structural equality and hash code of the shape
 * - `a shape read before an add does not change` -- the copy of the children
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

internal class PrefixTreeTest {
    private fun size(node: PrefixTree<String>): Int = 1 + node.children.values.sumOf(::size)

    @Test
    fun `sequences with a common prefix share one node for the prefix`() {
        val tree = PrefixTree.of(listOf(listOf("a", "b", "c"), listOf("a", "b", "d"), listOf("a", "e")))
        assertEquals(setOf("a"), tree.children.keys)
        val a = tree.children.getValue("a")
        assertEquals(setOf("b", "e"), a.children.keys)
        val b = a.children.getValue("b")
        assertEquals(setOf("c", "d"), b.children.keys)
        assertEquals(6, size(tree))
    }

    @Test
    fun `keys compare by equals and hashCode`() {
        val tree = PrefixTree.of(listOf(listOf(String(charArrayOf('k'))), listOf(String(charArrayOf('k')))))
        assertEquals(2, size(tree))
    }

    @Test
    fun `an empty sequence adds no node and no sequence leaves the root alone`() {
        assertEquals(1, size(PrefixTree.of(emptyList())))
        assertEquals(1, size(PrefixTree.of(listOf(emptyList<String>()))))
        assertTrue(PrefixTree.of(emptyList<List<String>>()).children.isEmpty())
    }

    @Test
    fun `equal trees have equal shapes`() {
        val first = PrefixTree.of(listOf(listOf("a", "b"), listOf("c")))
        val second = PrefixTree.of(listOf(listOf("c"), listOf("a", "b")))
        assertEquals(first.shape, second.shape)
        assertEquals(first.shape.hashCode(), second.shape.hashCode())
        assertNotEquals(first.shape, PrefixTree.of(listOf(listOf("a", "b"))).shape)
    }

    @Test
    fun `a shape read before an add does not change`() {
        val tree = PrefixTree.of(listOf(listOf("a")))
        val before = tree.shape
        tree.add(listOf("b"))
        assertEquals(setOf("a"), before.children.keys)
        assertEquals(setOf("a", "b"), tree.children.keys)
    }
}
