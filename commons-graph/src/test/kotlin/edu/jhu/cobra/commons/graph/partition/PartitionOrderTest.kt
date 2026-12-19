/**
 * Behavioral tests for the order of the entries a request holds.
 *
 * - `entries without partition keys come first and eligible entries follow in sort key order` -- ineligible
 *   entries are dropped
 * - `each entry is asked once for its keys, its eligibility and its sort key` -- the counts stay at one per entry
 */
package edu.jhu.cobra.commons.graph.partition

import kotlin.test.Test
import kotlin.test.assertEquals

internal class PartitionOrderTest {

    private class Entry(val name: String, val keys: Set<String>?)

    @Test
    fun `entries without partition keys come first and eligible entries follow in sort key order`() {
        val entries = listOf(
            Entry("z", keys = setOf("a")),
            Entry("u2", keys = null),
            Entry("b", keys = setOf("a")),
            Entry("drop", keys = setOf("x")),
            Entry("u1", keys = null),
        )
        val ordered = orderByPartition(
            entries.asSequence(),
            partitionKeys = { it.keys },
            eligible = { _, keys -> "a" in keys },
            sortKey = { it.name },
        ).map { it.name }.toList()
        assertEquals(listOf("u2", "u1", "b", "z"), ordered)
    }

    @Test
    fun `each entry is asked once for its keys, its eligibility and its sort key`() {
        val entries = List(4) { Entry("n$it", keys = setOf("a")) }
        val calls = mutableMapOf<String, Int>()
        fun count(what: String, entry: Entry) = calls.merge("$what ${entry.name}", 1, Int::plus)
        orderByPartition(
            entries.asSequence(),
            partitionKeys = { count("keys", it); it.keys },
            eligible = { entry, _ -> count("eligible", entry); true },
            sortKey = { count("sort", it); it.name },
        ).toList()
        assertEquals(12, calls.size)
        assertEquals(setOf(1), calls.values.toSet())
    }
}
