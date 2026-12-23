package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.GraphFixtures.NODE_ID_1
import edu.jhu.cobra.commons.graph.GraphFixtures.NODE_ID_2
import edu.jhu.cobra.commons.graph.GraphFixtures.NODE_ID_3
import edu.jhu.cobra.commons.graph.GraphFixtures.createTestMultipleGraph
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import kotlin.test.Test
import kotlin.test.assertEquals

/*
 * The endpoint selection on a graph with two parallel Edges from node 1 to node 2 and one from node 1 to node 3.
 *
 * - `an outgoing read lists the destination once per accepted Edge` -- order of the Edges, repeats kept
 * - `an incoming read lists the source of each accepted Edge` -- the far end of an incoming Edge is its source
 * - `one per node keeps the first Edge to each ID` -- the second Edge to node 2 adds nothing
 * - `a filtered-out Edge and a group outside the read add no endpoint` -- the predicate and the group set
 * - `an endpoint the graph no longer holds is dropped and is not resolved twice` -- one resolution per taken ID
 * - `the result is a snapshot` -- deleting an Edge afterwards leaves the result unchanged
 */
internal class EndpointsTest {
    private val graph = createTestMultipleGraph()

    init {
        listOf(NODE_ID_1, NODE_ID_2, NODE_ID_3).forEach(graph::addNode)
        graph.addEdge(NODE_ID_1, NODE_ID_2, "a")
        graph.addEdge(NODE_ID_1, NODE_ID_2, "b")
        graph.addEdge(NODE_ID_1, NODE_ID_3, "a")
    }

    private fun ids(nodes: Sequence<AbcNode>) = nodes.map { it.id }.toList()

    @Test
    fun `an outgoing read lists the destination once per accepted Edge`() {
        val expected = graph.getOutgoingEdges(NODE_ID_1).map { it.dstNid }.toList()
        assertEquals(expected, ids(graph.getEndpoints(NODE_ID_1, EdgeDirection.OUTGOING)))
        assertEquals(3, expected.size)
    }

    @Test
    fun `an incoming read lists the source of each accepted Edge`() {
        assertEquals(listOf(NODE_ID_1, NODE_ID_1), ids(graph.getEndpoints(NODE_ID_2, EdgeDirection.INCOMING)))
    }

    @Test
    fun `one per node keeps the first Edge to each ID`() {
        val all = ids(graph.getEndpoints(NODE_ID_1, EdgeDirection.OUTGOING))
        assertEquals(all.distinct(), ids(graph.getEndpoints(NODE_ID_1, EdgeDirection.OUTGOING, onePerNode = true)))
    }

    @Test
    fun `a filtered-out Edge and a group outside the read add no endpoint`() {
        assertEquals(listOf(NODE_ID_2), ids(graph.getEndpoints(NODE_ID_1, EdgeDirection.OUTGOING) { it.eTag == "b" }))
        assertEquals(
            setOf(NODE_ID_2, NODE_ID_3),
            ids(graph.getEndpoints(NODE_ID_1, EdgeDirection.OUTGOING, groups = setOf("a"))).toSet(),
        )
        assertEquals(1, graph.getEndpoints(NODE_ID_1, EdgeDirection.OUTGOING, groups = setOf("b")).count())
    }

    @Test
    fun `an endpoint the graph no longer holds is dropped and is not resolved twice`() {
        val resolved = ArrayList<NodeID>()
        val edges = listOf(NODE_ID_1 to NODE_ID_2, NODE_ID_1 to "gone", NODE_ID_1 to NODE_ID_2)
        val nodes =
            collectEndpoints(
                edges.asSequence(),
                endpoint = { it.second },
                resolve = { id ->
                    resolved += id
                    graph.getNode(id)
                },
                onePerNode = true,
            )
        assertEquals(listOf(NODE_ID_2), nodes.map { it.id })
        assertEquals(listOf(NODE_ID_2, "gone"), resolved)
    }

    @Test
    fun `the result is a snapshot`() {
        val endpoints = graph.getEndpoints(NODE_ID_1, EdgeDirection.OUTGOING)
        graph.storage.atomic { graph.delEdge(NODE_ID_1, NODE_ID_3, "a") }
        assertEquals(3, endpoints.count())
    }
}
