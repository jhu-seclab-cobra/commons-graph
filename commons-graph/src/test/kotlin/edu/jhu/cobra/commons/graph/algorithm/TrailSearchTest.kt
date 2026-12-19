/*
 * Behavioral tests for the trail search over caller-supplied incoming edges.
 *
 * - `two chains to one end give two trails in edge order` -- each node is tested and asked once per arrival
 * - `an edge left is taken again on another chain` -- a shared edge appears in two trails
 * - `an edge already on the chain is skipped` -- a cycle back to a node is cut at the repeated edge
 * - `a start that is an end gives the empty trail` -- no edge is asked for
 * - `no start gives no trail` -- nothing is asked for
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class TrailSearchTest {
    private class Edge(
        val name: String,
        val source: Int,
    )

    private class Run(
        val incoming: Map<Int, List<Edge>>,
        val ends: Set<Int>,
    ) {
        val trails = mutableListOf<Pair<List<String>, Int>>()
        val tested = mutableListOf<Int>()
        val asked = mutableListOf<Int>()

        fun from(starts: List<Int>): Run {
            forEachTrail(
                starts = starts,
                isEnd = { node ->
                    tested += node
                    node in ends
                },
                incoming = { node ->
                    asked += node
                    incoming[node].orEmpty()
                },
                sourceOf = { it.source },
                finishTrail = { chain, end -> trails += chain.map { it.name } to end },
            )
            return this
        }
    }

    @Test
    fun `two chains to one end give two trails in edge order`() {
        val edges =
            mapOf(
                0 to listOf(Edge("a", 1), Edge("b", 2)),
                1 to listOf(Edge("c", 3)),
                2 to listOf(Edge("d", 3)),
            )
        val run = Run(edges, setOf(3)).from(listOf(0))
        assertEquals(listOf(listOf("a", "c") to 3, listOf("b", "d") to 3), run.trails)
        assertEquals(listOf(0, 1, 3, 2, 3), run.tested)
        assertEquals(listOf(0, 1, 2), run.asked)
    }

    @Test
    fun `an edge left is taken again on another chain`() {
        val shared = Edge("c", 2)
        val run = Run(mapOf(0 to listOf(Edge("a", 1), Edge("b", 1)), 1 to listOf(shared)), setOf(2)).from(listOf(0))
        assertEquals(listOf(listOf("a", "c") to 2, listOf("b", "c") to 2), run.trails)
    }

    @Test
    fun `an edge already on the chain is skipped`() {
        val edges = mapOf(0 to listOf(Edge("e1", 1)), 1 to listOf(Edge("e2", 0), Edge("e3", 2)))
        val run = Run(edges, setOf(2)).from(listOf(0))
        assertEquals(listOf(listOf("e1", "e3") to 2), run.trails)
        assertEquals(listOf(0, 1, 0, 2), run.tested)
        assertEquals(listOf(0, 1, 0), run.asked)
    }

    @Test
    fun `a start that is an end gives the empty trail`() {
        val run = Run(emptyMap(), setOf(5)).from(listOf(5))
        assertEquals(listOf(emptyList<String>() to 5), run.trails)
        assertEquals(emptyList(), run.asked)
    }

    @Test
    fun `no start gives no trail`() {
        val run = Run(mapOf(0 to listOf(Edge("a", 1))), setOf(1)).from(emptyList())
        assertEquals(emptyList(), run.trails)
        assertEquals(emptyList(), run.tested)
    }
}
