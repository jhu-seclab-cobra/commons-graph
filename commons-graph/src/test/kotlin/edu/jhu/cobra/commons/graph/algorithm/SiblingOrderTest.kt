/*
 * Sibling order tests
 * - `a start without a parent has an empty path`
 * - `three edges are read once and returned from the top`
 * - `a missing source keeps the edge and stops parent reads`
 * - `different first keys stop comparison immediately`
 * - `a shared key prefix leads to the first different pair`
 * - `a prefix has no divergence`
 * - `equal lists have no divergence`
 * - `an empty list needs no key reads`
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

internal class SiblingOrderTest {
    @Test
    fun `a start without a parent has an empty path`() {
        assertEquals(emptyList(), pathFromTop<Int, Int>(0, { null }) { error("No edge") })
    }

    @Test
    fun `three edges are read once and returned from the top`() {
        val nodes = mutableListOf<Int>()
        val edges = mutableListOf<Int>()
        val path = pathFromTop(3, { node -> node.also(nodes::add).takeIf { it > 0 } }) { edge ->
            edges.add(edge)
            edge - 1
        }

        assertEquals(listOf(1, 2, 3), path)
        assertEquals(listOf(3, 2, 1, 0), nodes)
        assertEquals(listOf(3, 2, 1), edges)
    }

    @Test
    fun `a missing source keeps the edge and stops parent reads`() {
        val nodes = mutableListOf<Int>()
        val path = pathFromTop(1, { it.also(nodes::add) }) { null }

        assertEquals(listOf(1), path)
        assertEquals(listOf(1), nodes)
    }

    @Test
    fun `different first keys stop comparison immediately`() {
        val reads = mutableListOf<Int>()
        val pair = firstDivergence(listOf(1, 3), listOf(2, 4)) { it.also(reads::add) }

        assertEquals(1 to 2, pair)
        assertEquals(listOf(1, 2), reads)
    }

    @Test
    fun `a shared key prefix leads to the first different pair`() {
        val pair = firstDivergence(listOf("a", "bb"), listOf("b", "ccc"), String::length)

        assertEquals("bb" to "ccc", pair)
    }

    @Test
    fun `a prefix has no divergence`() {
        assertNull(firstDivergence(listOf(1, 2), listOf(1)) { it })
    }

    @Test
    fun `equal lists have no divergence`() {
        assertNull(firstDivergence(listOf(1), listOf(1)) { it })
    }

    @Test
    fun `an empty list needs no key reads`() {
        assertNull(firstDivergence(emptyList(), listOf(1)) { error("No shared position") })
    }
}
