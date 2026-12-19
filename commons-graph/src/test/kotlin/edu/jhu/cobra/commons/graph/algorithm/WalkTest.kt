/**
 * Behavioral tests for the breadth-first walk and the filtered reachability over caller-supplied adjacency.
 *
 * - `a chain is walked in order without its start` -- the start is excluded, each item follows its parent
 * - `a diamond item is given once at its first reach` -- two paths to one item, breadth-first order
 * - `a cycle through the start does not give the start` -- the start stays excluded
 * - `a parallel adjacency item gives its item once` -- two adjacency items reaching one item
 * - `an adjacency item that resolves to nothing is skipped` -- the walk goes on past it
 * - `an early stop leaves later adjacencies unread` -- one adjacency call per key the consumer needed
 * - `the eager form hands over the items of the lazy form` -- same items, same order, one read per expanded key
 * - `reachability includes a start that the predicate rejects` -- the start is always in the result
 * - `reachability tests a rejected item once and does not expand it` -- two paths to one rejected item
 * - `reachability ends on a cycle and keeps discovery order` -- a cycle back to the start
 * - `reachability expands the last reached item first` -- the order `next` is called in
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class WalkTest {
    // Adjacency items are neighbor keys; a key without an entry has no neighbors.
    private fun lazy(
        graph: Map<Int, List<Int>>,
        reads: MutableList<Int> = mutableListOf(),
        resolve: (Int) -> Int? = { it },
    ): Sequence<Int> =
        breadthFirstSequence(
            start = 0,
            adjacent = { key ->
                reads += key
                graph[key].orEmpty().asSequence()
            },
            resolve = resolve,
            keyOf = { it },
        )

    private fun reach(
        graph: Map<Int, List<Int>>,
        expanded: MutableList<Int> = mutableListOf(),
        admits: (Int) -> Boolean = { true },
    ): Set<Int> =
        reachableKeys(
            start = 0,
            next = { item ->
                expanded += item
                graph[item].orEmpty().asSequence()
            },
            keyOf = { it },
            admits = admits,
        )

    @Test
    fun `a chain is walked in order without its start`() {
        assertEquals(listOf(1, 2, 3), lazy(mapOf(0 to listOf(1), 1 to listOf(2), 2 to listOf(3))).toList())
    }

    @Test
    fun `a diamond item is given once at its first reach`() {
        val diamond = mapOf(0 to listOf(1, 2), 1 to listOf(3), 2 to listOf(3), 3 to listOf(4))
        assertEquals(listOf(1, 2, 3, 4), lazy(diamond).toList())
    }

    @Test
    fun `a cycle through the start does not give the start`() {
        assertEquals(listOf(1, 2), lazy(mapOf(0 to listOf(1), 1 to listOf(2), 2 to listOf(0))).toList())
    }

    @Test
    fun `a parallel adjacency item gives its item once`() {
        assertEquals(listOf(1), lazy(mapOf(0 to listOf(1, 1))).toList())
    }

    @Test
    fun `an adjacency item that resolves to nothing is skipped`() {
        val graph = mapOf(0 to listOf(1, 2), 2 to listOf(3))
        assertEquals(listOf(2, 3), lazy(graph, resolve = { it.takeIf { key -> key != 1 } }).toList())
    }

    @Test
    fun `an early stop leaves later adjacencies unread`() {
        val reads = mutableListOf<Int>()
        val sequence = lazy(mapOf(0 to listOf(1, 2), 1 to listOf(3), 2 to listOf(4)), reads)
        assertEquals(emptyList(), reads)
        assertEquals(1, sequence.first())
        assertEquals(listOf(0), reads)
        assertEquals(listOf(1, 2, 3), sequence.take(3).toList())
        assertEquals(listOf(0, 0, 1), reads)
    }

    @Test
    fun `the eager form hands over the items of the lazy form`() {
        val graph = mapOf(0 to listOf(1, 2), 1 to listOf(3, 0), 2 to listOf(3), 3 to listOf(4))
        val reads = mutableListOf<Int>()
        val visited = mutableListOf<Int>()
        forEachBreadthFirst(
            start = 0,
            adjacent = { key ->
                reads += key
                graph[key].orEmpty().asSequence()
            },
            resolve = { it },
            keyOf = { it },
            visit = { visited += it },
        )
        assertEquals(lazy(graph).toList(), visited)
        assertEquals(listOf(0, 1, 2, 3, 4), reads)
    }

    @Test
    fun `reachability includes a start that the predicate rejects`() {
        assertEquals(setOf(0), reach(mapOf(0 to listOf(1)), admits = { false }))
    }

    @Test
    fun `reachability tests a rejected item once and does not expand it`() {
        val tested = mutableListOf<Int>()
        val expanded = mutableListOf<Int>()
        val graph = mapOf(0 to listOf(1, 2), 1 to listOf(3), 2 to listOf(3), 3 to listOf(4))
        val keys =
            reach(graph, expanded) { item ->
                tested += item
                item != 3
            }
        assertEquals(setOf(0, 1, 2), keys)
        assertEquals(listOf(0, 2, 1), expanded)
        assertEquals(listOf(1, 2, 3), tested)
    }

    @Test
    fun `reachability ends on a cycle and keeps discovery order`() {
        assertEquals(listOf(0, 1, 2), reach(mapOf(0 to listOf(1), 1 to listOf(2), 2 to listOf(0, 1))).toList())
    }

    @Test
    fun `reachability expands the last reached item first`() {
        val expanded = mutableListOf<Int>()
        val keys = reach(mapOf(0 to listOf(1, 2), 1 to listOf(3), 2 to listOf(4)), expanded)
        assertEquals(listOf(0, 1, 2, 4, 3), keys.toList())
        assertEquals(listOf(0, 2, 4, 1, 3), expanded)
    }
}
