/*
 * Tests of IPoset.inheritanceOrder (design-inheritance-order.md).
 *
 * - `the order lists the label, its ancestors in getAncestors order and the infimum last` -- chain with a diamond
 * - `a named parent that is the infimum is listed once, last`
 * - `a label with no ancestors lists itself and the infimum`
 * - `the infimum lists only itself`
 * - `the order reads getAncestors once`
 */
package edu.jhu.cobra.commons.graph.poset

import edu.jhu.cobra.commons.graph.storage.NativeStorageImpl
import kotlin.test.Test
import kotlin.test.assertEquals

internal class InheritanceOrderTest {
    private val poset = PosetDftImpl(NativeStorageImpl())

    @Test
    fun `the order lists the label, its ancestors in getAncestors order and the infimum last`() {
        val a = Label("a")
        val b = Label("b")
        val c = Label("c")
        val d = Label("d")
        poset.setParents(a, mapOf("left" to b, "right" to c))
        poset.setParents(b, mapOf("up" to d))
        poset.setParents(c, mapOf("up" to d))

        val order = poset.inheritanceOrder(a)

        assertEquals(listOf(a, b, c, d, Label.INFIMUM), order)
        assertEquals(listOf(a) + poset.getAncestors(a).toList() + Label.INFIMUM, order)
    }

    @Test
    fun `a named parent that is the infimum is listed once, last`() {
        val (a, b) = listOf("a", "b").map(::Label)
        poset.setParents(a, mapOf("base" to Label.INFIMUM, "next" to b))

        assertEquals(listOf(a, b, Label.INFIMUM), poset.inheritanceOrder(a))
    }

    @Test
    fun `a label with no ancestors lists itself and the infimum`() {
        val a = Label("a")

        assertEquals(listOf(a, Label.INFIMUM), poset.inheritanceOrder(a))
    }

    @Test
    fun `the infimum lists only itself`() {
        assertEquals(listOf(Label.INFIMUM), poset.inheritanceOrder(Label.INFIMUM))
    }

    @Test
    fun `the order reads getAncestors once`() {
        val a = Label("a")
        var reads = 0
        val counting =
            object : IPoset by poset {
                override fun getAncestors(label: Label): Sequence<Label> {
                    reads++
                    return poset.getAncestors(label)
                }
            }

        counting.inheritanceOrder(a)

        assertEquals(1, reads)
    }
}
