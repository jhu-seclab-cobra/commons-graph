/*
 * Behavioral tests for the numbering of states reached through caller-supplied expansion.
 *
 * - `states are numbered in first-discovery order` -- the roots first, then each state's targets in emission order
 * - `a state reached twice is expanded once` -- expansion and key calls counted against a hand count
 * - `a repeated transition keeps both ranks` -- two equal emissions give two edges to one index
 * - `states with equal keys are one state and the first stands` -- the key differs from the state
 * - `no root gives an empty graph` -- nothing is expanded
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class StateIndexingTest {
    private class Run(
        val next: Map<String, List<String>>,
    ) {
        val expanded = mutableListOf<String>()
        var keyCalls = 0

        fun from(vararg roots: String): IndexedStateGraph<String, String> =
            indexStates<String, String, String>(
                roots = roots.asList(),
                keyOf = {
                    keyCalls++
                    it
                },
                expand = { state, emit ->
                    expanded += state
                    next[state].orEmpty().forEach { emit("to $it", it) }
                },
            )
    }

    private fun IndexedStateGraph<String, String>.edges(): List<List<Triple<Int, String, Int>>> =
        out.map { edges -> edges.map { Triple(it.rank, it.payload, it.target) } }

    @Test
    fun `states are numbered in first-discovery order`() {
        val graph = Run(mapOf("a" to listOf("c", "b"), "b" to listOf("d"), "c" to listOf("d"))).from("a")
        assertEquals(listOf("a", "c", "b", "d"), graph.states)
        val expected =
            listOf(
                listOf(Triple(0, "to c", 1), Triple(1, "to b", 2)),
                listOf(Triple(0, "to d", 3)),
                listOf(Triple(0, "to d", 3)),
                emptyList(),
            )
        assertEquals(expected, graph.edges())
    }

    @Test
    fun `a state reached twice is expanded once`() {
        val run = Run(mapOf("a" to listOf("b", "c"), "b" to listOf("c"), "c" to listOf("a")))
        run.from("a")
        assertEquals(listOf("a", "b", "c"), run.expanded)
        // One key call for the root and one for each of the four emissions.
        assertEquals(5, run.keyCalls)
    }

    @Test
    fun `a repeated transition keeps both ranks`() {
        val graph = Run(mapOf("a" to listOf("b", "b"))).from("a")
        assertEquals(listOf(listOf(Triple(0, "to b", 1), Triple(1, "to b", 1)), emptyList()), graph.edges())
    }

    @Test
    fun `states with equal keys are one state and the first stands`() {
        val graph =
            indexStates<Pair<Int, String>, Int, Unit>(
                roots = listOf(1 to "first", 1 to "second"),
                keyOf = { it.first },
                expand = { state, emit -> if (state.first == 1) emit(Unit, 2 to "x") },
            )
        assertEquals(listOf(1 to "first", 2 to "x"), graph.states)
        assertEquals(listOf(1), graph.out[0].map { it.target })
    }

    @Test
    fun `no root gives an empty graph`() {
        val run = Run(mapOf("a" to listOf("b")))
        val graph = run.from()
        assertEquals(emptyList(), graph.states)
        assertEquals(emptyList(), run.expanded)
    }
}
