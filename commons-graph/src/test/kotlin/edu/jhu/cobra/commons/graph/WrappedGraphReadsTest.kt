package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.GraphFixtures.NODE_ID_1
import edu.jhu.cobra.commons.graph.GraphFixtures.NODE_ID_2
import edu.jhu.cobra.commons.graph.GraphFixtures.NODE_ID_3
import edu.jhu.cobra.commons.graph.GraphFixtures.TestEdge
import edu.jhu.cobra.commons.graph.GraphFixtures.TestNode
import edu.jhu.cobra.commons.graph.GraphFixtures.createTestMultipleGraph
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/*
 * The reads of a graph that return wrapped entities, on the chain node1 -a-> node2 -b-> node3.
 *
 * - `the ten reads return the wrapped entities of the graph` -- IDs, one Node, all Nodes and Edges, both directions,
 *   and the four traversals
 * - `each returned entity is wrapped once` -- one wrapper call per entity, none for an entity that is not returned
 * - `a predicate runs on the wrapped entity` -- before a filter and before an Edge condition, never on the raw one
 */
internal class WrappedGraphReadsTest {
    private class WrappedNode(
        val raw: TestNode,
    ) {
        val label = "n:${raw.id}"
    }

    private class WrappedEdge(
        val raw: TestEdge,
    ) {
        val label = "e:${raw.eTag}"
    }

    private val graph = createTestMultipleGraph()
    private var nodeWraps = 0
    private var edgeWraps = 0
    private val reads =
        WrappedGraphReads(
            graph,
            {
                nodeWraps++
                WrappedNode(it)
            },
            {
                edgeWraps++
                WrappedEdge(it)
            },
        )

    init {
        listOf(NODE_ID_1, NODE_ID_2, NODE_ID_3).forEach(graph::addNode)
        graph.addEdge(NODE_ID_1, NODE_ID_2, "a")
        graph.addEdge(NODE_ID_2, NODE_ID_3, "b")
    }

    private fun Sequence<WrappedNode>.labels() = map { it.label }.toList()

    private fun Sequence<WrappedEdge>.edgeLabels() = map { it.label }.toList()

    @Test
    fun `the ten reads return the wrapped entities of the graph`() {
        assertEquals(setOf(NODE_ID_1, NODE_ID_2, NODE_ID_3), reads.nodeIDs)
        assertEquals("n:$NODE_ID_2", reads.node(NODE_ID_2)?.label)
        assertNull(reads.node("absent"))
        assertEquals(setOf("n:$NODE_ID_1", "n:$NODE_ID_2", "n:$NODE_ID_3"), reads.nodes().labels().toSet())
        assertEquals(setOf("e:a", "e:b"), reads.edges().edgeLabels().toSet())
        assertEquals(listOf("e:b"), reads.outgoing(NODE_ID_2).edgeLabels())
        assertEquals(listOf("e:a"), reads.incoming(NODE_ID_2).edgeLabels())
        assertEquals(listOf("n:$NODE_ID_2"), reads.children(NODE_ID_1).labels())
        assertEquals(listOf("n:$NODE_ID_1"), reads.parents(NODE_ID_2).labels())
        assertEquals(setOf("n:$NODE_ID_2", "n:$NODE_ID_3"), reads.descendants(NODE_ID_1).labels().toSet())
        assertEquals(setOf("n:$NODE_ID_1", "n:$NODE_ID_2"), reads.ancestors(NODE_ID_3).labels().toSet())
    }

    @Test
    fun `each returned entity is wrapped once`() {
        reads.outgoing(NODE_ID_1).toList()
        assertEquals(1, edgeWraps)
        reads.node(NODE_ID_1)
        assertEquals(1, nodeWraps)
        assertNull(reads.node("absent"))
        assertEquals(1, nodeWraps)
        reads.nodes().toList()
        assertEquals(1 + 3, nodeWraps)
        reads.descendants(NODE_ID_1).toList()
        assertEquals(1 + 3 + 2, nodeWraps)
    }

    @Test
    fun `a predicate runs on the wrapped entity`() {
        val seenNodes = ArrayList<String>()
        reads
            .nodes {
                seenNodes += it.label
                it.label.endsWith(NODE_ID_3)
            }.toList()
        assertEquals(setOf("n:$NODE_ID_1", "n:$NODE_ID_2", "n:$NODE_ID_3"), seenNodes.toSet())
        assertEquals(listOf("e:b"), reads.edges { it.label == "e:b" }.edgeLabels())
        val seenEdges = ArrayList<String>()
        val children =
            reads.children(NODE_ID_1) {
                seenEdges += it.label
                it.label == "e:a"
            }
        assertEquals(listOf("n:$NODE_ID_2"), children.labels())
        assertEquals(listOf("e:a"), seenEdges)
        assertEquals(emptyList(), reads.parents(NODE_ID_2) { it.label == "e:b" }.labels())
        assertEquals(listOf("n:$NODE_ID_2"), reads.descendants(NODE_ID_1) { it.label == "e:a" }.labels())
        assertEquals(listOf("n:$NODE_ID_2"), reads.ancestors(NODE_ID_3) { it.label == "e:b" }.labels())
    }
}
