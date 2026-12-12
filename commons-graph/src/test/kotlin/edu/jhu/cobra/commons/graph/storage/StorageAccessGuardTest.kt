/*
 * Storage guard tests for acquisition and read-scope ownership.
 * - `reject reentrant mutation after acquisition and restore the hold count`: six mutation entries, including close.
 * - `let a waiting writer proceed after the read scope exits`: another thread sees depth zero after acquiring.
 * - `leave no hold on failed or interrupted acquisition`: both tryLock forms and interruptible acquisition.
 */
package edu.jhu.cobra.commons.graph.storage

import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class StorageAccessGuardTest {
    @Test
    fun `reject reentrant mutation after acquisition and restore the hold count`() {
        val lock = ReleaseCountingLock()
        val guard = StorageAccessGuard(lock)
        val mutation = guard.mutationLock
        val attempts =
            listOf<Pair<String, () -> Unit>>(
                "lock" to { mutation.lock() },
                "tryLock" to { mutation.tryLock() },
                "timed tryLock" to { mutation.tryLock(0, TimeUnit.NANOSECONDS) },
                "lockInterruptibly" to { mutation.lockInterruptibly() },
                "write" to { guard.write { error("Must not write") } },
                "close" to { guard.close { error("Must not close") } },
            )
        guard.readScoped {
            guard.readScoped {
                for ((entry, attempt) in attempts) {
                    val releases = lock.releases
                    val failure = assertFailsWith<IllegalStateException>(entry, attempt)
                    assertEquals("Mutation inside a read scope", failure.message, entry)
                    assertEquals(2, lock.holdCount, entry)
                    assertEquals(releases + 1, lock.releases, entry)
                }
            }
            assertEquals(1, lock.holdCount)
            assertFailsWith<IllegalStateException> { guard.write {} }
        }
        assertEquals(0, lock.holdCount)
        assertEquals(1, guard.write { lock.holdCount })
    }

    @Test
    fun `let a waiting writer proceed after the read scope exits`() {
        val waiting = CountDownLatch(1)
        val lock =
            object : ReentrantLock() {
                override fun lock() {
                    if (isLocked && !isHeldByCurrentThread) waiting.countDown()
                    super.lock()
                }
            }
        val guard = StorageAccessGuard(lock)
        val writer = FutureTask { guard.write { lock.holdCount } }
        guard.readScoped {
            Thread.ofPlatform().daemon().start(writer)
            assertTrue(waiting.await(5, TimeUnit.SECONDS))
            assertFalse(writer.isDone)
            assertEquals(1, lock.holdCount)
        }
        assertEquals(1, writer.get(5, TimeUnit.SECONDS))
        assertFalse(lock.isLocked)
    }

    @Test
    fun `leave no hold on failed or interrupted acquisition`() {
        val lock = ReentrantLock()
        val guard = StorageAccessGuard(lock)
        val mutation = guard.mutationLock
        val attempts =
            FutureTask {
                assertFalse(mutation.tryLock())
                assertFalse(mutation.tryLock(0, TimeUnit.NANOSECONDS))
                Thread.currentThread().interrupt()
                assertFailsWith<InterruptedException> { mutation.lockInterruptibly() }
                lock.holdCount
            }
        guard.readScoped {
            Thread.ofPlatform().daemon().start(attempts)
            assertEquals(0, attempts.get(5, TimeUnit.SECONDS))
            assertEquals(1, lock.holdCount)
        }
    }
}

private class ReleaseCountingLock : ReentrantLock() {
    var releases = 0
        private set

    override fun unlock() {
        super.unlock()
        releases++
    }
}
