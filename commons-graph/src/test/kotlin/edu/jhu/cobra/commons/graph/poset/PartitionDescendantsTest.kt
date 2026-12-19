/*
 * Tests of partitionDescendants (design-label-partition-descendants.md).
 *
 * - `strict descendants in the same partition are returned in item order`
 * - `the start label is excluded without reading ancestors`
 * - `a label in another partition is excluded without reading ancestors`
 * - `an unrelated label in the same partition is excluded`
 */
package edu.jhu.cobra.commons.graph.poset

import edu.jhu.cobra.commons.graph.storage.NativeStorageImpl
import kotlin.test.Test
import kotlin.test.assertEquals

internal class PartitionDescendantsTest {
    private data class Item(
        val id: String,
        val label: Label,
    )

    private val start = Label("start")
    private val childA = Label("childA")
    private val childB = Label("childB")
    private val sibling = Label("sibling")
    private val other = Label("other")

    private val poset =
        PosetDftImpl(NativeStorageImpl()).apply {
            setParents(childA, mapOf("up" to start))
            setParents(childB, mapOf("up" to childA))
            setParents(other, mapOf("up" to start))
        }

    private fun partitionOf(label: Label): String = if (label == other) "other" else "same"

    @Test
    fun `strict descendants in the same partition are returned in item order`() {
        val items = sequenceOf(Item("first", childB), Item("second", childA))

        val result =
            partitionDescendants(
                items,
                start,
                labelOf = { it.label },
                partitionOf = ::partitionOf,
                ancestors = poset::getAncestors,
            )

        assertEquals(listOf("first", "second"), result.map { it.id })
    }

    @Test
    fun `the start label is excluded without reading ancestors`() {
        var ancestorCalls = 0
        var partitionCalls = 0

        val result =
            partitionDescendants(
                sequenceOf(Item("self", start)),
                start,
                labelOf = { it.label },
                partitionOf = { label ->
                    partitionCalls++
                    partitionOf(label)
                },
                ancestors = { label ->
                    ancestorCalls++
                    poset.getAncestors(label)
                },
            )

        assertEquals(emptyList(), result)
        assertEquals(1, partitionCalls)
        assertEquals(0, ancestorCalls)
    }

    @Test
    fun `a label in another partition is excluded without reading ancestors`() {
        var ancestorCalls = 0

        val result =
            partitionDescendants(
                sequenceOf(Item("other", other)),
                start,
                labelOf = { it.label },
                partitionOf = ::partitionOf,
                ancestors = { label ->
                    ancestorCalls++
                    poset.getAncestors(label)
                },
            )

        assertEquals(emptyList(), result)
        assertEquals(0, ancestorCalls)
    }

    @Test
    fun `an unrelated label in the same partition is excluded`() {
        var ancestorCalls = 0

        val result =
            partitionDescendants(
                sequenceOf(Item("sibling", sibling)),
                start,
                labelOf = { it.label },
                partitionOf = ::partitionOf,
                ancestors = { label ->
                    ancestorCalls++
                    poset.getAncestors(label)
                },
            )

        assertEquals(emptyList(), result)
        assertEquals(1, ancestorCalls)
    }
}
