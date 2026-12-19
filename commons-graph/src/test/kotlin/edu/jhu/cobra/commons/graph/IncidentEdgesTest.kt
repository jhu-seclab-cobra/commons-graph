package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.GraphFixtures.NODE_ID_1
import edu.jhu.cobra.commons.graph.GraphFixtures.NODE_ID_2
import edu.jhu.cobra.commons.graph.GraphFixtures.NODE_ID_3
import edu.jhu.cobra.commons.graph.GraphFixtures.createTestMultipleGraph
import kotlin.test.Test
import kotlin.test.assertEquals

/*
 * The directional Edge read on a graph with two tags between the same Nodes.
 *
 * - `without groups each direction returns every Edge of the query it names` -- same Edges, same order
 * - `with groups each direction returns the Edges of those tag groups` -- the other tag is left out
 */
internal class IncidentEdgesTest {
    private val graph = createTestMultipleGraph()

    init {
        listOf(NODE_ID_1, NODE_ID_2, NODE_ID_3).forEach(graph::addNode)
        graph.addEdge(NODE_ID_1, NODE_ID_2, "a")
        graph.addEdge(NODE_ID_1, NODE_ID_2, "b")
        graph.addEdge(NODE_ID_1, NODE_ID_3, "a")
    }

    @Test
    fun `without groups each direction returns every Edge of the query it names`() {
        assertEquals(
            graph.getOutgoingEdges(NODE_ID_1).map { it.eTag }.toList(),
            graph.getIncidentEdges(NODE_ID_1, EdgeDirection.OUTGOING).map { it.eTag }.toList(),
        )
        assertEquals(
            graph.getIncomingEdges(NODE_ID_2).map { it.eTag }.toList(),
            graph.getIncidentEdges(NODE_ID_2, EdgeDirection.INCOMING).map { it.eTag }.toList(),
        )
        assertEquals(3, graph.getIncidentEdges(NODE_ID_1, EdgeDirection.OUTGOING).count())
    }

    @Test
    fun `with groups each direction returns the Edges of those tag groups`() {
        val outgoing = graph.getIncidentEdges(NODE_ID_1, EdgeDirection.OUTGOING, setOf("a"))
        assertEquals(setOf("a" to NODE_ID_2, "a" to NODE_ID_3), outgoing.map { it.eTag to it.dstNid }.toSet())
        val incoming = graph.getIncidentEdges(NODE_ID_2, EdgeDirection.INCOMING, setOf("b"))
        assertEquals(listOf("b" to NODE_ID_1), incoming.map { it.eTag to it.srcNid }.toList())
        assertEquals(emptyList(), graph.getIncidentEdges(NODE_ID_1, EdgeDirection.OUTGOING, emptySet()).toList())
    }
}
