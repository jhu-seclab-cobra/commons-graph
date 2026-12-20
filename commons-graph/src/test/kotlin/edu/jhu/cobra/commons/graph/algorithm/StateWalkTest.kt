/*
 * Walking states by key.
 * - `the first representative wins on push` checks equal keys, distinct values and a repeated seed.
 * - `a matching seed ends the search before expansion` checks the first stack selection.
 * - `queue and stack select different successors` checks order and stopping at a goal.
 * - `without a goal every reachable key is observed` checks full traversal through a cycle.
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class StateWalkTest {
    @Test
    fun `the first representative wins on push`() {
        val visits = mutableListOf<String>()
        walkStates(
            seeds = listOf("a", "again"),
            keyOf = { it.first() },
            take = { removeLast() },
            observe = { visits += it },
        ) { if (it == "a") listOf("b", "both") else emptyList() }
        assertEquals(listOf("a", "b"), visits)
    }

    @Test
    fun `a matching seed ends the search before expansion`() {
        val found = walkStates(
            seeds = listOf(1, 2),
            keyOf = { it },
            take = { removeLast() },
            goal = { it == 2 },
        ) { error("Expanded before stopping") }
        assertEquals(true, found)
    }

    @Test
    fun `queue and stack select different successors`() {
        fun visits(take: ArrayDeque<Int>.() -> Int): List<Int> {
            val order = mutableListOf<Int>()
            val found = walkStates(
                seeds = listOf(0),
                keyOf = { it },
                take = take,
                goal = { it == 1 },
                observe = { order += it },
            ) { key ->
                check(key != 1)
                if (key == 0) listOf(1, 2) else emptyList()
            }
            assertEquals(true, found)
            return order
        }
        assertEquals(listOf(0, 1), visits { removeFirst() })
        assertEquals(listOf(0, 2, 1), visits { removeLast() })
    }

    @Test
    fun `without a goal every reachable key is observed`() {
        val visits = mutableListOf<Int>()
        val found = walkStates(
            seeds = listOf(0, 1),
            keyOf = { it },
            take = { removeFirst() },
            observe = { visits += it },
        ) { key -> listOf((key + 1) % 4) }
        assertEquals(false, found)
        assertEquals(listOf(0, 1, 2, 3), visits)
    }
}
