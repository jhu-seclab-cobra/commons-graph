/*
 * Behavioral tests for the keyed index KeyedIndex.
 *
 * - `a stored value the held entry follows returns that entry without decoding` -- hit
 * - `a stored value no held entry follows decodes once and replaces the entry` -- miss and replacement
 * - `keys hold separate entries` -- one entry per key
 */
package edu.jhu.cobra.commons.graph.index

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame

internal class KeyedIndexTest {
    private class Entry(
        val stored: Any?,
    )

    private val decoded = mutableListOf<Any?>()
    private val index =
        KeyedIndex<Int, Entry, Any?>(
            decode = { stored ->
                decoded += stored
                Entry(stored)
            },
            follows = { entry, stored -> entry.stored === stored },
        )

    @Test
    fun `a stored value the held entry follows returns that entry without decoding`() {
        val stored = Any()
        val first = index.of(1, stored)

        assertSame(first, index.of(1, stored))
        assertEquals(1, decoded.size)
    }

    @Test
    fun `a stored value no held entry follows decodes once and replaces the entry`() {
        val first = index.of(1, Any())
        val other = Any()

        val second = index.of(1, other)

        assertNotSame(first, second)
        assertSame(second, index.of(1, other))
        assertEquals(2, decoded.size)
        assertSame(other, decoded.last())
    }

    @Test
    fun `keys hold separate entries`() {
        val stored = Any()
        val one = index.of(1, stored)
        val two = index.of(2, stored)

        assertNotSame(one, two)
        assertSame(one, index.of(1, stored))
        assertSame(two, index.of(2, stored))
        assertEquals(2, decoded.size)
    }
}
