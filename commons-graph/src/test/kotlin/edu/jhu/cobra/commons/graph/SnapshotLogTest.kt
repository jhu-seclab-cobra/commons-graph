/*
 * Ordered snapshots.
 * - `a repeated snapshot keeps its first position` checks equality by label and ordered keys.
 * - `later mutations and recordings leave earlier reads intact` checks both copies.
 * - `empty input is recorded only at its point and in its log` checks isolation and absent points.
 * - `concurrent recordings preserve every distinct input` checks shared and separate writes.
 * - `ten thousand recordings project each value once` checks work over one hundred points.
 */
package edu.jhu.cobra.commons.graph

import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class SnapshotLogTest {
    @Test
    fun `a repeated snapshot keeps its first position`() {
        val log = SnapshotLog<Int, String, Int, String>(String::length)
        log.record(1, "a", listOf("x", "yy"))
        log.record(1, "b", listOf("x", "yy"))
        log.record(1, "a", listOf("yy", "x"))
        log.record(1, "a", listOf("z", "ww"))
        assertEquals(
            listOf(Snapshot("a", listOf(1, 2)), Snapshot("b", listOf(1, 2)), Snapshot("a", listOf(2, 1))),
            log.snapshots(1),
        )
    }

    @Test
    fun `later mutations and recordings leave earlier reads intact`() {
        val log = SnapshotLog<Int, String, Int, Int> { it }
        val values = mutableListOf(1, 1)
        log.record(1, "a", values)
        val first = log.snapshots(1)
        values.clear()
        log.record(1, "a", values)
        assertEquals(listOf(Snapshot("a", listOf(1, 1))), first)
        assertFailsWith<UnsupportedOperationException> { (first.single().values as MutableList<Int>).clear() }
    }

    @Test
    fun `empty input is recorded only at its point and in its log`() {
        val log = SnapshotLog<Int, String, Int, Int> { it }
        val other = SnapshotLog<Int, String, Int, Int> { it }
        log.record(1, "a", emptyList())
        log.record(2, "b", listOf(1))
        assertEquals(listOf(Snapshot<String, Int>("a", emptyList())), log.snapshots(1))
        assertEquals(listOf(Snapshot("b", listOf(1))), log.snapshots(2))
        assertEquals(emptyList(), other.snapshots(1))
    }

    @Test
    fun `concurrent recordings preserve every distinct input`() {
        val log = SnapshotLog<Int, String, Int, Int> { it }
        val inputs = (1..20).map { listOf(it) }
        Executors.newFixedThreadPool(4).use { pool ->
            val writes = List(4) { pool.submit { for (input in inputs) log.record(1, "a", input) } }
            for (write in writes) write.get()
        }
        assertEquals(inputs, log.snapshots(1).map { it.values })
    }

    @Test
    fun `ten thousand recordings project each value once`() {
        var calls = 0
        val log = SnapshotLog<Int, Int, Int, Int> { value ->
            calls++
            value
        }
        val values = List(20) { it }
        repeat(10_000) { log.record(it % 100, it, values) }
        assertEquals(200_000, calls)
        repeat(100) { assertEquals(100, log.snapshots(it).size) }
    }
}
