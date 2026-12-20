/*
 * Visibility in forEachVisibleEntry.
 * - `only earlier vertices block entries` checks initial blocks, equal local keys and inherited blocks.
 * - `always visible entries bypass blocks and add none` skips their key projection.
 * - `the first path decides visibility` checks breadth-first order and a shared vertex on a cycle.
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class VisibleEntriesTest {
    @Test
    fun `only earlier vertices block entries`() {
        val found = mutableListOf<String>()
        forEachVisibleEntry(
            starts = listOf(0 to setOf('a')),
            entries = { if (it == 0) listOf("a", "b1", "b2") else listOf("a", "b3", "c") },
            keyOf = { it.first() },
            alwaysVisible = { false },
            predecessors = { if (it == 0) sequenceOf(1) else emptySequence() },
        ) { _, entry -> found += entry }

        assertEquals(listOf("b1", "b2", "c"), found)
    }

    @Test
    fun `always visible entries bypass blocks and add none`() {
        val found = mutableListOf<String>()
        forEachVisibleEntry(
            starts = listOf(0 to setOf('a')),
            entries = { if (it == 0) listOf("a*", "b*") else listOf("a", "b") },
            keyOf = { it.single() },
            alwaysVisible = { it.endsWith('*') },
            predecessors = { if (it == 0) sequenceOf(1) else emptySequence() },
        ) { _, entry -> found += entry }

        assertEquals(listOf("a*", "b*", "b"), found)
    }

    @Test
    fun `the first path decides visibility`() {
        val found = mutableListOf<String>()
        val graph = mapOf(1 to listOf(3), 2 to listOf(3), 3 to listOf(1))
        forEachVisibleEntry(
            starts = listOf(1 to emptySet<String>(), 2 to emptySet()),
            entries = { if (it == 3) listOf("1", "2") else listOf(it.toString()) },
            keyOf = { it },
            alwaysVisible = { false },
            predecessors = { graph.getValue(it).asSequence() },
        ) { vertex, entry -> found += "$vertex-$entry" }

        assertEquals(listOf("1-1", "2-2", "3-2"), found)
    }
}
