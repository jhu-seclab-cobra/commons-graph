/*
 * Tests of the metadata counters and their law (design-metadata-counters.md).
 *
 * - `the root counter and a scope counter number from 1 and store an IntVal` -- entry names and stored forms
 * - `a counter opens from the stored value` -- root at construction, scope at its first use
 * - `closing the saved counts restores every changed counter to its first count` -- several changes, a kept counter
 * - `counts cannot be saved twice before the close` -- second save fails, a save after the close works
 * - `the law keeps the larger of the stored count and the written counts` -- writer above and below
 * - `the law refuses a value that is not an integer` -- stored and written
 * - `the law keeps the stored count when no writer has an after image` -- deletion lowers nothing
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.PropertyChange
import edu.jhu.cobra.commons.graph.WriterChange
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.intVal
import edu.jhu.cobra.commons.value.strVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

internal class MetadataCountersTest {
    private val storage = NativeStorageImpl()

    private fun counters() = MetadataCounters(storage, "root") { root, scope -> "$root:$scope" }

    private fun merge(
        base: IValue?,
        vararg written: IValue?,
    ) = MetadataCounters.LARGEST_COUNT.merge(base, written.map<IValue?, PropertyChange> { WriterChange(null, it) })

    @Test
    fun `the root counter and a scope counter number from 1 and store an IntVal`() {
        val counters = counters()
        assertEquals(listOf(1L, 2L), listOf(counters.next(), counters.next()))
        assertEquals(1L, counters.next("a"))
        assertEquals(2L.intVal, storage.getMeta("root"))
        assertEquals(1L.intVal, storage.getMeta("root:a"))
    }

    @Test
    fun `a counter opens from the stored value`() {
        storage.setMeta("root", 7.intVal)
        storage.setMeta("root:b", 5.intVal)
        val counters = counters()
        assertEquals(8L, counters.next())
        assertEquals(6L, counters.next("b"))
    }

    @Test
    fun `closing the saved counts restores every changed counter to its first count`() {
        val counters = counters()
        counters.next()
        counters.next("a")
        counters.saveCounts().use {
            counters.next()
            counters.next()
            counters.next("a")
            counters.next("c")
        }
        assertEquals(2L, counters.next())
        assertEquals(2L, counters.next("a"))
        assertEquals(1L, counters.next("c"))
    }

    @Test
    fun `counts cannot be saved twice before the close`() {
        val counters = counters()
        val saved = counters.saveCounts()
        assertFailsWith<IllegalStateException> { counters.saveCounts() }
        saved.close()
        counters.saveCounts().close()
    }

    @Test
    fun `the law keeps the larger of the stored count and the written counts`() {
        assertEquals(9.intVal, merge(5.intVal, 9.intVal, 7.intVal))
        assertEquals(5.intVal, merge(5.intVal, 3.intVal))
        assertEquals(4.intVal, merge(null, 4.intVal))
    }

    @Test
    fun `the law refuses a value that is not an integer`() {
        assertFailsWith<IllegalArgumentException> { merge("x".strVal, 1.intVal) }
        assertFailsWith<IllegalArgumentException> { merge(1.intVal, "x".strVal) }
    }

    @Test
    fun `the law keeps the stored count when no writer has an after image`() {
        assertEquals(5.intVal, merge(5.intVal, null))
        assertNull(merge(null, null))
    }
}
