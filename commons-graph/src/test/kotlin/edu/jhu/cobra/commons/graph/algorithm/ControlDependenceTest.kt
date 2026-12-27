package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * Behavioral tests for the control dependence pairs of a flow graph with one exit. Each test passes the successor lists
 * of a small graph in which every node is a key and reads the pairs of decision and dependent.
 *
 * - `a branch whose successors rejoin gives a pair for each branch node` -- d to a and b, both to j, j to the exit
 * - `a loop header depends on itself and its body` -- h to the body b and to the exit, b back to h
 * - `a node with no successor gets an edge into the exit` -- d to a and b, a without successors, b to the exit
 * - `a component without an exit path is rooted at the chosen representative` -- a and c in a cycle, the callback
 *   picks c and is called once
 * - `copies of one node are dropped when the projection makes every path share it` -- c1 and c2 project to c
 * - `a decision with one target gives no pair` -- a chain
 * - `a target that does not reach the stop node fails` -- the callback roots the component at the exit itself
 * - `a relation of exactly the pair limit is returned` -- two decisions with two pairs each, limit 4
 * - `a relation of one pair more than the limit gives null` -- the same graph, limit 3
 * - `a pair that two copies of a decision repeat counts once` -- d1 and d2 project to d, limit 2
 * - `the walk stops at the first pair beyond the limit` -- the targets of the second decision are never projected
 */
internal class ControlDependenceTest {
    private fun pairs(
        successors: Map<String, List<String>>,
        project: (String) -> String = { it },
        representative: (Set<String>) -> String = { error("no component is expected") },
        pairLimit: Int = Int.MAX_VALUE,
    ): List<Pair<String, String>>? = controlDependence(successors, "exit", pairLimit, project, representative)

    // d to a and b, which rejoin at e; e to f and g.
    private val twoDecisions =
        mapOf(
            "d" to listOf("a", "b"),
            "a" to listOf("e"),
            "b" to listOf("e"),
            "e" to listOf("f", "g"),
            "f" to listOf("exit"),
            "g" to listOf("exit"),
            "exit" to emptyList(),
        )

    @Test
    fun `a branch whose successors rejoin gives a pair for each branch node`() {
        val successors =
            mapOf(
                "d" to listOf("a", "b"),
                "a" to listOf("j"),
                "b" to listOf("j"),
                "j" to listOf("exit"),
                "exit" to emptyList(),
            )
        assertEquals(listOf("d" to "a", "d" to "b"), pairs(successors))
    }

    @Test
    fun `a loop header depends on itself and its body`() {
        val successors =
            mapOf(
                "h" to listOf("b", "exit"),
                "b" to listOf("h"),
                "exit" to emptyList(),
            )
        assertEquals(listOf("h" to "b", "h" to "h"), pairs(successors))
    }

    @Test
    fun `a node with no successor gets an edge into the exit`() {
        val successors =
            mapOf(
                "d" to listOf("a", "b"),
                "a" to emptyList(),
                "b" to listOf("exit"),
                "exit" to emptyList(),
            )
        assertEquals(listOf("d" to "a", "d" to "b"), pairs(successors))
    }

    @Test
    fun `a component without an exit path is rooted at the chosen representative`() {
        val successors =
            mapOf(
                "d" to listOf("a", "b"),
                "a" to listOf("c"),
                "c" to listOf("a"),
                "b" to listOf("exit"),
                "exit" to emptyList(),
            )
        val components = mutableListOf<Set<String>>()
        val result =
            pairs(
                successors,
                representative = { component ->
                    components += component
                    "c"
                },
            )
        assertEquals(listOf(setOf("a", "c")), components)
        assertEquals(listOf("d" to "a", "d" to "c", "d" to "b"), result)
    }

    @Test
    fun `copies of one node are dropped when the projection makes every path share it`() {
        val successors =
            mapOf(
                "d" to listOf("a", "b"),
                "a" to listOf("c1"),
                "b" to listOf("c2"),
                "c1" to listOf("exit"),
                "c2" to listOf("exit"),
                "exit" to emptyList(),
            )
        val result = pairs(successors, project = { it.take(1) })
        assertEquals(listOf("d" to "a", "d" to "b"), result)
        assertEquals(listOf("d" to "a", "d" to "c1", "d" to "b", "d" to "c2"), pairs(successors))
    }

    @Test
    fun `a decision with one target gives no pair`() {
        val successors = mapOf("a" to listOf("b"), "b" to listOf("exit"), "exit" to emptyList())
        assertEquals(emptyList(), pairs(successors))
    }

    @Test
    fun `a target that does not reach the stop node fails`() {
        val successors =
            mapOf(
                "d" to listOf("a", "b"),
                "a" to listOf("c"),
                "c" to listOf("a"),
                "b" to listOf("exit"),
                "exit" to emptyList(),
            )
        val failure = assertFailsWith<IllegalArgumentException> { pairs(successors, representative = { "exit" }) }
        assertEquals("a does not reach b in the post-dominator tree", failure.message)
    }

    @Test
    fun `a relation of exactly the pair limit is returned`() {
        val expected = listOf("d" to "a", "d" to "b", "e" to "f", "e" to "g")
        assertEquals(expected, pairs(twoDecisions, pairLimit = 4))
    }

    @Test
    fun `a relation of one pair more than the limit gives null`() {
        assertNull(pairs(twoDecisions, pairLimit = 3))
    }

    @Test
    fun `a pair that two copies of a decision repeat counts once`() {
        val successors =
            mapOf(
                "s" to listOf("d1", "d2"),
                "d1" to listOf("a1", "b1"),
                "d2" to listOf("a2", "b2"),
                "a1" to listOf("exit"),
                "b1" to listOf("exit"),
                "a2" to listOf("exit"),
                "b2" to listOf("exit"),
                "exit" to emptyList(),
            )
        val result = pairs(successors, project = { it.take(1) }, pairLimit = 2)
        assertEquals(listOf("d" to "a", "d" to "b"), result)
    }

    @Test
    fun `the walk stops at the first pair beyond the limit`() {
        val projected = mutableSetOf<String>()
        val result = pairs(twoDecisions, project = { it.also(projected::add) }, pairLimit = 1)
        assertNull(result)
        assertEquals(setOf("d", "a", "b"), projected)
    }
}
