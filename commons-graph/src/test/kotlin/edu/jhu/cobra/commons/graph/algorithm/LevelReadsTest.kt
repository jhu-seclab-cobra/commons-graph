/*
 * Tests of the level reads over caller-supplied candidates and groups.
 *
 * - `a repeated group is read once` -- two candidates of one group at one level and at a later level
 * - `an ineligible first candidate uses up its group` -- eligible runs once per new group
 * - `a candidate with no group is not read` -- skipped before the group test
 * - `an empty frontier reads nothing` -- no batch call
 * - `the seen set keeps its groups for a later call` -- the second call reads no group again
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class LevelReadsTest {
    // Candidates are strings; the group of a string is its first letter, "-" for none; reading one gives the strings
    // it names.
    private val names = mapOf("a1" to listOf("a2", "b1"), "b1" to listOf("a3", "c1", "c2"))

    private class Reads(
        val batches: MutableList<Set<String>> = mutableListOf(),
        val asked: MutableList<String> = mutableListOf(),
    )

    private fun levels(
        inputs: List<String>,
        reads: Reads,
        seen: MutableSet<Char> = HashSet(),
        eligible: (String) -> Boolean = { true },
    ) = readLevels(
        inputs = inputs,
        seen = seen,
        expand = { it },
        group = { it.first().takeIf { letter -> letter != '-' } },
        eligible = {
            reads.asked += it
            eligible(it)
        },
        readBatch = { batch ->
            reads.batches += batch
            batch.flatMap { names[it].orEmpty() }
        },
    )

    @Test
    fun `a repeated group is read once`() {
        val reads = Reads()

        levels(listOf("a1", "a0"), reads)

        assertEquals(listOf(setOf("a1"), setOf("b1"), setOf("c1")), reads.batches)
        assertEquals(listOf("a1", "b1", "c1"), reads.asked)
    }

    @Test
    fun `an ineligible first candidate uses up its group`() {
        val reads = Reads()

        levels(listOf("a1", "a0"), reads, eligible = { it != "a1" })

        assertEquals(emptyList(), reads.batches)
        assertEquals(listOf("a1"), reads.asked)
    }

    @Test
    fun `a candidate with no group is not read`() {
        val reads = Reads()

        levels(listOf("-1", "b1"), reads)

        assertEquals(listOf(setOf("b1"), setOf("a3", "c1")), reads.batches)
        assertEquals(listOf("b1", "a3", "c1"), reads.asked)
    }

    @Test
    fun `an empty frontier reads nothing`() {
        val reads = Reads()

        levels(emptyList(), reads)

        assertEquals(emptyList(), reads.batches)
        assertEquals(emptyList(), reads.asked)
    }

    @Test
    fun `the seen set keeps its groups for a later call`() {
        val seen = HashSet<Char>()
        levels(listOf("a1"), Reads(), seen)
        val later = Reads()

        levels(listOf("a1", "b1"), later, seen)

        assertEquals(setOf('a', 'b', 'c'), seen)
        assertEquals(emptyList(), later.batches)
    }
}
