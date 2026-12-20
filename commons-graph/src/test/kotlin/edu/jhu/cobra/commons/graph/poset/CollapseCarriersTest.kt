/*
 * Carrier visits.
 * - cursor advances after the scan: visit in order and test each candidate once.
 * - repeated pair expands once: keep the first occurrence across breadth-first visits.
 * - missing required arrival fails before visits: preserve the index and label in the error.
 */
package edu.jhu.cobra.commons.graph.poset

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.fail

internal class CollapseCarriersTest {
    @Test
    fun `cursor advances after the scan`() {
        var cursor = 3L
        val tested = mutableListOf<Int>()
        val (records, next) = carriersSince<Int>(
            cursor,
            visitSince = { since, visit ->
                assertEquals(3L, since)
                for (record in 3 downTo 1) visit(record)
                assertEquals(3L, cursor)
                6L
            },
            eligible = { record ->
                tested += record
                record != 2
            },
        )
        cursor = next
        assertEquals(6L, cursor)
        assertEquals(listOf(3, 2, 1), tested)
        assertEquals(listOf(3, 1), records)
    }

    @Test
    fun `repeated pair expands once`() {
        val root = Label("root")
        val left = Label("left")
        val right = Label("right")
        val leaf = Label("leaf")
        val arrivals = mapOf(
            (root to 0) to listOf(left to 0, right to 0),
            (left to 0) to listOf(leaf to 1),
            (right to 0) to listOf(leaf to 1, leaf to 0),
        )
        val scans = mutableListOf<Label>()
        val found = earlierArrivals<Label>(
            root, count = 0, upTo = 2,
            arrival = { label, count, i -> arrivals[label to count]?.getOrNull(i) },
            visit = { label, visit ->
                scans += label
                visit(root)
                visit(label)
            },
            eligible = { it != root },
        )
        assertEquals(listOf(left, right, leaf, leaf), scans)
        assertEquals(listOf(left, right, leaf), found.toList())
    }

    @Test
    fun `missing required arrival fails before visits`() {
        val root = Label("root")
        val failure = assertFailsWith<IllegalStateException> {
            earlierArrivals<Int>(
                root, count = 0, upTo = 2,
                arrival = { _, _, i -> if (i == 0) root to 0 else null },
                visit = { _, _ -> fail() },
                eligible = { true },
            )
        }
        assertEquals("missing arrival 1 of $root", failure.message)
    }
}
