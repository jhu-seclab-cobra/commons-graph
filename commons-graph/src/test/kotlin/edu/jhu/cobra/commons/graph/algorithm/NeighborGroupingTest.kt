/**
 * Behavioral tests for the neighbor grouping functions.
 *
 * - `a null neighbor adds none and a source with only null has no entry` -- null dropped
 * - `neighbors and sources keep first-encounter order without repeats` -- order and distinctness
 * - `neighbors are split by category in order of first neighbor` -- split by key, one call per distinct neighbor
 * - `a repeated neighbor pair is dropped` -- pairs of a neighbor and its source occur once, queried once per source
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class NeighborGroupingTest {
    @Test
    fun `a null neighbor adds none and a source with only null has no entry`() {
        val pairs = sequenceOf<Pair<String, Int?>>("a" to null, "b" to 1, "a" to null, "b" to null)

        assertEquals(mapOf("b" to listOf(1)), pairs.distinctNeighbors())
    }

    @Test
    fun `neighbors and sources keep first-encounter order without repeats`() {
        val pairs = sequenceOf<Pair<String, Int?>>("b" to 2, "a" to 3, "b" to 1, "b" to 2, "a" to 3)

        val grouped = pairs.distinctNeighbors()

        assertEquals(listOf("b", "a"), grouped.keys.toList())
        assertEquals(mapOf("b" to listOf(2, 1), "a" to listOf(3)), grouped)
    }

    @Test
    fun `neighbors are split by category in order of first neighbor`() {
        val pairs = sequenceOf<Pair<String, Int?>>("s" to 3, "s" to 2, "s" to 3, "s" to 5, "t" to null)
        val calls = mutableListOf<Int>()

        val grouped = pairs.distinctNeighbors { calls += it; it % 2 == 0 }

        assertEquals(mapOf("s" to mapOf(false to listOf(3, 5), true to listOf(2))), grouped)
        assertEquals(listOf(3, 2, 5), calls)
    }

    @Test
    fun `a repeated neighbor pair is dropped`() {
        val queried = mutableListOf<String>()
        val found = mapOf("x" to listOf(1, 2), "y" to listOf(2, 1, 2))

        val pairs = sequenceOf("x", "y").distinctNeighborPairs { source ->
            queried += source
            found.getValue(source).asSequence()
        }

        assertEquals(listOf(1 to "x", 2 to "x", 2 to "y", 1 to "y"), pairs.toList())
        assertEquals(listOf("x", "y"), queried)
    }
}
