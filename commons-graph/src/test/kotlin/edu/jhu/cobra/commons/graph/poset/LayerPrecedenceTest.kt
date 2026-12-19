/*
 * Tests of the layer precedence (design-layer-precedence.md).
 *
 * - `an active label wins over a nearer frozen label and the frozen layer is not read` -- no frozen read
 * - `a frozen label of a written context is skipped` -- the next label decides
 * - `a frozen label whose context no active label wrote is selected` -- the frozen layer is read once for two labels
 * - `no label that holds an edge gives null` -- also for no edge
 */
package edu.jhu.cobra.commons.graph.poset

import edu.jhu.cobra.commons.graph.storage.StorageLayer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

internal class LayerPrecedenceTest {
    private class Edge(
        val name: String,
        val active: Set<Label>,
        val frozen: Set<Label>,
    )

    private val a = Label("a")
    private val b = Label("b")
    private val c = Label("c")

    // `a` and `b` share one context, `c` is its own.
    private val contextOf = { label: Label -> if (label == c) c else a }
    private var frozenReads = 0

    private fun select(
        edges: List<Edge>,
        labels: List<Label>,
    ): Triple<List<String>, Label, StorageLayer>? =
        selectByLayer(
            edges,
            labels,
            active = { it.active },
            frozen = {
                frozenReads++
                it.frozen
            },
            contextOf = contextOf,
        ) { chosen, label, layer -> Triple(chosen.map { it.name }, label, layer) }

    @Test
    fun `an active label wins over a nearer frozen label and the frozen layer is not read`() {
        val edges = listOf(Edge("x", setOf(b), setOf(a)), Edge("y", setOf(b), emptySet()))
        assertEquals(Triple(listOf("x", "y"), b, StorageLayer.ACTIVE), select(edges, listOf(a, b)))
        assertEquals(0, frozenReads)
    }

    @Test
    fun `a frozen label of a written context is skipped`() {
        val edges = listOf(Edge("x", setOf(b), setOf(a)), Edge("y", emptySet(), setOf(c)))
        assertEquals(Triple(listOf("y"), c, StorageLayer.FROZEN), select(edges, listOf(a, c)))
    }

    @Test
    fun `a frozen label whose context no active label wrote is selected`() {
        val edges = listOf(Edge("x", setOf(c), setOf(b)), Edge("y", emptySet(), setOf(b)))
        assertEquals(Triple(listOf("x"), c, StorageLayer.ACTIVE), select(edges, listOf(c, b)))
        frozenReads = 0
        val frozenOnly = listOf(Edge("x", emptySet(), setOf(b)), Edge("y", emptySet(), setOf(b)))
        assertEquals(Triple(listOf("x", "y"), b, StorageLayer.FROZEN), select(frozenOnly, listOf(c, b)))
        assertEquals(2, frozenReads)
    }

    @Test
    fun `no label that holds an edge gives null`() {
        assertNull(select(listOf(Edge("x", setOf(b), emptySet())), listOf(c)))
        assertNull(select(emptyList(), listOf(a)))
    }
}
