/**
 * Behavioral tests for the object walk: the identifiers of the objects reachable from the seeds, visited once each by
 * reference identity in left-first order.
 *
 * - `no seeds give no identifiers` -- an empty seed list yields an empty set and reads nothing
 * - `an object without identifiers contributes none` -- a seed that carries nothing still leads to its successors
 * - `identifiers come in left-first depth-first order` -- the first successor's whole subtree precedes the second
 * - `a shared object is visited once` -- two paths to one object read it once
 * - `a cycle ends the walk` -- an object that reaches itself again is not visited again
 * - `equal but distinct objects are both visited` -- identity decides, not equals
 * - `a chain of 100000 objects runs on the default stack` -- no recursion per object
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class ObjectWalkTest {
    private open class Item(
        val ids: List<String>,
        var next: List<Item> = emptyList(),
    )

    // Every instance equals every other one, so only reference identity tells them apart.
    private class Equal(
        ids: List<String>,
    ) : Item(ids) {
        override fun equals(other: Any?): Boolean = other is Equal

        override fun hashCode(): Int = 0
    }

    private fun walk(
        seeds: List<Item>,
        onVisit: (Item) -> Unit = {},
    ): Set<String> =
        collectObjectIds(
            seeds = seeds,
            successors = { item ->
                onVisit(item)
                item.next
            },
            identifiersOf = { it.ids },
        )

    @Test
    fun `no seeds give no identifiers`() {
        var reads = 0
        assertEquals(emptySet(), walk(emptyList()) { reads++ })
        assertEquals(0, reads)
    }

    @Test
    fun `an object without identifiers contributes none`() {
        val leaf = Item(listOf("leaf"))
        assertEquals(setOf("leaf"), walk(listOf(Item(emptyList(), listOf(leaf)))))
        assertEquals(emptySet(), walk(listOf(Item(emptyList()))))
    }

    @Test
    fun `identifiers come in left-first depth-first order`() {
        val left = Item(listOf("l1"), listOf(Item(listOf("l2"))))
        val right = Item(listOf("r1"))
        val root = Item(listOf("root"), listOf(left, right))
        assertEquals(listOf("root", "l1", "l2", "r1"), walk(listOf(root)).toList())
        assertEquals(listOf("r1", "root", "l1", "l2"), walk(listOf(right, root)).toList())
    }

    @Test
    fun `a shared object is visited once`() {
        val shared = Item(listOf("s"))
        val root = Item(listOf("root"), listOf(Item(emptyList(), listOf(shared)), Item(emptyList(), listOf(shared))))
        val visits = mutableListOf<Item>()
        assertEquals(listOf("root", "s"), walk(listOf(root, shared)) { visits += it }.toList())
        assertEquals(1, visits.count { it === shared })
    }

    @Test
    fun `a cycle ends the walk`() {
        val a = Item(listOf("a"))
        val b = Item(listOf("b"), listOf(a))
        a.next = listOf(b, a)
        assertEquals(listOf("a", "b"), walk(listOf(a)).toList())
    }

    @Test
    fun `equal but distinct objects are both visited`() {
        val first = Equal(listOf("first"))
        val second = Equal(listOf("second"))
        assertEquals(listOf("first", "second"), walk(listOf(first, second)).toList())
    }

    @Test
    fun `a chain of 100000 objects runs on the default stack`() {
        val length = 100_000
        var head = Item(listOf("n$length"))
        for (index in length - 1 downTo 0) head = Item(listOf("n$index"), listOf(head))
        assertEquals(length + 1, walk(listOf(head)).size)
    }
}
