/*
 * Reverse closure and record order.
 * - `a chain includes its terminal vertex` checks a start and a vertex with no incoming records.
 * - `a diamond keeps both records in discovery order` checks shared predecessors and repeated starts.
 * - `a cycle indexes the return record` checks one incoming read per vertex and one projection per record.
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class ClosureIndexTest {
    @Test
    fun `a chain includes its terminal vertex`() {
        val (vertices, index) = closureIndex(
            starts = listOf(2),
            incoming = { if (it > 0) sequenceOf(it) else emptySequence() },
            predecessors = { listOf(it - 1) },
        )
        assertEquals(listOf(2, 1, 0), vertices.toList())
        assertEquals(mapOf(1 to listOf(2), 0 to listOf(1)), index)
    }

    @Test
    fun `a diamond keeps both records in discovery order`() {
        val records = mapOf("end" to listOf("fork"), "b" to listOf("b1", "b2"), "a" to listOf("a1"))
        val (vertices, index) = closureIndex(
            starts = listOf("end", "end"),
            incoming = { records[it].orEmpty().asSequence() },
            predecessors = { if (it == "fork") listOf("b", "a") else listOf("root") },
        )
        assertEquals(listOf("end", "b", "a", "root"), vertices.toList())
        assertEquals(listOf("b1", "b2", "a1"), index["root"])
        assertEquals(listOf("fork"), index["b"])
        assertEquals(listOf("fork"), index["a"])
    }

    @Test
    fun `a cycle indexes the return record`() {
        val reads = mutableListOf<Int>()
        val projections = mutableListOf<Int>()
        val (_, index) = closureIndex(
            starts = listOf(0, 2),
            incoming = { vertex ->
                reads += vertex
                sequenceOf(vertex)
            },
            predecessors = { record ->
                projections += record
                when (record) {
                    0 -> listOf(1)
                    1 -> listOf(0, 0)
                    else -> emptyList()
                }
            },
        )
        assertEquals(listOf(0, 2, 1), reads)
        assertEquals(reads, projections)
        assertEquals(mapOf(0 to listOf(1, 1), 1 to listOf(0)), index)
    }
}
