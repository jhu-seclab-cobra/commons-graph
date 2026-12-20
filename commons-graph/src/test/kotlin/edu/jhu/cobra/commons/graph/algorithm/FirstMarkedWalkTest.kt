/*
 * First markers on a breadth-first walk.
 * - `the first pair removed for a key wins` checks competing vertices, rejection and callback order.
 * - `a cycle preserves the start marker` checks that returning to the start does not expand it again.
 * - `an isolated start keeps its marker` checks the result when there are no incoming pairs.
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class FirstMarkedWalkTest {
    @Test
    fun `the first pair removed for a key wins`() {
        val edges = mapOf(
            "a" to listOf("b" to 1, "c" to 2, "d" to 3),
            "b" to listOf("d" to 4),
            "c" to listOf("D" to 5),
        )
        val events = mutableListOf<String>()
        val result = firstMarkedWalk(
            start = "a",
            startMarker = null,
            keyOf = { vertex ->
                events.add("key $vertex")
                vertex.lowercase()
            },
            incoming = { vertex ->
                events.add("read $vertex")
                edges[vertex].orEmpty().asSequence()
            },
            accept = { from, next ->
                events.add("$from-$next")
                from != "a" || next != "d"
            },
        )

        assertEquals(listOf("a" to null, "b" to 1, "c" to 2, "d" to 4), result)
        assertEquals(
            listOf(
                "key a", "read a", "a-b", "a-c", "a-d",
                "key b", "read b", "b-d", "key c", "read c", "c-D",
                "key d", "read d", "key D",
            ),
            events,
        )
    }

    @Test
    fun `a cycle preserves the start marker`() {
        val result = firstMarkedWalk(
            start = "a",
            startMarker = "start",
            keyOf = { it },
            incoming = { if (it == "a") sequenceOf("b" to "first") else sequenceOf("a" to "back") },
            accept = { _, _ -> true },
        )
        assertEquals(listOf("a" to "start", "b" to "first"), result)
    }

    @Test
    fun `an isolated start keeps its marker`() {
        val result = firstMarkedWalk(
            start = "a",
            startMarker = "start",
            keyOf = { it },
            incoming = { emptySequence() },
            accept = { _, _ -> error("No pair to test") },
        )
        assertEquals(listOf("a" to "start"), result)
    }
}
