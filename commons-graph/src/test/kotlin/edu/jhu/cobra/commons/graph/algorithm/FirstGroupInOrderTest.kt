/*
 * - `first key` takes priority over earlier records and ends iteration.
 * - `later key` skips absent keys with one projection per record.
 * - `no matching key` includes empty records.
 * - `empty order` selects nothing.
 * - `record order` retains duplicates and encounter order.
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class FirstGroupInOrderTest {
    @Test
    fun `first key`() {
        val order =
            sequence {
                yield(2)
                error("Past match")
            }.asIterable()
        assertEquals(listOf(2), firstGroupInOrder(listOf(1, 2), { it }, order))
    }

    @Test
    fun `later key`() {
        val projected = mutableListOf<Int>()
        val result = firstGroupInOrder(listOf(1, 2), { it.also(projected::add) }, listOf(3, 4, 1))
        assertEquals(listOf(1), result)
        assertEquals(listOf(1, 2), projected)
    }

    @Test
    fun `no matching key`() {
        assertEquals(emptyList(), firstGroupInOrder(listOf(1), { it }, listOf(2)))
        assertEquals(emptyList(), firstGroupInOrder(emptyList<Int>(), { it }, listOf(2)))
    }

    @Test
    fun `empty order`() {
        assertEquals(emptyList(), firstGroupInOrder(listOf(1), { it }, emptyList()))
    }

    @Test
    fun `record order`() {
        val records = listOf("ab", "b", "aa", "ab")
        assertEquals(listOf("ab", "aa", "ab"), firstGroupInOrder(records, { it.first() }, listOf('a')))
    }
}
