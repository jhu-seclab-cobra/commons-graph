package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

/**
 * Behavioral tests for the loopless path search over indexed adjacency.
 *
 * - `a tie between shortest paths goes to the lower rank` -- two paths of two edges, the first edge of rank 0 wins
 * - `extra paths follow in length then rank order` -- one, two and three edges, equal lengths by rank
 * - `the dropped sets hold the paths past the extra paths` -- one kept path leaves a set with the next shortest
 * - `no set remains once every path is kept` -- the dropped sets are empty
 * - `a loop is entered once and the start is never revisited` -- a cycle and an edge back to the start add no path
 * - `parallel edges are distinct edges` -- two edges between the same nodes give two paths
 * - `a target no path reaches gives no path and no set` -- empty result after the initial spur search
 * - `the callback runs once per spur search` -- the initial search, the branching set and one following set
 */
internal class LooplessPathSearchTest {
    // The out-edges of each node are numbered in the order given; the payload is "from-to".
    private class Indexed(
        size: Int,
        vararg edges: Pair<Int, Int>,
    ) {
        val out: List<List<RankedEdge<String>>>
        val sources: List<List<Int>>

        init {
            val outEdges = List(size) { mutableListOf<RankedEdge<String>>() }
            val sourceNodes = List(size) { mutableListOf<Int>() }
            for ((from, to) in edges) {
                outEdges[from] += RankedEdge(outEdges[from].size, "$from-$to", to)
                sourceNodes[to] += from
            }
            out = outEdges
            sources = sourceNodes
        }

        fun search(onSpurSearch: () -> Unit = {}) = LooplessPathSearch(out, sources, start = 0, onSpurSearch)
    }

    private fun names(path: RankedPath<String>) = path.map { it.payload }

    @Test
    fun `a tie between shortest paths goes to the lower rank`() {
        val graph = Indexed(4, 0 to 2, 0 to 1, 1 to 3, 2 to 3)
        val result = graph.search().search(target = 3, extraPaths = 0)
        assertEquals(listOf(listOf("0-2", "2-3")), result.kept.map(::names))
    }

    @Test
    fun `extra paths follow in length then rank order`() {
        val graph = Indexed(4, 0 to 1, 0 to 2, 0 to 3, 1 to 3, 1 to 2, 2 to 3)
        val result = graph.search().search(target = 3, extraPaths = 3)
        assertEquals(
            listOf(
                listOf("0-3"),
                listOf("0-1", "1-3"),
                listOf("0-2", "2-3"),
                listOf("0-1", "1-2", "2-3"),
            ),
            result.kept.map(::names),
        )
    }

    @Test
    fun `the dropped sets hold the paths past the extra paths`() {
        val graph = Indexed(3, 0 to 1, 0 to 2, 1 to 2)
        val result = graph.search().search(target = 2, extraPaths = 0)
        assertEquals(listOf(listOf("0-2")), result.kept.map(::names))
        val set = result.dropped.single()
        assertEquals(emptyList(), set.prefix)
        assertEquals(listOf("0-2"), set.excluded.map { it.payload })
        assertEquals(listOf("0-1", "1-2"), names(set.shortest))
    }

    @Test
    fun `no set remains once every path is kept`() {
        val graph = Indexed(3, 0 to 1, 0 to 2, 1 to 2)
        val result = graph.search().search(target = 2, extraPaths = 5)
        assertEquals(2, result.kept.size)
        assertEquals(emptyList(), result.dropped)
    }

    @Test
    fun `a loop is entered once and the start is never revisited`() {
        val graph = Indexed(4, 0 to 1, 1 to 2, 2 to 1, 2 to 0, 1 to 3)
        val result = graph.search().search(target = 3, extraPaths = 5)
        assertEquals(listOf(listOf("0-1", "1-3")), result.kept.map(::names))
        assertEquals(emptyList(), result.dropped)
    }

    @Test
    fun `parallel edges are distinct edges`() {
        val graph = Indexed(2, 0 to 1, 0 to 1)
        val result = graph.search().search(target = 1, extraPaths = 1)
        val (first, second) = result.kept.map { it.single() }
        assertNotSame(first, second)
        assertEquals(listOf(0, 1), listOf(first.rank, second.rank))
    }

    @Test
    fun `a target no path reaches gives no path and no set`() {
        val graph = Indexed(3, 0 to 1)
        val result = graph.search().search(target = 2, extraPaths = 3)
        assertTrue(result.kept.isEmpty())
        assertTrue(result.dropped.isEmpty())
    }

    @Test
    fun `the callback runs once per spur search`() {
        val graph = Indexed(3, 0 to 1, 1 to 2)
        var searches = 0
        graph.search { searches++ }.search(target = 2, extraPaths = 0)
        assertEquals(3, searches)
    }
}
