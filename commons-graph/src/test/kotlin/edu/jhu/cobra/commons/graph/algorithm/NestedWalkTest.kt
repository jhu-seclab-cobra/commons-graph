/*
 * Ordered events of walkNested.
 * - `flat items project once before their leaves` checks item order and root exit.
 * - `nested items finish before the next sibling` checks descent and repeated occurrences.
 * - `an empty child exits immediately` checks exit without a leaf.
 * - `deep nesting exits inside out` checks 10000 levels without recursion.
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class NestedWalkTest {
    private fun events(lists: Map<String, List<String>>): List<String> = buildList {
        walkNested(
            root = "root",
            items = { lists.getValue(it).iterator() },
            enter = { item ->
                add("enter $item")
                item.lowercase()
            },
            kindOf = { it },
            nested = lists.keys,
            leaf = { value, _ -> add("leaf $value") },
            exit = { add("exit $it") },
        )
    }

    @Test
    fun `flat items project once before their leaves`() {
        val lists = mapOf("root" to listOf("A", "B"))

        assertEquals(listOf("enter A", "leaf a", "enter B", "leaf b", "exit root"), events(lists))
    }

    @Test
    fun `nested items finish before the next sibling`() {
        val lists = mapOf("root" to listOf("X", "X"), "x" to listOf("A"))
        val child = listOf("enter X", "enter A", "leaf a", "exit x")

        assertEquals(child + child + "exit root", events(lists))
    }

    @Test
    fun `an empty child exits immediately`() {
        val lists = mapOf("root" to listOf("X"), "x" to emptyList())

        assertEquals(listOf("enter X", "exit x", "exit root"), events(lists))
    }

    @Test
    fun `deep nesting exits inside out`() {
        val depth = 10_000
        var exited = 0
        walkNested(
            root = depth,
            items = { (it - 1 until it).iterator() },
            enter = { it },
            kindOf = { it > 0 },
            nested = setOf(true),
            leaf = { value, kind -> assertEquals(0 to false, value to kind) },
            exit = { assertEquals(++exited, it) },
        )
        assertEquals(depth, exited)
    }
}
