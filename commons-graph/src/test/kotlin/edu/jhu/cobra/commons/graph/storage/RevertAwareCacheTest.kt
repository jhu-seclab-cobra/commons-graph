package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import kotlin.test.Test
import kotlin.test.assertEquals

/*
 * Black-box tests for RevertAwareCache (design-storage-revert-cache.md; spec-storage-revert-cache.md).
 *
 * - `reads before completion load every time and keep nothing` -- bypass
 * - `first read after completion loads and a later read hits` -- miss loads, hit calls no loader
 * - `restart drops the kept results and the completion mark` -- new run
 * - `a revert of the storage drops the kept results and the completion mark` -- revert listener
 * - `a storage that cannot revert keeps nothing` -- no subscription, no keeping
 */
internal class RevertAwareCacheTest {
    private val loaded = mutableListOf<String>()

    private fun cache(storage: Any?) = RevertAwareCache<String, Int>(storage) { key ->
        loaded += key
        key.length
    }

    @Test
    fun `reads before completion load every time and keep nothing`() {
        val cache = cache(LayeredStorageImpl())

        assertEquals(2, cache["ab"])
        assertEquals(2, cache["ab"])

        assertEquals(listOf("ab", "ab"), loaded)
    }

    @Test
    fun `first read after completion loads and a later read hits`() {
        val cache = cache(LayeredStorageImpl())
        cache.complete()

        assertEquals(2, cache["ab"])
        assertEquals(2, cache["ab"])
        assertEquals(3, cache["abc"])

        assertEquals(listOf("ab", "abc"), loaded)
    }

    @Test
    fun `restart drops the kept results and the completion mark`() {
        val cache = cache(LayeredStorageImpl())
        cache.complete()
        cache["ab"]

        cache.restart()
        cache["ab"]
        cache["ab"]
        assertEquals(listOf("ab", "ab", "ab"), loaded)

        cache.complete()
        cache["ab"]
        cache["ab"]
        assertEquals(listOf("ab", "ab", "ab", "ab"), loaded)
    }

    @Test
    fun `a revert of the storage drops the kept results and the completion mark`() {
        val storage = LayeredStorageImpl()
        val cache = cache(storage)
        cache.complete()
        cache["ab"]

        storage.atomic { storage.clearActiveLayer() }
        cache["ab"]
        cache["ab"]

        assertEquals(listOf("ab", "ab", "ab"), loaded)
    }

    @Test
    fun `a storage that cannot revert keeps nothing`() {
        val cache = cache(NativeStorageImpl())
        cache.complete()

        cache["ab"]
        cache["ab"]

        assertEquals(listOf("ab", "ab"), loaded)
    }
}
