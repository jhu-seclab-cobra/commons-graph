/**
 * Tests for targetsAndOwners.
 *
 * - `later targets replace earlier targets only in the endpoint map` checks both maps and projection counts.
 * - `an empty selection skips the owner` checks the empty entry.
 * - `two edges with one owner contribute it once` checks distinctness.
 * - `owners follow first encounter order` checks insertion order.
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class EdgeTargetsTest {
    @Test
    fun `later targets replace earlier targets only in the endpoint map`() {
        val selections = mutableListOf<Int>()
        val lookups = mutableListOf<Int>()

        val (targets, owners) = sequenceOf(1, 2).constrainOnce().targetsAndOwners(
            endpoints = { "a" to "b" },
            targets = { edge ->
                selections.add(edge)
                setOf(0, edge)
            },
            owner = { edge ->
                lookups.add(edge)
                edge
            },
        )

        assertEquals(mapOf(("a" to "b") to setOf(0, 2)), targets)
        assertEquals(mapOf(0 to setOf(1, 2), 1 to setOf(1), 2 to setOf(2)), owners)
        assertEquals(listOf(1, 2), selections)
        assertEquals(listOf(1, 2), lookups)
    }

    @Test
    fun `an empty selection skips the owner`() {
        val (targets, owners) = sequenceOf(1).targetsAndOwners(
            endpoints = { it },
            targets = { emptySet<Int>() },
            owner = { error("Unexpected owner lookup") },
        )

        assertEquals(mapOf(1 to emptySet<Int>()), targets)
        assertEquals(emptyMap(), owners)
    }

    @Test
    fun `two edges with one owner contribute it once`() {
        val (_, owners) = sequenceOf(1, 2).targetsAndOwners(
            endpoints = { it },
            targets = { setOf(0) },
            owner = { 3 },
        )

        assertEquals(setOf(3), owners.getValue(0))
    }

    @Test
    fun `owners follow first encounter order`() {
        val (_, owners) = sequenceOf(3, 1, 3).targetsAndOwners(
            endpoints = { it },
            targets = { setOf(0) },
            owner = { it },
        )

        assertEquals(listOf(3, 1), owners.getValue(0).toList())
    }
}
