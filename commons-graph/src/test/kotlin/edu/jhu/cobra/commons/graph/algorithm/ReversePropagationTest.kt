/**
 * Behavioral tests for the propagation of declarations back along reverse edges to the roots that reach them.
 *
 * - `a node holding a declaration of the same key blocks it` -- r has parent m has parent x; m and x both declare f
 * - `a diamond gives each root the declaration once` -- r has parents a and b, both have parent x
 * - `a cycle ends and each declaration stops at a node of its own key` -- a and b are parents of each other
 * - `a second declaration of a node is not hidden by the marks of the first` -- x declares f and g below root r
 * - `roots come out last in first out and the counters count the work` -- two roots share one parent
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class ReversePropagationTest {

    private data class Decl(val owner: String, val key: String)

    private class Counts : ReverseSearchCounters {
        var nodes = 0
        var declarations = 0
        var parentEdges = 0
        var examined = 0
        var results = 0
        var peak = 0

        override fun nodeRead(declarations: Int) {
            nodes++
            this.declarations += declarations
        }

        override fun parentEdgeRead() {
            parentEdges++
        }

        override fun reverseEdgeExamined() {
            examined++
        }

        override fun resultYielded() {
            results++
        }

        override fun visitedSize(size: Int) {
            peak = maxOf(peak, size)
        }
    }

    private fun propagate(
        roots: Set<String>,
        parents: Map<String, List<String>>,
        declarations: Map<String, List<Decl>>,
        counters: ReverseSearchCounters = Counts(),
    ): List<Pair<String, Decl>> = propagateToRoots(
        roots,
        parents = { parents[it].orEmpty() },
        declarations = { declarations[it].orEmpty() },
        keyOf = Decl::key,
        counters = counters,
    ).toList()

    @Test
    fun `a node holding a declaration of the same key blocks it`() {
        val found = propagate(
            roots = setOf("r"),
            parents = mapOf("r" to listOf("m"), "m" to listOf("x")),
            declarations = mapOf("m" to listOf(Decl("m", "f")), "x" to listOf(Decl("x", "f"))),
        )
        assertEquals(listOf("r" to Decl("m", "f")), found)
    }

    @Test
    fun `a diamond gives each root the declaration once`() {
        val found = propagate(
            roots = setOf("r"),
            parents = mapOf("r" to listOf("a", "b"), "a" to listOf("x"), "b" to listOf("x")),
            declarations = mapOf("x" to listOf(Decl("x", "f"))),
        )
        assertEquals(listOf("r" to Decl("x", "f")), found)
    }

    @Test
    fun `a cycle ends and each declaration stops at a node of its own key`() {
        val found = propagate(
            roots = setOf("a"),
            parents = mapOf("a" to listOf("b"), "b" to listOf("a")),
            declarations = mapOf("a" to listOf(Decl("a", "f")), "b" to listOf(Decl("b", "g"))),
        )
        assertEquals(listOf("a" to Decl("a", "f"), "a" to Decl("b", "g")), found)
    }

    @Test
    fun `a second declaration of a node is not hidden by the marks of the first`() {
        val found = propagate(
            roots = setOf("r"),
            parents = mapOf("r" to listOf("x")),
            declarations = mapOf("x" to listOf(Decl("x", "f"), Decl("x", "g"))),
        )
        assertEquals(listOf("r" to Decl("x", "f"), "r" to Decl("x", "g")), found)
    }

    @Test
    fun `roots come out last in first out and the counters count the work`() {
        val counts = Counts()
        val found = propagate(
            roots = linkedSetOf("r1", "r2"),
            parents = mapOf("r1" to listOf("x"), "r2" to listOf("x")),
            declarations = mapOf("x" to listOf(Decl("x", "f"))),
            counters = counts,
        )
        assertEquals(listOf("r1" to Decl("x", "f"), "r2" to Decl("x", "f")), found)
        assertEquals(listOf(3, 1, 2, 2, 2, 3), listOf(
            counts.nodes, counts.declarations, counts.parentEdges, counts.examined, counts.results, counts.peak,
        ))
    }
}
