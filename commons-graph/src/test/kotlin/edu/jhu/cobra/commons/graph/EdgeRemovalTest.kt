package edu.jhu.cobra.commons.graph

import kotlin.test.Test
import kotlin.test.assertEquals

/*
 * The removal of the accepted Edges of one sequence.
 *
 * - `the accepted edges are collected before the first removal` -- a removal that shortens the read list loses none
 * - `the test runs once per edge and the removal once per accepted edge` -- counts, in the order of the edges
 * - `an empty sequence tests and removes nothing`
 */
internal class EdgeRemovalTest {
    @Test
    fun `the accepted edges are collected before the first removal`() {
        val live = mutableListOf(1, 2, 3, 4)
        val edges =
            sequence {
                var index = 0
                while (index < live.size) yield(live[index++])
            }
        removeEdges(edges, { true }) { live.remove(it) }
        assertEquals(emptyList(), live)
    }

    @Test
    fun `the test runs once per edge and the removal once per accepted edge`() {
        val tested = ArrayList<Int>()
        val removed = ArrayList<Int>()
        val accept = { edge: Int ->
            tested += edge
            edge % 2 == 0
        }
        removeEdges(sequenceOf(5, 6, 7, 8), accept) { removed += it }
        assertEquals(listOf(5, 6, 7, 8), tested)
        assertEquals(listOf(6, 8), removed)
    }

    @Test
    fun `an empty sequence tests and removes nothing`() {
        var calls = 0
        val accept = { _: Int ->
            calls++
            true
        }
        removeEdges(emptySequence<Int>(), accept) { calls++ }
        assertEquals(0, calls)
    }
}
