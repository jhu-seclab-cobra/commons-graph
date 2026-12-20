package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

/*
 * Behavioral tests for the ambiguous groups of items.
 *
 * - `a group of two or more is kept and a singleton group is not` -- group size
 * - `an ineligible item and an item with no key join no group` -- eligibility and the null key
 * - `one rejected item drops its whole group` -- acceptance
 * - `the acceptance test runs only for groups of two or more, up to the first rejection` -- order and counts
 */
internal class AmbiguousGroupsTest {
    @Test
    fun `a group of two or more is kept and a singleton group is not`() {
        val items = listOf("a1", "a2", "b1")

        assertEquals(setOf("a1", "a2"), items.ambiguousGroupMembers({ true }, { it.take(1) }))
    }

    @Test
    fun `an ineligible item and an item with no key join no group`() {
        val items = listOf("a1", "a2", "x3", "x4", "n5", "n6")

        val keyOf = { item: String -> if (item.startsWith("n")) null else item.take(1) }

        assertEquals(setOf("a1", "a2"), items.ambiguousGroupMembers({ !it.startsWith("x") }, keyOf))
    }

    @Test
    fun `one rejected item drops its whole group`() {
        val items = listOf("a1", "a2", "b1", "b2")

        assertEquals(setOf("a1", "a2"), items.ambiguousGroupMembers({ true }, { it.take(1) }, { it != "b2" }))
    }

    @Test
    fun `the acceptance test runs only for groups of two or more, up to the first rejection`() {
        val tested = ArrayList<String>()
        val items = listOf("s1", "a1", "a2", "a3", "b1", "b2")

        items.ambiguousGroupMembers({ true }, { it.take(1) }) {
            tested += it
            it != "a2"
        }

        assertEquals(listOf("a1", "a2", "b1", "b2"), tested)
    }
}
