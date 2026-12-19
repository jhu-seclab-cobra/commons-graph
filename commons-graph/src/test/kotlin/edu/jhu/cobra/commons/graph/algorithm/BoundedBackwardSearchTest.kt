/*
 * Tests of the backward search with a stop and an admit boundary.
 *
 * - `no boundary visits every predecessor and reads each key once` -- a diamond, one read per expanded key
 * - `a stopped key is recorded and not expanded` -- the walk ends at the key on that path only
 * - `a stop is asked before admit and again at each occurrence` -- two paths to one stopped key
 * - `a rejected key is not visited and not expanded` -- the boundary of a region
 * - `a cycle through the start puts the start in the visited set` -- the start is expanded twice
 * - `a start without a cycle is not visited` -- the start stays out
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class BoundedBackwardSearchTest {
    // Predecessors by key: 1 follows 2 and 3; 2 and 3 follow 4; 4 follows 5.
    private val before = mapOf(1 to listOf(2, 3), 2 to listOf(4), 3 to listOf(4), 4 to listOf(5))

    // A search from 1 that records each key whose predecessors it reads.
    private fun search(
        reads: MutableList<Int> = mutableListOf(),
        graph: Map<Int, List<Int>> = before,
        stop: (Int) -> Boolean = { false },
        admit: (Int) -> Boolean = { true },
    ): BoundedReach<Int> =
        boundedBackwardSearch(
            start = 1,
            predecessors = { key ->
                reads += key
                graph[key].orEmpty().asSequence()
            },
            stop = stop,
            admit = admit,
        )

    @Test
    fun `no boundary visits every predecessor and reads each key once`() {
        val reads = mutableListOf<Int>()

        val reach = search(reads)

        assertEquals(setOf(2, 3, 4, 5), reach.visited)
        assertEquals(emptySet(), reach.stopped)
        assertEquals(listOf(1, 2, 3, 4, 5), reads.sorted())
    }

    @Test
    fun `a stopped key is recorded and not expanded`() {
        val reads = mutableListOf<Int>()

        val reach = search(reads, stop = { it == 3 })

        assertEquals(setOf(2, 4, 5), reach.visited)
        assertEquals(setOf(3), reach.stopped)
        assertEquals(listOf(1, 2, 4, 5), reads.sorted())
    }

    @Test
    fun `a stop is asked before admit and again at each occurrence`() {
        val stops = mutableListOf<Int>()
        val admits = mutableListOf<Int>()

        val reach =
            search(
                stop = {
                    stops += it
                    it == 4
                },
                admit = {
                    admits += it
                    true
                },
            )

        assertEquals(setOf(2, 3), reach.visited)
        assertEquals(setOf(4), reach.stopped)
        assertEquals(listOf(2, 3, 4, 4), stops.sorted())
        assertEquals(listOf(2, 3), admits.sorted())
    }

    @Test
    fun `a rejected key is not visited and not expanded`() {
        val reads = mutableListOf<Int>()

        val reach = search(reads, admit = { it != 4 })

        assertEquals(setOf(2, 3), reach.visited)
        assertEquals(emptySet(), reach.stopped)
        assertEquals(listOf(1, 2, 3), reads.sorted())
    }

    @Test
    fun `a cycle through the start puts the start in the visited set`() {
        val reads = mutableListOf<Int>()

        val reach = search(reads, graph = mapOf(1 to listOf(2), 2 to listOf(1)))

        assertEquals(setOf(1, 2), reach.visited)
        assertEquals(listOf(1, 1, 2), reads.sorted())
    }

    @Test
    fun `a start without a cycle is not visited`() {
        val reach = search(admit = { it != 5 })

        assertEquals(setOf(2, 3, 4), reach.visited)
    }
}
