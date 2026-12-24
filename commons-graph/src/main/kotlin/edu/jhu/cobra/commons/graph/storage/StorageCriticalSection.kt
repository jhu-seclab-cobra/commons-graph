package edu.jhu.cobra.commons.graph.storage

import java.util.concurrent.locks.Lock
import java.util.concurrent.locks.ReentrantLock
import java.util.concurrent.locks.ReentrantReadWriteLock

// Design: docs/design-storage-concurrency.md#storage-critical-section

/**
 * Runs [action] holding this storage's [IStorage.criticalSectionLock], or
 * unguarded when the storage is not thread-safe.
 *
 * [IStorage] implementations guarantee only that each individual call is atomic.
 * A graph-layer operation that makes several sequential calls per logical step
 * (allocate an ID then persist it, check-then-create, read-modify-write, a
 * multi-edge traversal) needs this lock to keep that sequence atomic as a unit
 * when several threads share one storage instance. Every graph and poset over
 * one storage serializes through that storage's lock.
 *
 * Reentrant: a call nested inside another critical section on the same storage,
 * on the same thread, proceeds without blocking, and so does every storage call
 * the action makes. A thread that already holds the lock enters without taking
 * it again: its hold excludes every other thread until the outermost holder
 * exits, so a second hold would add no exclusion.
 *
 * The lock is released on every exit, a [StackOverflowError] included. A section
 * that takes the lock and finds too little stack to release it throws the overflow
 * before it takes the lock, and every exit also releases the holds that a storage
 * call made by [action] left behind when the overflow cut that call's own release.
 */
public inline fun <T> IStorage.criticalSection(action: () -> T): T {
    val lock = criticalSectionLock ?: return action()
    val outerHolds = lock.reserveStackToRelease()
    // A thread with a counted hold already excludes the others; only a thread without one takes the lock.
    if (outerHolds <= 0) lock.lock()
    try {
        return action()
    } finally {
        lock.releaseDownTo(outerHolds)
    }
}

// Frames of `reserve` that must fit in the stack at a section's frame before the section takes its lock. The release
// of the lock (`holdsOfCurrentThread`, `unlock`, and the release in AbstractQueuedSynchronizer) runs at that frame, and
// `StorageCriticalSectionTest` leaves the lock held at 4 frames and passes at 8; 16 is twice that.
private const val RELEASE_FRAMES = 16

/**
 * Returns the holds this thread has on this lock, or -1 when the lock does not count them, after preparing the entry
 * of a section at the caller's frame.
 *
 * A thread without a hold is about to take the lock: this throws [StackOverflowError] when less stack than
 * [RELEASE_FRAMES] frames is free at the caller's frame. Taking the lock after this check leaves the stack the release
 * of the lock needs when the section exits at the same frame; the check runs before the lock is taken so that the
 * overflow it raises leaves no hold behind.
 *
 * A thread that already holds the lock takes no hold in the section, so the section has no release of its own to
 * reserve stack for. A holder that is itself a section reserved stack at its own frame and releases down to its entry
 * holds; a holder that takes the lock with a plain `withLock` reserves none.
 * Such an entry runs only the checks the lock applies after an acquisition ([HoldCountingLock.checkHeldEntry]).
 */
@PublishedApi
internal fun Lock.reserveStackToRelease(): Int {
    val holds = holdsOfCurrentThread()
    if (holds > 0) {
        if (this is HoldCountingLock) checkHeldEntry()
        return holds
    }
    reserve(RELEASE_FRAMES, 1L, 2L, 3L, 4L, 5L, 6L)
    return holds
}

private fun reserve(frames: Int, a: Long, b: Long, c: Long, d: Long, e: Long, f: Long): Long =
    if (frames == 0) a + f else reserve(frames - 1, b, c, d, e, f, a) + a + b + c + d + e + f

/**
 * Releases this lock until this thread holds it [outerHolds] times; releases it once when the lock does not count holds
 * ([outerHolds] is -1). A section entered by a holder releases nothing unless a storage call of the section lost its
 * own release to a [StackOverflowError]; a section that took the lock releases more than once only in that case.
 */
@PublishedApi
internal fun Lock.releaseDownTo(outerHolds: Int) {
    if (outerHolds < 0) {
        unlock()
        return
    }
    while (holdsOfCurrentThread() > outerHolds) unlock()
}

internal fun Lock.holdsOfCurrentThread(): Int = when (this) {
    is ReentrantReadWriteLock.WriteLock -> holdCount
    is ReentrantLock -> holdCount
    is HoldCountingLock -> holdsOfCurrentThread()
    else -> -1
}

/** A [Lock] that wraps another and reports the holds the current thread has on it. */
internal interface HoldCountingLock : Lock {
    fun holdsOfCurrentThread(): Int

    /**
     * Runs the checks [lock] applies after an acquisition, for a thread that holds the lock and enters a critical
     * section without acquiring it again.
     *
     * @throws IllegalStateException The checks reject the entry.
     */
    fun checkHeldEntry()
}
