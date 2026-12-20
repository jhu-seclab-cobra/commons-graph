/*
 * Adding a member through the Storage critical section.
 * - `a hit reads once outside the lock` checks that the first read suffices.
 * - `a miss reads again under the lock and writes the union` checks the callback order.
 * - `concurrent additions of the same member write once` checks the second membership test.
 * - `concurrent additions of different members keep both` checks the source of the union.
 * - `a failed write leaves the original set unchanged` checks failure propagation and input preservation.
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.SetVal
import edu.jhu.cobra.commons.value.StrVal
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.FutureTask
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class SetAdditionTest {
    private val storage = NativeConcurStorageImpl()
    private val first = StrVal("first")
    private val second = StrVal("second")

    @Test
    fun `a hit reads once outside the lock`() {
        val holds = mutableListOf<Int>()
        val added =
            storage.addMember(first, read = {
                holds.add(storage.criticalSectionLock.holdsOfCurrentThread())
                setOf(first)
            }) { error("unexpected write") }
        assertFalse(added)
        assertEquals(listOf(0), holds)
    }

    @Test
    fun `a miss reads again under the lock and writes the union`() {
        val holds = mutableListOf<Int>()
        val added =
            storage.addMember(second, read = {
                holds.add(storage.criticalSectionLock.holdsOfCurrentThread())
                setOf(first)
            }) { members ->
                holds.add(storage.criticalSectionLock.holdsOfCurrentThread())
                assertEquals(setOf(first, second), members)
            }
        assertTrue(added)
        assertEquals(listOf(0, 1, 1), holds)
    }

    @Test
    fun `concurrent additions of the same member write once`() {
        assertEquals(setOf<IValue>(first), addTogether(first, first))
    }

    @Test
    fun `concurrent additions of different members keep both`() {
        assertEquals(setOf<IValue>(first, second), addTogether(first, second))
    }

    private fun addTogether(
        left: IValue,
        right: IValue,
    ): Set<IValue> {
        val bothRead = CyclicBarrier(2)
        val writes = AtomicInteger()
        val tasks =
            listOf(left, right).map { member ->
                FutureTask {
                    var reads = 0
                    val added =
                        storage.addMember(member, read = {
                            val snapshot = storage.getMeta("members") as SetVal?
                            reads++
                            if (reads == 1) bothRead.await()
                            snapshot
                        }) { members ->
                            writes.incrementAndGet()
                            storage.setMeta("members", SetVal(members))
                        }
                    assertEquals(2, reads)
                    added
                }
            }
        for (task in tasks) thread { task.run() }
        val successes = tasks.count { it.get() }
        assertEquals(setOf(left, right).size, successes)
        assertEquals(successes, writes.get())
        return storage.getMeta("members") as SetVal
    }

    @Test
    fun `a failed write leaves the original set unchanged`() {
        val original = mutableSetOf(first)
        assertFailsWith<IllegalStateException> {
            storage.addMember(second, read = { original }) { error("write rejected") }
        }
        assertEquals(setOf(first), original)
        assertEquals(0, storage.criticalSectionLock.holdsOfCurrentThread())
    }
}
