/*
 * Matching and demand in terminalVertices.
 * - `a matching start ends its path` leaves its predecessors unread.
 * - `two starts yield a shared key once` shares marks across starts even on cycles.
 * - `the last new predecessor is first` checks push order and the first representative of a key.
 * - `first match suspends the search` leaves pending vertices and later starts untouched.
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class TerminalVerticesTest {
    @Test
    fun `a matching start ends its path`() {
        val matches = terminalVertices(sequenceOf("start"), keyOf = { it }, stop = { true }) {
            error("A match ends its path")
        }
        assertEquals(listOf("start"), matches.toList())
    }

    @Test
    fun `two starts yield a shared key once`() {
        val matches = terminalVertices(sequenceOf("a", "b"), keyOf = { it.first() }, stop = { it.length > 1 }) {
            listOf(it, "shared-$it")
        }
        assertEquals(listOf("shared-a"), matches.toList())
    }

    @Test
    fun `the last new predecessor is first`() {
        val graph = mapOf("root" to listOf("a", "b", "again"), "b" to listOf("c", "d"))
        val matches = terminalVertices(sequenceOf("root", "end"), keyOf = { it.first() }, stop = { it !in graph }) {
            graph.getValue(it)
        }
        assertEquals(listOf("d", "c", "a", "end"), matches.toList())
    }

    @Test
    fun `first match suspends the search`() {
        val starts = sequence {
            yield(0)
            error("The second start was requested")
        }
        val tests = mutableListOf<Int>()
        val matches = terminalVertices(starts, keyOf = { it }, stop = { vertex ->
            tests += vertex
            vertex == 2
        }) { listOf(1, 2) }

        assertEquals(emptyList(), tests)
        assertEquals(2, matches.first())
        assertEquals(listOf(0, 2), tests)
    }
}
