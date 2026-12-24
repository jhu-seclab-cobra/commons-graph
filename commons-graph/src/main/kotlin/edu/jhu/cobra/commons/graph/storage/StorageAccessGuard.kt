package edu.jhu.cobra.commons.graph.storage

import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.Lock
import kotlin.concurrent.withLock

// Design: docs/design-storage-capabilities.md#read-scope

// The adapter shares the storage lock; no independent lock can interleave a compound storage operation.
internal class StorageAccessGuard(private val lock: Lock) {
    private var closed = false

    // Only the thread holding the storage lock accesses this field.
    private var readDepth = 0

    val mutationLock: Lock = object : HoldCountingLock, Lock by lock {
        override fun holdsOfCurrentThread(): Int = lock.holdsOfCurrentThread()
        override fun checkHeldEntry() {
            checkWritable()
            checkOpen()
        }
        override fun lock() { acquire { lock.lock(); true } }
        override fun lockInterruptibly() { acquire { lock.lockInterruptibly(); true } }
        override fun tryLock(): Boolean = acquire { lock.tryLock() }
        override fun tryLock(time: Long, unit: TimeUnit): Boolean = acquire { lock.tryLock(time, unit) }
    }

    private inline fun acquire(action: () -> Boolean): Boolean {
        if (!action()) return false
        try {
            checkWritable()
            checkOpen()
        } catch (failure: IllegalStateException) {
            lock.unlock()
            throw failure
        }
        return true
    }

    fun checkOpen() { check(!closed) { "Storage access is closed" } }

    private fun checkWritable() {
        check(readDepth == 0) { "Mutation inside a read scope" }
    }

    // A graph operation already excludes writers. Explicit nested scopes keep their own holds.
    inline fun <R> read(action: () -> R): R {
        if (lock.holdsOfCurrentThread() > 0 && readDepth == 0) {
            checkOpen()
            return action()
        }
        return lock.withLock {
            checkOpen()
            action()
        }
    }

    inline fun <R> readScoped(action: () -> R): R =
        read {
            readDepth++
            try {
                action()
            } finally {
                readDepth--
            }
        }

    fun <R> write(action: () -> R): R =
        lock.withLock {
            checkWritable()
            checkOpen()
            action()
        }

    fun close(action: () -> Unit) {
        lock.withLock {
            checkWritable()
            if (closed) return
            try {
                action()
            } finally {
                closed = true
            }
        }
    }
}

// One callback owns each borrowed scope; immutable/captured return values have no scope dependency.
internal class StorageScope(private val guard: StorageAccessGuard) {
    private val thread = Thread.currentThread()
    private var active = true

    fun checkActive() {
        check(Thread.currentThread() === thread) { "Storage scope used on another thread" }
        guard.checkOpen()
        check(active) { "Storage scope has expired" }
    }

    fun expire() { active = false }
}
