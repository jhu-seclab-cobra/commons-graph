/*
 * Behavioral tests for the node ranking holder and its dirty rule.
 *
 * - `rebuild ranks the nodes callees first and counts the build` -- a to b to c ranks c, b, a and builds once
 * - `rebuild of the same graph gives the same ranks` -- two builds give equal ranks and clear the dirty flag
 * - `an edge to a required node absent from the ranked graph makes the ranking dirty` -- the flag stays until rebuild
 * - `an edge already ranked leaves the ranking clean` -- the edge a to b is in the ranked graph
 * - `an edge to a node that is not required leaves the ranking clean` -- the new edge ends at c, which is not required
 * - `an edge from a node without an entry is a new edge` -- the start is not a key of the ranked graph
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class NodeRankingTest {
    private val chain = mapOf("a" to setOf("b"), "b" to setOf("c"), "c" to emptySet())

    @Test
    fun `rebuild ranks the nodes callees first and counts the build`() {
        val ranking = NodeRanking<String>()
        assertEquals(mapOf("c" to 0, "b" to 1, "a" to 2), ranking.rebuild(chain))
        assertEquals(mapOf("c" to 0, "b" to 1, "a" to 2), ranking.ranks)
        assertEquals(1, ranking.builds)
    }

    @Test
    fun `rebuild of the same graph gives the same ranks`() {
        val ranking = NodeRanking<String>()
        ranking.required = setOf("c")
        val first = ranking.rebuild(chain)
        ranking.observeEdge("a", "c")
        assertTrue(ranking.isDirty)
        assertEquals(first, ranking.rebuild(chain))
        assertFalse(ranking.isDirty)
        assertEquals(2, ranking.builds)
    }

    @Test
    fun `an edge to a required node absent from the ranked graph makes the ranking dirty`() {
        val ranking = NodeRanking<String>()
        ranking.required = setOf("c")
        ranking.rebuild(chain)
        ranking.observeEdge("a", "c")
        assertTrue(ranking.isDirty)
        ranking.observeEdge("b", "c")
        assertTrue(ranking.isDirty)
    }

    @Test
    fun `an edge already ranked leaves the ranking clean`() {
        val ranking = NodeRanking<String>()
        ranking.required = setOf("b", "c")
        ranking.rebuild(chain)
        ranking.observeEdge("a", "b")
        ranking.observeEdge("b", "c")
        assertFalse(ranking.isDirty)
    }

    @Test
    fun `an edge to a node that is not required leaves the ranking clean`() {
        val ranking = NodeRanking<String>()
        ranking.required = setOf("b")
        ranking.rebuild(chain)
        ranking.observeEdge("a", "c")
        assertFalse(ranking.isDirty)
    }

    @Test
    fun `an edge from a node without an entry is a new edge`() {
        val ranking = NodeRanking<String>()
        ranking.required = setOf("c")
        ranking.rebuild(chain)
        ranking.observeEdge("x", "c")
        assertTrue(ranking.isDirty)
    }
}
