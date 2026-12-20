/*
 * Searching parent and child pairs.
 * - `the first match stops the search` checks the immediate parent and early exit.
 * - `a later match uses its immediate child` checks argument order and callback counts.
 * - `a boundary excludes itself and higher matches` checks boundary precedence.
 * - `a missing parent ends the search` checks that neither test sees a missing parent.
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

internal class MatchingAncestorTest {
    @Test
    fun `the first match stops the search`() {
        val parents = mapOf("leaf" to "branch", "branch" to "root")
        val result = firstMatchingAncestor("leaf", parents::get, boundary = { false }) { _, _ -> true }
        assertEquals("branch", result)
    }

    @Test
    fun `a later match uses its immediate child`() {
        val events = mutableListOf<String>()
        val result = firstMatchingAncestor(
            start = 1,
            parent = { child ->
                events += "parent $child"
                if (child < 4) child + 1 else null
            },
            boundary = { parent ->
                events += "boundary $parent"
                parent == 4
            },
        ) { parent, child ->
            events += "pair $parent $child"
            parent == 3 && child == 2
        }
        assertEquals(3, result)
        assertEquals(listOf("parent 1", "boundary 2", "pair 2 1", "parent 2", "boundary 3", "pair 3 2"), events)
    }

    @Test
    fun `a boundary excludes itself and higher matches`() {
        val parents = mapOf(1 to 2, 2 to 3, 3 to 4)
        val tested = mutableListOf<Int>()
        val result = firstMatchingAncestor(1, parents::get, boundary = { it == 3 }) { parent, _ ->
            tested += parent
            parent >= 3
        }
        assertNull(result)
        assertEquals(listOf(2), tested)
    }

    @Test
    fun `a missing parent ends the search`() {
        val result = firstMatchingAncestor(
            start = 1,
            parent = { null },
            boundary = { error("Missing parent") },
        ) { _, _ -> error("Missing pair") }
        assertNull(result)
    }
}
