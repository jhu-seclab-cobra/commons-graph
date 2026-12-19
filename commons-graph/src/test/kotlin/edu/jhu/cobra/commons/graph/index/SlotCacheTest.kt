/*
 * Behavioral tests for the slot cache SlotCache.
 *
 * - `an identical list keeps the set without mapping` -- reference hit
 * - `an equal list keeps the set and the newest list reference` -- equality hit
 * - `a different list builds a new set in list order` -- miss and replacement
 * - `a null list clears the slot and answers the empty set` -- absent list
 */
package edu.jhu.cobra.commons.graph.index

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

internal class SlotCacheTest {
    private val mapped = mutableListOf<String>()
    private val cache =
        SlotCache<Int, String, String>(slots = 2, element = { text ->
            mapped += text
            text.uppercase()
        })

    @Test
    fun `an identical list keeps the set without mapping`() {
        val list = listOf("a", "b")
        val set = cache.of(1, 0, list)

        assertSame(set, cache.of(1, 0, list))
        assertEquals(listOf("a", "b"), mapped)
    }

    @Test
    fun `an equal list keeps the set and the newest list reference`() {
        val set = cache.of(1, 0, listOf("a", "b"))
        val newest = ArrayList(listOf("a", "b"))

        assertSame(set, cache.of(1, 0, newest))
        assertSame(set, cache.of(1, 0, newest))
        assertEquals(listOf("a", "b"), mapped)
    }

    @Test
    fun `a different list builds a new set in list order`() {
        val first = cache.of(1, 0, listOf("a", "b"))
        val other = cache.of(1, 0, listOf("c", "a"))
        val otherSlot = cache.of(1, 1, listOf("a", "b"))

        assertNotSame(first, other)
        assertEquals(listOf("C", "A"), other.toList())
        assertNotSame(first, otherSlot)
        assertEquals(listOf("A", "B"), first.toList())
        assertEquals(listOf("A", "B"), otherSlot.toList())
    }

    @Test
    fun `a null list clears the slot and answers the empty set`() {
        val list = listOf("a")
        val first = cache.of(1, 0, list)

        assertTrue(cache.of(1, 0, null).isEmpty())
        assertTrue(cache.of(2, 0, null).isEmpty())
        assertNotSame(first, cache.of(1, 0, list))
        assertEquals(listOf("a", "a"), mapped)
    }
}
