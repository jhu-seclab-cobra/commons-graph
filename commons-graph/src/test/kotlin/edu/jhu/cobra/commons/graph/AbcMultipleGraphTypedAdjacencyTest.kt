package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.GraphFixtures.NODE_ID_1
import edu.jhu.cobra.commons.graph.GraphFixtures.NODE_ID_2
import edu.jhu.cobra.commons.graph.GraphFixtures.NODE_ID_3
import edu.jhu.cobra.commons.graph.GraphFixtures.NODE_ID_4
import edu.jhu.cobra.commons.graph.GraphFixtures.TestEdge
import edu.jhu.cobra.commons.graph.GraphFixtures.TestNode
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.storage.IStorage
import edu.jhu.cobra.commons.graph.storage.InterpretationStorage
import edu.jhu.cobra.commons.graph.storage.LayeredStorageImpl
import edu.jhu.cobra.commons.graph.storage.NativeConcurStorageImpl
import edu.jhu.cobra.commons.graph.storage.NativeStorageImpl
import edu.jhu.cobra.commons.graph.storage.StorageAccess
import edu.jhu.cobra.commons.graph.storage.StorageSchema
import edu.jhu.cobra.commons.graph.storage.graphWriteMerge
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

/*
 * Black-box tests for typed adjacency: two graphs share one storage and each owns a tag
 * set; its traversals read only the edges whose tag it owns.
 *
 * - `all selection shapes retain graph visibility` -- full, grouped and all-edge reads share one declaration
 * - `restored edge resolution retains graph visibility` -- restored callbacks never resolve foreign edges
 * - `getDescendants ignores an edge of another graph` -- verifies outgoing walk
 * - `getAncestors ignores an edge of another graph` -- verifies incoming walk
 * - `traversal follows an edge of its own tag` -- verifies the owned edges still walk
 * - `a foreign edge parallel to an own edge does not hide the own edge` -- yields the target once
 * - `a foreign edge in the middle of a chain stops the walk there` -- own edges on both sides
 */
internal class AbcMultipleGraphTypedAdjacencyTest {
    private class TaggedGraph(
        storage: IStorage,
        graphId: String,
        private val ownTags: Set<String>,
    ) : AbcMultipleGraph<TestNode, TestEdge>(storage, graphId) {
        var restoredTags: Set<String> = emptySet()
            private set

        override fun onRestoredEdges(ids: Set<Int>) {
            restoredTags = ids.mapNotNull { edgeByStorageId(it) }.mapTo(LinkedHashSet()) { it.eTag }
        }

        override fun newNodeObj() = TestNode()

        override fun newEdgeObj() = TestEdge()

        override fun isEdgeVisible(edge: TestEdge): Boolean = edge.eTag in ownTags
    }

    @Test
    fun `group limits count visible edges across layers and buffers before a later write`() {
        val layers = LayeredStorageImpl(StorageSchema(emptyList()), tagGroup = { "group" })
        val base = StorageAccess(layers)
        val view = InterpretationStorage(base, ::graphWriteMerge)
        val graph = TaggedGraph(view, "own", setOf("a", "b", "c", "d", "e"))
        graph.addNode("s")
        graph.addNode("t")
        graph.addEdge("s", "t", "hidden")
        val removed = graph.addEdge("s", "t", "a")
        val promoted = graph.addEdge("s", "t", "b")
        graph.addEdge("s", "t", "c")
        base.freeze()
        view.atomic {
            view.deleteEdge(removed.storageId)
            view.setEdgeProperties(promoted.storageId, mapOf("p" to StrVal("changed")))
        }
        graph.addEdge("s", "t", "d")
        val pending = view.openBuffer()
        view.atomic { graph.delEdge("s", "t", "c") }
        graph.addEdge("s", "t", "e")
        val expected = graph.getIncomingEdges("t", "group").toList()
        assertEquals(listOf("b", "d", "e"), expected.map { it.eTag })
        for (limit in 0..4) {
            assertEquals(expected.take(limit), graph.getIncomingEdges("t", "group", limit).toList())
            assertEquals(expected.take(limit), graph.getOutgoingEdges("s", "group", limit).toList())
        }
        val selected = graph.getIncomingEdges("t", "group", limit = 1) { it.eTag != "b" }
        assertEquals("d", selected.single().eTag)
        val fixed = graph.getIncomingEdges("t", "group", limit = 3)
        pending.discard()
        assertEquals(expected, fixed.toList())
        assertEquals(listOf("b", "c"), graph.getIncomingEdges("t", "group", limit = 2).map { it.eTag }.toList())
        assertEquals(emptyList(), graph.getIncomingEdges("missing", "group", limit = 1).toList())
        assertFailsWith<IllegalArgumentException> { graph.getIncomingEdges("t", "group", limit = -1) }
    }

    @Test
    fun `a rejecting predicate can populate the cache beyond the result limit`() {
        for (size in listOf(1, 4, 16, 64)) {
            val graph = GraphFixtures.TestMultipleGraph(NativeConcurStorageImpl())
            graph.addNode("t")
            repeat(size) {
                graph.addNode("s$it")
                graph.addEdge("s$it", "t", "x")
            }
            val reopened = GraphFixtures.TestMultipleGraph(graph.storage)
            val inspected = ArrayList<TestEdge>()
            val result = reopened.getIncomingEdges("t", "x", limit = 1) {
                inspected.add(it)
                false
            }
            assertEquals(emptyList(), result.toList())
            assertEquals(size, inspected.size)
            for (edge in inspected) assertSame(edge, reopened.getEdge(edge.srcNid, "t", "x"))
        }
    }

    private lateinit var graphA: TaggedGraph
    private lateinit var graphB: TaggedGraph

    @BeforeTest
    fun setUp() {
        val storage = NativeStorageImpl()
        graphA = TaggedGraph(storage, "GraphA", setOf("a"))
        graphB = TaggedGraph(storage, "GraphB", setOf("b"))
        listOf(NODE_ID_1, NODE_ID_2, NODE_ID_3).forEach { graphB.storage.atomic { graphB.claimNode(graphA.addNode(it)) } }
        graphA.addEdge(NODE_ID_1, NODE_ID_2, "a")
        graphB.addEdge(NODE_ID_2, NODE_ID_3, "b")
    }

    @Test
    fun `all selection shapes retain graph visibility`() {
        val seen = ArrayList<String>()
        assertEquals(listOf("a"), graphA.getAllEdges { seen += it.eTag; true }.map { it.eTag }.toList())
        assertEquals(listOf("a"), seen)
        for (node in listOf(NODE_ID_1, NODE_ID_2, NODE_ID_3)) {
            for (group in listOf("a", "b")) {
                assertEquals(graphA.getOutgoingEdges(node).filter { it.eTag == group }.toList(),
                    graphA.getOutgoingEdges(node, group).toList())
                assertEquals(graphA.getIncomingEdges(node).filter { it.eTag == group }.toList(),
                    graphA.getIncomingEdges(node, group).toList())
            }
            assertEquals(graphA.getOutgoingEdges(node).toList(),
                graphA.getOutgoingEdges(node, setOf("b", "a")).toList())
            assertEquals(graphA.getIncomingEdges(node).toList(),
                graphA.getIncomingEdges(node, setOf("b", "a")).toList())
            assertEquals(emptyList(), graphA.getOutgoingEdges(node, emptySet()).toList())
        }
    }

    @Test
    fun `restored edge resolution retains graph visibility`() {
        val storage = LayeredStorageImpl()
        val own = TaggedGraph(storage, "own", setOf("a"))
        val foreign = TaggedGraph(storage, "foreign", setOf("b"))
        foreign.storage.atomic { foreign.claimNode(own.addNode(NODE_ID_1)) }
        foreign.storage.atomic { foreign.claimNode(own.addNode(NODE_ID_2)) }
        val first = own.addEdge(NODE_ID_1, NODE_ID_2, "a")
        val other = foreign.addEdge(NODE_ID_1, NODE_ID_2, "b")
        storage.freeze()
        storage.atomic { storage.deleteEdge(first.storageId) }
        storage.atomic { storage.deleteEdge(other.storageId) }
        storage.atomic { storage.clearActiveLayer() }
        assertEquals(setOf("a"), own.restoredTags)
        assertEquals(setOf("b"), foreign.restoredTags)
    }

    @Test
    fun `getDescendants ignores an edge of another graph`() {
        assertEquals(setOf(NODE_ID_2), graphA.getDescendants(NODE_ID_1).map { it.id }.toSet())
        assertEquals(emptySet(), graphA.getDescendants(NODE_ID_2).map { it.id }.toSet())
    }

    @Test
    fun `getAncestors ignores an edge of another graph`() {
        assertEquals(emptySet(), graphA.getAncestors(NODE_ID_3).map { it.id }.toSet())
        assertEquals(setOf(NODE_ID_1), graphA.getAncestors(NODE_ID_2).map { it.id }.toSet())
    }

    @Test
    fun `traversal follows an edge of its own tag`() {
        assertEquals(setOf(NODE_ID_3), graphB.getDescendants(NODE_ID_2).map { it.id }.toSet())
        assertEquals(setOf(NODE_ID_2), graphB.getAncestors(NODE_ID_3).map { it.id }.toSet())
    }

    @Test
    fun `a foreign edge parallel to an own edge does not hide the own edge`() {
        graphB.addEdge(NODE_ID_1, NODE_ID_2, "b")

        assertEquals(listOf(NODE_ID_2), graphA.getDescendants(NODE_ID_1).map { it.id }.toList())
        assertEquals(listOf(NODE_ID_1), graphA.getAncestors(NODE_ID_2).map { it.id }.toList())
    }

    @Test
    fun `a foreign edge in the middle of a chain stops the walk there`() {
        graphB.storage.atomic { graphB.claimNode(graphA.addNode(NODE_ID_4)) }
        graphA.addEdge(NODE_ID_3, NODE_ID_4, "a")

        assertEquals(setOf(NODE_ID_2), graphA.getDescendants(NODE_ID_1).map { it.id }.toSet())
        assertEquals(setOf(NODE_ID_3), graphA.getAncestors(NODE_ID_4).map { it.id }.toSet())
    }
}
