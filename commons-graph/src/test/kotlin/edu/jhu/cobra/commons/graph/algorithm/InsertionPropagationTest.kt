/*
 * Insertion propagation through readers.
 * - `new members reach readers in queue order` checks a chain, a shared reader and an empty reader list.
 * - `cycles attempt each delivery but scan readers only on insertion` includes a self reader.
 * - `a member already present at the start stops delivery` checks that no readers are requested.
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class InsertionPropagationTest {
    @Test
    fun `new members reach readers in queue order`() {
        val readers = mapOf("a" to listOf("b", "c"), "b" to listOf("d"), "c" to listOf("d"))
        val attempts = mutableListOf<String>()
        val inserted = linkedSetOf<String>()

        propagateInsertion(
            start = "a",
            insertIfAbsent = { vertex ->
                attempts.add(vertex)
                inserted.add(vertex)
            },
            readers = { readers[it].orEmpty().asSequence() },
        )

        assertEquals(listOf("a", "b", "c", "d", "d"), attempts)
        assertEquals(listOf("a", "b", "c", "d"), inserted.toList())
    }

    @Test
    fun `cycles attempt each delivery but scan readers only on insertion`() {
        val inserted = mutableSetOf<String>()
        val events = mutableListOf<String>()

        propagateInsertion(
            start = "a",
            insertIfAbsent = { vertex ->
                events.add("insert $vertex")
                inserted.add(vertex)
            },
            readers = { vertex ->
                events.add("read $vertex")
                if (vertex == "a") sequenceOf("a", "b") else sequenceOf("a")
            },
        )

        assertEquals(listOf("insert a", "read a", "insert a", "insert b", "read b", "insert a"), events)
    }

    @Test
    fun `a member already present at the start stops delivery`() {
        val attempts = mutableListOf<String>()
        propagateInsertion(
            start = "a",
            insertIfAbsent = { vertex ->
                attempts.add(vertex)
                false
            },
            readers = { error("The member was already present") },
        )
        assertEquals(listOf("a"), attempts)
    }
}
