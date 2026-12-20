/*
 * Tests of the position index and the layer of a selected label (design-position-index.md).
 *
 * - `a node is read once for all its positions` -- the second position of a node reads no edge
 * - `a selection is cached per node and position` -- select runs once per pair; each group holds only its own edges
 * - `within wraps a miss only` -- a cached result calls no wrapper
 * - `a position no edge holds selects an empty group` -- select gets an empty list
 * - `the active layer wins over the frozen layer and a label in neither is omitted` -- layer per label, order kept
 */
package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.poset.Label
import edu.jhu.cobra.commons.graph.storage.StorageLayer
import kotlin.test.Test
import kotlin.test.assertEquals

internal class PositionIndexTest {
    private val reads = mutableListOf<NodeID>()
    private val selections = mutableListOf<Pair<String, List<String>>>()
    private val index =
        PositionIndex<String, String, String>(
            outgoing = { node ->
                reads += node
                sequenceOf("a1", "b1", "a2")
            },
            positionOf = { it.substring(0, 1) },
            select = { position, edges ->
                selections += position to edges
                edges.map { "$position:$it" }
            },
        )

    @Test
    fun `a node is read once for all its positions`() {
        index.at("n", "a")
        index.at("n", "b")
        index.at("m", "a")
        assertEquals(listOf("n", "m"), reads)
    }

    @Test
    fun `a selection is cached per node and position`() {
        assertEquals(listOf("a:a1", "a:a2"), index.at("n", "a"))
        assertEquals(listOf("a:a1", "a:a2"), index.at("n", "a"))
        assertEquals(listOf("b:b1"), index.at("n", "b"))
        index.at("m", "a")
        assertEquals(
            listOf("a" to listOf("a1", "a2"), "b" to listOf("b1"), "a" to listOf("a1", "a2")),
            selections,
        )
    }

    @Test
    fun `within wraps a miss only`() {
        var wrapped = 0
        val wrap: (() -> List<String>) -> List<String> = {
            wrapped++
            it()
        }
        index.at("n", "a", wrap)
        index.at("n", "a", wrap)
        index.at("n", "b", wrap)
        assertEquals(2, wrapped)
    }

    @Test
    fun `a position no edge holds selects an empty group`() {
        assertEquals(emptyList<String>(), index.at("n", "z"))
        assertEquals(listOf("z" to emptyList<String>()), selections)
    }

    @Test
    fun `the active layer wins over the frozen layer and a label in neither is omitted`() {
        val labels = listOf(Label("p"), Label("q"), Label("r"), Label("s"))
        val layers =
            mapOf(
                StorageLayer.ACTIVE to setOf(Label("p"), Label("q")),
                StorageLayer.FROZEN to setOf(Label("q"), Label("r")),
            )
        val emitted = labelsByLayer(labels, layers::get) { label, layer -> label to layer }
        assertEquals(
            listOf(
                Label("p") to StorageLayer.ACTIVE,
                Label("q") to StorageLayer.ACTIVE,
                Label("r") to StorageLayer.FROZEN,
            ),
            emitted,
        )
        assertEquals(emptyList(), labelsByLayer(labels, { null }) { label, layer -> label to layer })
    }
}
