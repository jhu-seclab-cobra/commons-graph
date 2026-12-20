/*
 * - `a matching start skips its parent` checks immediate success.
 * - `the nearest match stops the search` checks the order of tests and reads.
 * - `exhaustion calls the alternative once` checks the result after multiple rejections.
 * - `a lone rejected element has no successor` checks the first null parent.
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class FirstAncestorTest {
    @Test
    fun `a matching start skips its parent`() {
        val found = firstAncestorOr(1, parentOf = { error("Unexpected read") }, matches = { true }) {
            error("Unexpected alternative")
        }
        assertEquals(1, found)
    }

    @Test
    fun `the nearest match stops the search`() {
        val calls = mutableListOf<String>()
        val found = firstAncestorOr(
            start = 3,
            parentOf = { key ->
                calls += "parent $key"
                key - 1
            },
            matches = { key ->
                calls += "test $key"
                key <= 2
            },
        ) { error("Unexpected alternative") }
        assertEquals(2, found)
        assertEquals(listOf("test 3", "parent 3", "test 2"), calls)
    }

    @Test
    fun `exhaustion calls the alternative once`() {
        val parents = mapOf(2 to 1)
        val tested = mutableListOf<Int>()
        var alternatives = 0
        val found = firstAncestorOr(2, parents::get, matches = { tested += it; false }) { ++alternatives }
        assertEquals(listOf(2, 1), tested)
        assertEquals(1, alternatives)
        assertEquals(1, found)
    }

    @Test
    fun `a lone rejected element has no successor`() {
        val reads = mutableListOf<Int>()
        val found = firstAncestorOr(1, parentOf = { reads += it; null }, matches = { false }) { 0 }
        assertEquals(listOf(1), reads)
        assertEquals(0, found)
    }
}
