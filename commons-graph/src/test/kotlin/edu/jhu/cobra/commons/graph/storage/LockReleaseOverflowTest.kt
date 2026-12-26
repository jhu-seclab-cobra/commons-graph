package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.value.StrVal
import java.util.concurrent.FutureTask
import kotlin.test.Ignore
import kotlin.test.Test
import kotlin.test.assertEquals

/** Each storage call that ends in a stack overflow must leave the lock free for another thread. */
internal class LockReleaseOverflowTest {
    @Test
    @Ignore("A stack overflow inside the unlock of a storage read outside a section keeps its read hold")
    fun `a read that exhausts the stack lets another thread write`() {
        checkOverflow { storage -> readUntilOverflow(storage) }
    }

    @Test
    @Ignore("A stack overflow inside the unlock of a storage write outside a section keeps its write hold")
    fun `a write that exhausts the stack lets another thread write`() {
        checkOverflow { storage -> writeUntilOverflow(storage) }
    }

    @Test
    @Ignore("The exit of a critical section releases write holds only, not a read hold a nested call left")
    fun `a section whose reads exhaust the stack lets another thread write`() {
        checkOverflow { storage -> storage.criticalSection { readUntilOverflow(storage) } }
    }

    /** Repeats [operation] below different stack depths, since only some depths overflow inside the unlock. */
    private fun checkOverflow(operation: (IStorage) -> Unit) {
        val storage = NativeConcurStorageImpl()
        val lock = storage.criticalSectionLock
        val trial = FutureTask {
            repeat(DEPTHS) { depth ->
                try {
                    callBelow(depth, storage, operation)
                    error("Expected stack exhaustion")
                } catch (_: StackOverflowError) {
                    if (!lock.tryLock()) return@FutureTask "read hold at depth $depth"
                    lock.unlock()
                    if (lock.holdsOfCurrentThread() != 0) return@FutureTask "write hold at depth $depth"
                }
            }
            "released"
        }
        Thread(null, trial, "storage-overflow", STACK_BYTES).start()
        val result = trial.get()
        val entered = lock.tryLock()
        if (entered) lock.unlock()
        assertEquals("released" to true, result to entered)
    }

    private fun callBelow(depth: Int, storage: IStorage, operation: (IStorage) -> Unit) {
        if (depth == 0) operation(storage) else callBelow(depth - 1, storage, operation)
    }

    private fun readUntilOverflow(storage: IStorage) {
        storage.containsNode(0)
        readUntilOverflow(storage)
    }

    private fun writeUntilOverflow(storage: IStorage) {
        storage.setMeta("key", StrVal("value"))
        writeUntilOverflow(storage)
    }

    private companion object {
        const val DEPTHS = 256
        const val STACK_BYTES = 256L * 1024
    }
}
