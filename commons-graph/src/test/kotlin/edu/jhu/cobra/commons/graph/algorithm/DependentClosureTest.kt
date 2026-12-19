/*
 * Behavioral tests for the closure of a graph over the nodes that depend on accepted components.
 *
 * - `the closure runs through a chain of dependents` -- c is accepted, so b and a that depend on it join, d does not
 * - `a cycle joins by its own members` -- a component of two nodes is accepted by size and its dependent follows
 * - `no accepted component gives an empty closure` -- the predicate rejects every component
 * - `the predicate is called once per component` -- a cycle of two nodes and a singleton are two calls
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class DependentClosureTest {
    @Test
    fun `the closure runs through a chain of dependents`() {
        val graph = mapOf("a" to setOf("b"), "b" to setOf("c"), "c" to emptySet(), "d" to emptySet())
        assertEquals(setOf("a", "b", "c"), dependentClosure(graph) { "c" in it })
    }

    @Test
    fun `a cycle joins by its own members`() {
        val graph = mapOf("a" to setOf("b"), "b" to setOf("c"), "c" to setOf("b"), "d" to setOf("e"), "e" to emptySet())
        assertEquals(setOf("a", "b", "c"), dependentClosure(graph) { it.size > 1 })
    }

    @Test
    fun `no accepted component gives an empty closure`() {
        val graph = mapOf("a" to setOf("b"), "b" to emptySet())
        assertEquals(emptySet(), dependentClosure(graph) { false })
    }

    @Test
    fun `the predicate is called once per component`() {
        val graph = mapOf("a" to setOf("b"), "b" to setOf("a"), "c" to setOf("a"))
        val seen = mutableListOf<Set<String>>()
        dependentClosure(graph) { component ->
            seen += component
            true
        }
        assertEquals(listOf(setOf("a", "b"), setOf("c")), seen)
    }
}
