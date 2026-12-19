package edu.jhu.cobra.commons.graph.storage.nio

import edu.jhu.cobra.commons.graph.storage.NativeStorageImpl
import edu.jhu.cobra.commons.value.strVal
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/*
 * Black-box tests for GraphCacheDirectory: lock, staged export and publication.
 *
 * - `export over an absent cache publishes the stage` -- first publication, stage and previous gone
 * - `export over an existing cache replaces it` -- replacement removes the previous directory
 * - `export step adds a file to the published cache` -- caller step writes into the stage
 * - `failed move restores the previous directory` -- second move fails, cache keeps its old content
 * - `lock restores a previous directory left behind` -- cache absent, previous restored
 * - `lock removes a previous directory when the cache exists` -- both present, previous removed
 * - `export failure removes the stage and keeps the cache` -- failing caller step
 * - `interrupted thread fails before publication` -- interrupt flag checked after export
 * - `interrupted thread fails while waiting for the lock` -- waiter throws InterruptedException
 * - `two threads run one cache actions one at a time` -- mutual exclusion on one cache
 */
internal class GraphCacheDirectoryTest {
    private lateinit var root: Path
    private lateinit var cache: Path
    private val storage = NativeStorageImpl().also { it.addNode(mapOf("name" to "a".strVal)) }

    @BeforeTest
    fun setUp() {
        root = Files.createTempDirectory("graph-cache-test")
        cache = root.resolve("cache")
    }

    @AfterTest
    fun tearDown() {
        Thread.interrupted()
        root.toFile().deleteRecursively()
    }

    private fun names(): Set<String> = root.listDirectoryEntries().map { it.name }.toSet()

    private fun seedCache(path: Path, marker: String) {
        path.createDirectories().resolve("marker.txt").writeText(marker)
    }

    @Test
    fun `export over an absent cache publishes the stage`() {
        GraphCacheDirectory.exportStaged(cache, storage)

        assertTrue(NativeCsvIOImpl.isValidFile(cache))
        assertEquals(setOf("cache", ".cache.lock"), names())
    }

    @Test
    fun `export over an existing cache replaces it`() {
        seedCache(cache, "old")

        GraphCacheDirectory.exportStaged(cache, storage)

        assertTrue(NativeCsvIOImpl.isValidFile(cache))
        assertFalse(cache.resolve("marker.txt").exists())
        assertEquals(setOf("cache", ".cache.lock"), names())
    }

    @Test
    fun `export step adds a file to the published cache`() {
        GraphCacheDirectory.exportStaged(cache, storage) { stage -> stage.resolve("extra.txt").writeText("more") }

        assertEquals("more", cache.resolve("extra.txt").readText())
        assertTrue(NativeCsvIOImpl.isValidFile(cache))
    }

    @Test
    fun `failed move restores the previous directory`() {
        seedCache(cache, "old")

        assertFailsWith<java.io.IOException> { GraphCacheDirectory.publish(root.resolve("missing-stage"), cache) }

        assertEquals("old", cache.resolve("marker.txt").readText())
        assertEquals(setOf("cache"), names())
    }

    @Test
    fun `lock restores a previous directory left behind`() {
        seedCache(root.resolve(".cache.previous"), "kept")

        val seen = GraphCacheDirectory.withLock(cache) { cache.resolve("marker.txt").readText() }

        assertEquals("kept", seen)
        assertFalse(root.resolve(".cache.previous").exists())
    }

    @Test
    fun `lock removes a previous directory when the cache exists`() {
        seedCache(cache, "current")
        seedCache(root.resolve(".cache.previous"), "stale")

        GraphCacheDirectory.withLock(cache) {}

        assertEquals("current", cache.resolve("marker.txt").readText())
        assertFalse(root.resolve(".cache.previous").exists())
    }

    @Test
    fun `export failure removes the stage and keeps the cache`() {
        seedCache(cache, "old")

        assertFailsWith<IllegalStateException> {
            GraphCacheDirectory.exportStaged(cache, storage) { error("step failed") }
        }

        assertEquals("old", cache.resolve("marker.txt").readText())
        assertEquals(setOf("cache"), names())
    }

    @Test
    fun `interrupted thread fails before publication`() {
        seedCache(cache, "old")

        Thread.currentThread().interrupt()
        assertFailsWith<InterruptedException> { GraphCacheDirectory.exportStaged(cache, storage) }
        Thread.interrupted()

        assertEquals("old", cache.resolve("marker.txt").readText())
        assertEquals(setOf("cache"), names())
    }

    @Test
    fun `interrupted thread fails while waiting for the lock`() {
        val held = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        val holder = thread {
            GraphCacheDirectory.withLock(cache) {
                held.countDown()
                release.await()
            }
        }
        held.await()
        var failure: Throwable? = null
        val waiter = thread { failure = runCatching { GraphCacheDirectory.withLock(cache) {} }.exceptionOrNull() }
        Thread.sleep(50)
        waiter.interrupt()
        waiter.join()
        release.countDown()
        holder.join()

        assertTrue(failure is InterruptedException)
    }

    @Test
    fun `two threads run one cache actions one at a time`() {
        val inside = AtomicInteger()
        val overlaps = AtomicInteger()
        val workers = List(2) {
            thread {
                repeat(20) {
                    GraphCacheDirectory.withLock(cache) {
                        if (inside.incrementAndGet() > 1) overlaps.incrementAndGet()
                        Thread.sleep(1)
                        inside.decrementAndGet()
                    }
                }
            }
        }
        workers.forEach { it.join() }

        assertEquals(0, overlaps.get())
    }
}
