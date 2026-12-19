/*
 * Tests of the breadth-first closure with a caller-owned seen set (design-closures.md).
 *
 * - `a repeated seed and a shared neighbor are handed over once in encounter order` -- seeds 1, 1, 2 over a diamond
 * - `a visit runs before the expansion of its item` -- the order of the calls the lambdas see
 * - `a second call with the same seen set expands only what the first did not reach` -- shared seen set
 * - `a cycle through a seed ends the closure` -- each item expands once
 * - `the check runs once per new item and its exception stops the closure` -- cancellation
 * - `a key function makes two items with one key a single item` -- items that are not their own keys
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class ClosureTest {
    // 1 -> 3, 2 -> 3, 3 -> 4 and 4 -> 1; an item without an entry has no neighbors.
    private val graph = mapOf(1 to listOf(3), 2 to listOf(3), 3 to listOf(4), 4 to listOf(1))

    private fun closure(
        seeds: List<Int>,
        seen: MutableSet<Int> = HashSet(),
        expanded: MutableList<Int> = mutableListOf(),
    ): List<Int> {
        val reached = mutableListOf<Int>()
        forEachClosure(
            seeds,
            seen,
            neighbors = {
                expanded += it
                graph[it].orEmpty()
            },
            visit = { reached += it },
        )
        return reached
    }

    @Test
    fun `a repeated seed and a shared neighbor are handed over once in encounter order`() {
        val expanded = mutableListOf<Int>()

        val reached = closure(listOf(1, 1, 2), expanded = expanded)

        assertEquals(listOf(1, 2, 3, 4), reached)
        assertEquals(listOf(1, 2, 3, 4), expanded)
    }

    @Test
    fun `a visit runs before the expansion of its item`() {
        val calls = mutableListOf<String>()

        forEachClosure(
            listOf(1),
            HashSet(),
            neighbors = {
                calls += "expand $it"
                graph[it].orEmpty().take(1)
            },
            visit = { calls += "visit $it" },
        )

        assertEquals(
            listOf("visit 1", "expand 1", "visit 3", "expand 3", "visit 4", "expand 4"),
            calls,
        )
    }

    @Test
    fun `a second call with the same seen set expands only what the first did not reach`() {
        val seen = HashSet<Int>()
        closure(listOf(3), seen)
        val expanded = mutableListOf<Int>()

        val reached = closure(listOf(2), seen, expanded)

        assertEquals(listOf(2), reached)
        assertEquals(listOf(2), expanded)
        assertEquals(setOf(1, 2, 3, 4), seen)
    }

    @Test
    fun `a cycle through a seed ends the closure`() {
        assertEquals(listOf(4, 1, 3), closure(listOf(4)))
    }

    @Test
    fun `the check runs once per new item and its exception stops the closure`() {
        var checks = 0
        forEachClosure(listOf(1, 2), HashSet(), cancel = { checks++ }, neighbors = { graph[it].orEmpty() })
        assertEquals(4, checks)

        val expanded = mutableListOf<Int>()
        var allowed = 2
        assertFailsWith<IllegalStateException> {
            forEachClosure(
                listOf(1, 2),
                HashSet(),
                cancel = { check(allowed-- > 0) },
                neighbors = {
                    expanded += it
                    graph[it].orEmpty()
                },
            )
        }
        assertEquals(listOf(1, 2), expanded)
    }

    @Test
    fun `a key function makes two items with one key a single item`() {
        val reached = mutableListOf<String>()

        forEachClosure(
            listOf("a1", "b1", "a2"),
            HashSet(),
            keyOf = { it.take(1) },
            neighbors = { emptyList() },
            visit = { reached += it },
        )

        assertEquals(listOf("a1", "b1"), reached)
    }
}
