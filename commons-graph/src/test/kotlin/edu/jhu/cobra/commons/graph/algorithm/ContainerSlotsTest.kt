/*
 * Binding nested slots.
 * - `nested slots bind before expansion` checks slot order, empty reads and non-container values.
 * - `binding cannot change the current snapshot` checks changes to the slot source.
 * - `marking at insertion preserves first removal order` checks repeated seeds, shared keys and a cycle.
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

internal class ContainerSlotsTest {
    @Test
    fun `nested slots bind before expansion`() {
        val events = mutableListOf<String>()
        val values = listOf("leaf", "inner")
        walkSlots(
            seeds = listOf("outer", "leaf"),
            idOf = { it },
            isContainer = { it != "leaf" },
            slots = { if (it == "outer") sequenceOf("first", "empty") else sequenceOf("last") },
            read = { container, slot ->
                events += "read $container $slot"
                when (slot) {
                    "first" -> values
                    "empty" -> emptyList()
                    else -> listOf("leaf")
                }
            },
        ) { slot, result ->
            if (slot == "first") assertSame(values, result)
            events += "bind $slot $result"
        }
        assertEquals(
            listOf(
                "read outer first",
                "bind first [leaf, inner]",
                "read outer empty",
                "read inner last",
                "bind last [leaf]",
            ),
            events,
        )
    }

    @Test
    fun `binding cannot change the current snapshot`() {
        val slots = mutableListOf(1, 2)
        val bound = mutableListOf<Int>()
        walkSlots(
            seeds = listOf(0),
            idOf = { it },
            isContainer = { it == 0 },
            slots = { slots.asSequence() },
            read = { _, slot -> listOf(slot) },
        ) { slot, _ ->
            slots.clear()
            bound += slot
        }
        assertEquals(listOf(1, 2), bound)
    }

    @Test
    fun `marking at insertion preserves first removal order`() {
        val seeds = listOf("a", "a", "b")
        val links = mapOf("a" to listOf("c", "d"), "b" to listOf("copy", "e"), "c" to listOf("a"))
        val pending = ArrayDeque(seeds)
        val seen = HashSet<Char>()
        val expected = mutableListOf<String>()
        while (pending.isNotEmpty()) {
            val next = pending.removeFirst()
            if (!seen.add(next.first())) continue
            expected += next
            pending.addAll(links[next].orEmpty())
        }
        val expanded = mutableListOf<String>()
        walkSlots(
            seeds = seeds,
            idOf = { it.first() },
            isContainer = { true },
            slots = { container ->
                expanded += container
                sequenceOf(container)
            },
            read = { _, slot -> links[slot].orEmpty() },
        ) { _, _ -> }
        assertEquals(expected, expanded)
    }
}
