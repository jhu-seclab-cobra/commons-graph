/*
 * Tests of the stack walk over members that hands out leaves (design-closures.md).
 *
 * - `members pushed in order are walked newest first` -- the order of the leaves follows the push order
 * - `members listed reversed are walked in the order a caller lists them` -- the caller chooses the order
 * - `a vertex reached by two paths is expanded once` -- one members call per distinct key
 * - `a membership cycle ends and a vertex with no members is a leaf` -- also a root with no members
 * - `two leaves with one identity both reach the leaf function` -- the caller keeps its own identity set
 * - `a step to another vertex is walked like a member` -- a single listed vertex
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class MemberLeavesTest {
    // Vertices are ints; 1 has members 2, 3 and 4, and an unlisted vertex is a leaf.
    private val members = mapOf(1 to listOf(2, 3, 4))

    private fun leaves(
        roots: List<Int>,
        graph: Map<Int, List<Int>> = members,
        reversed: Boolean = false,
        expanded: MutableList<Int> = mutableListOf(),
    ): List<Int> {
        val found = mutableListOf<Int>()
        forEachMemberLeaf(
            roots,
            { it },
            { vertex ->
                expanded += vertex
                graph[vertex].orEmpty().let { if (reversed) it.asReversed() else it }
            },
            { found += it },
        )
        return found
    }

    @Test
    fun `members pushed in order are walked newest first`() {
        assertEquals(listOf(4, 3, 2), leaves(listOf(1)))
    }

    @Test
    fun `members listed reversed are walked in the order a caller lists them`() {
        assertEquals(listOf(2, 3, 4), leaves(listOf(1), reversed = true))
    }

    @Test
    fun `a vertex reached by two paths is expanded once`() {
        val expanded = mutableListOf<Int>()

        val found = leaves(listOf(1), mapOf(1 to listOf(2, 3), 2 to listOf(4), 3 to listOf(4)), expanded = expanded)

        assertEquals(listOf(4), found)
        assertEquals(listOf(1, 3, 4, 2), expanded)
    }

    @Test
    fun `a membership cycle ends and a vertex with no members is a leaf`() {
        assertEquals(listOf(9), leaves(listOf(1, 9), mapOf(1 to listOf(2), 2 to listOf(1))))
        assertEquals(listOf(5), leaves(listOf(5), emptyMap()))
    }

    @Test
    fun `two leaves with one identity both reach the leaf function`() {
        val identities = HashSet<Int>()
        val kept = mutableListOf<Int>()
        val handed = mutableListOf<Int>()

        forEachMemberLeaf(listOf(1), { it }, { members[it].orEmpty() }) {
            handed += it
            if (identities.add(it % 2)) kept += it
        }

        assertEquals(listOf(4, 3, 2), handed)
        assertEquals(listOf(4, 3), kept)
    }

    @Test
    fun `a step to another vertex is walked like a member`() {
        val found = mutableListOf<Int>()

        forEachMemberLeaf(listOf(7), { it }, { if (it == 7) listOf(8) else emptyList() }) { found += it }

        assertEquals(listOf(8), found)
    }
}
