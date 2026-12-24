package edu.jhu.cobra.commons.graph.storage.nio

import edu.jhu.cobra.commons.graph.storage.IStorage
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.WRITE
import kotlin.io.path.createDirectories
import kotlin.io.path.exists

// Design: docs/design-storage-graph-cache.md#graphcachedirectory

/**
 * Guards a cache directory that holds an export of a storage.
 *
 * A cache directory `<parent>/<name>` has three siblings: the lock file `.<name>.lock`, the previous directory
 * `.<name>.previous` that exists only while a publication runs or was interrupted, and the stages
 * `.<name>-<unique>` that exist only while an export runs. The lock coordinates threads and processes through the
 * file system; no registry of locks lives in memory. Algorithm: `docs/spec-storage-graph-cache.md`.
 */
public object GraphCacheDirectory {
    private const val LOCK_RETRY_MILLIS = 10L

    /**
     * Runs [action] while holding the exclusive lock of [cache]; returns its result.
     *
     * A contender in the same JVM retries every 10 ms. Under the lock and before [action], a previous directory
     * left by an interrupted publication is restored when [cache] is absent and removed when both exist. The
     * lock file is not removed.
     *
     * @throws InterruptedException when the calling thread is interrupted while it waits for the lock.
     * @throws IOException when the lock file, the recovery or [action] fails with it.
     */
    public fun <T> withLock(cache: Path, action: () -> T): T {
        val target = cache.toAbsolutePath()
        target.parent.createDirectories()
        val lockFile = target.resolveSibling(".${target.fileName}.lock")
        return FileChannel.open(lockFile, CREATE, WRITE).use { channel ->
            acquire(channel).use {
                recover(target)
                action()
            }
        }
    }

    /**
     * Exports [storage] to a unique stage next to [cache], lets [addFiles] write more files into the stage, and
     * replaces [cache] by the stage under the lock.
     *
     * The thread's interrupt flag is checked after [addFiles] and before the lock. A failure or an interruption
     * at any step leaves the previous [cache] unchanged; the stage is removed on every exit.
     *
     * @param addFiles receives the stage directory after the export and before publication.
     * @throws InterruptedException when the thread is interrupted before publication or while it waits for the lock.
     * @throws IOException when the stage, the export, [addFiles] or the publication fails with it.
     */
    public fun exportStaged(cache: Path, storage: IStorage, addFiles: (stage: Path) -> Unit = {}) {
        val target = cache.toAbsolutePath()
        target.parent.createDirectories()
        val stage = Files.createTempDirectory(target.parent, ".${target.fileName}-")
        try {
            NativeCsvIOImpl.export(stage, storage)
            addFiles(stage)
            if (Thread.currentThread().isInterrupted) {
                throw InterruptedException("Graph cache export interrupted: $target")
            }
            withLock(target) { publish(stage, target) }
        } finally {
            deleteDirectory(stage)
        }
    }

    /**
     * Replaces [cache] by [stage] with two atomic moves; the caller holds the lock of [cache].
     *
     * The existing [cache] moves to the previous directory first, then [stage] moves to [cache]. When the second
     * move fails, the previous directory is restored and the failure propagates; after success it is removed.
     * Both paths must lie on one file system that supports atomic moves.
     *
     * @throws IOException when a move or the removal fails.
     */
    public fun publish(stage: Path, cache: Path) {
        val target = cache.toAbsolutePath()
        val previous = previousOf(target)
        if (target.exists()) Files.move(target, previous, ATOMIC_MOVE)
        try {
            Files.move(stage, target, ATOMIC_MOVE)
        } finally {
            recover(target)
        }
    }

    private fun acquire(channel: FileChannel): FileLock {
        while (true) {
            if (Thread.currentThread().isInterrupted) throw InterruptedException("Graph cache lock interrupted")
            val lock = try {
                channel.tryLock()
            } catch (_: OverlappingFileLockException) {
                null
            }
            if (lock != null) return lock
            Thread.sleep(LOCK_RETRY_MILLIS)
        }
    }

    // A process may terminate between the two moves; the next locked access restores the complete export.
    private fun recover(target: Path) {
        val previous = previousOf(target)
        if (!previous.exists()) return
        if (target.exists()) deleteDirectory(previous) else Files.move(previous, target, ATOMIC_MOVE)
    }

    private fun previousOf(target: Path): Path = target.resolveSibling(".${target.fileName}.previous")

    private fun deleteDirectory(path: Path) {
        if (!path.toFile().deleteRecursively()) throw IOException("Cannot remove graph cache directory $path")
    }
}
