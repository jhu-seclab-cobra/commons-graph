/*
 * Distinct source selection.
 * - `first occurrences keep their order and exclude the target` checks which representative is used.
 * - `a skipped key can reach the next target` checks the lifetime of the shared set.
 * - `the first link precedes the next read` checks lazy iteration.
 * - `each source costs one key lookup` checks work on repeated keys.
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class DistinctLinksTest {
    @Test
    fun `first occurrences keep their order and exclude the target`() {
        val links = mutableListOf<String>()
        linkDistinct(listOf("b1", "a1", "b2", "c1"), String::first, skip = 'a') { links += it }
        assertEquals(listOf("b1", "c1"), links)
    }

    @Test
    fun `a skipped key can reach the next target`() {
        val seen = hashSetOf<String>()
        val links = mutableListOf<String>()
        linkDistinct(listOf("a", "b"), { it }, skip = "a", seen = seen) { links += it }
        linkDistinct(listOf("a", "b"), { it }, skip = "c", seen = seen) { links += it }
        assertEquals(listOf("b", "a"), links)
    }

    @Test
    fun `the first link precedes the next read`() {
        val links = mutableListOf<String>()
        val sources = sequence {
            yield("a")
            assertEquals(listOf("a"), links)
            yield("b")
        }
        linkDistinct(sources.asIterable(), { it }, skip = "c") { links += it }
        assertEquals(listOf("a", "b"), links)
    }

    @Test
    fun `each source costs one key lookup`() {
        val sources = List(100_000) { it % 1_000 }
        var calls = 0
        var links = 0
        linkDistinct(sources, { key ->
            calls++
            key
        }, skip = -1) { links++ }
        assertEquals(sources.size, calls)
        assertEquals(1_000, links)
    }
}
