/*
 * Tests of the member expansion and the member edge search through transparent members (design-transparent-joins.md).
 *
 * - `a transparent member is replaced once and a nested one is kept` -- distinct keys, one read per transparent member
 * - `without a transparent member the first read is returned as it is` -- repeats stay, one test per member
 * - `the edge to a member of the node is found before an edge through a transparent member` -- no second read
 * - `the first transparent member that holds the source gives the edge` -- its key builds the edge identity
 * - `no edge is found for an unknown source` -- one read per transparent member
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

internal class TransparentMembersTest {
    // Keys are strings; a key starting with `T` is transparent. Each member carries the number of its edge.
    private val graph =
        mapOf(
            "n" to listOf("a" to 1, "T1" to 2, "b" to 3),
            "T1" to listOf("c" to 4, "T2" to 5, "a" to 6),
            "T2" to listOf("d" to 7),
        )
    private val read = mutableListOf<String>()
    private val tested = mutableListOf<String>()

    private fun members(key: String): List<Pair<String, Int>> {
        read += key
        return graph[key].orEmpty()
    }

    private fun transparent(key: String): Boolean {
        tested += key
        return key.startsWith("T")
    }

    @Test
    fun `a transparent member is replaced once and a nested one is kept`() {
        assertEquals(listOf("a", "c", "T2", "b"), expandTransparentMembers("n", ::members, ::transparent))
        assertEquals(listOf("n", "T1"), read)
        assertEquals(listOf("a", "T1", "b"), tested)
    }

    @Test
    fun `without a transparent member the first read is returned as it is`() {
        val repeated = mapOf("n" to listOf("a" to 1, "b" to 2, "a" to 3))

        val result = expandTransparentMembers("n", { repeated.getValue(it) }, ::transparent)

        assertEquals(listOf("a", "b", "a"), result)
        assertEquals(listOf("a", "b", "a"), tested)
    }

    @Test
    fun `the edge to a member of the node is found before an edge through a transparent member`() {
        val edge = memberEdgeTo("n", "a", ::members, ::transparent) { holder, member -> "$holder>$member" }

        assertEquals("n>a" to 1, edge)
        assertEquals(listOf("n"), read)
        assertEquals(emptyList(), tested)
    }

    @Test
    fun `the first transparent member that holds the source gives the edge`() {
        val both = graph + ("n" to listOf("T0" to 0, "T1" to 2, "T3" to 8)) + ("T0" to listOf("x" to 9))

        val edge = memberEdgeTo("n", "c", { both[it].orEmpty() }, ::transparent) { holder, member -> "$holder>$member" }

        assertEquals("T1>c" to 4, edge)
        assertEquals(listOf("T0", "T1"), tested)
    }

    @Test
    fun `no edge is found for an unknown source`() {
        assertNull(memberEdgeTo("n", "z", ::members, ::transparent) { holder, member -> "$holder>$member" })
        assertEquals(listOf("n", "T1"), read)
    }
}
