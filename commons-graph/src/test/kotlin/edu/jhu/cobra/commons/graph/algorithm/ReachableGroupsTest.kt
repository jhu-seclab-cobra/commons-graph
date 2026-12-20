/*
 * Scans of reachable groups.
 * - `seed failure stops before lookup` checks the unread seed suffix.
 * - `group failure leaves later work unread` checks lazy members, groups and queued keys.
 * - `a repeated key has one lookup` checks a cycle back to the seed key.
 * - `two keys share one group scan` checks marking across lookups.
 * - `no group gives false` checks the nonempty requirement.
 * - `cancellation precedes every removal` checks queue order including a repeated key.
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class ReachableGroupsTest {
    private fun scan(items: Sequence<Int>, add: (Int) -> Unit): Boolean {
        for (item in items) {
            if (item < 0) return false
            add(item)
        }
        return true
    }

    @Test
    fun `seed failure stops before lookup`() {
        val seed = sequence {
            yield(1)
            yield(-1)
            error("Read beyond failure")
        }
        val result = scanReachableGroups<Int, Int, Int>(seed, { error("Lookup") }, { error("Read") }, {}, ::scan)
        assertEquals(false, result)
    }

    @Test
    fun `group failure leaves later work unread`() {
        val result = scanReachableGroups(
            seed = sequenceOf(1, 2),
            groupsAt = { key -> if (key == 1) listOf(3, 4) else error("Later lookup") },
            members = { group ->
                check(group == 3)
                sequence {
                    yield(-1)
                    error("Later member")
                }
            },
            cancel = {},
            scan = ::scan,
        )
        assertEquals(false, result)
    }

    @Test
    fun `a repeated key has one lookup`() {
        val reads = mutableListOf<Int>()
        val result = scanReachableGroups(sequenceOf(1), { reads += it; listOf(2) }, { sequenceOf(1) }, {}, ::scan)
        assertEquals(true, result)
        assertEquals(listOf(1), reads)
    }

    @Test
    fun `two keys share one group scan`() {
        val reads = mutableListOf<Int>()
        val result = scanReachableGroups(
            seed = sequenceOf(1, 2),
            groupsAt = { listOf(3) },
            members = { group ->
                reads += group
                emptySequence()
            },
            cancel = {},
            scan = ::scan,
        )
        assertEquals(true, result)
        assertEquals(listOf(3), reads)
    }

    @Test
    fun `no group gives false`() {
        val result = scanReachableGroups(sequenceOf(1), { emptyList<Int>() }, { error("Read") }, {}, ::scan)
        assertEquals(false, result)
    }

    @Test
    fun `cancellation precedes every removal`() {
        val events = mutableListOf<String>()
        scanReachableGroups(
            seed = sequenceOf(1, 2, 1),
            groupsAt = { key ->
                events += "read $key"
                emptyList<Int>()
            },
            members = { error("Read") },
            cancel = { events += "cancel" },
            scan = ::scan,
        )
        assertEquals(listOf("cancel", "read 1", "cancel", "read 2", "cancel"), events)
    }
}
