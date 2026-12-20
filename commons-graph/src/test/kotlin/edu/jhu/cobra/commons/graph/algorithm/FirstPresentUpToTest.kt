/*
 * - `start present` needs no parent.
 * - `later result` reads through the stop in order.
 * - `stop without result` never requests its parent.
 * - `missing parent` ends the search before the stop.
 * - `excluded start` begins reading at the parent.
 * - `start at stop` respects inclusion without advancing.
 * - `empty collection` ends the search.
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

internal class FirstPresentUpToTest {
    @Test
    fun `start present`() {
        assertEquals(1, firstPresentUpTo(1, { error("Unexpected parent") }, stop = 3) { it })
    }

    @Test
    fun `later result`() {
        val visits = mutableListOf<Int>()
        val result =
            firstPresentUpTo(1, parent = { visits.add(-it); it + 1 }, stop = 3) { level ->
                visits.add(level)
                level.takeIf { it == 3 }
            }

        assertEquals(3, result)
        assertEquals(listOf(1, -1, 2, -2, 3), visits)
    }

    @Test
    fun `stop without result`() {
        val reads = mutableListOf<Int>()
        val result =
            firstPresentUpTo<Int, String>(1, parent = { if (it == 1) 2 else error("Past stop") }, stop = 2) {
                reads.add(it)
                null
            }
        assertNull(result)
        assertEquals(listOf(1, 2), reads)
    }

    @Test
    fun `missing parent`() {
        assertNull(firstPresentUpTo<Int, String>(1, { null }, stop = 3) { null })
    }

    @Test
    fun `excluded start`() {
        assertEquals(2, firstPresentUpTo(1, { it + 1 }, stop = 3, includeStart = false) { it })
    }

    @Test
    fun `start at stop`() {
        val parent: (Int) -> Int? = { error("Past stop") }
        assertEquals(1, firstPresentUpTo(1, parent, stop = 1) { it })
        assertNull(firstPresentUpTo<Int, Int>(1, parent, stop = 1, includeStart = false) { error("Read start") })
    }

    @Test
    fun `empty collection`() {
        val result = firstPresentUpTo(1, { error("Past hit") }, stop = 2) { emptyList<Int>() }
        assertEquals(emptyList(), result)
    }
}
