/**
 * - `references follow field order and omit a null label` checks repeated values and distinct source mappings.
 * - `references propagate the mapper failure` checks exception identity.
 * - `back edges replace previous values in arrival order` checks matching, exclusion and binding order.
 */
package edu.jhu.cobra.commons.graph.record

import edu.jhu.cobra.commons.graph.poset.Label
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

internal class LoopRecordOperationsTest {
    private val outer = BackEdgeValue(source = "s1", label = Label("outer"), value = "w1")
    private val inner = BackEdgeValue(source = "s2", label = Label("inner"), value = "w1")
    private val first = LoopBinding(
        binding = "b1",
        path = "p1",
        entryValues = listOf("v1", "v2", "v1"),
        backEdges = listOf(outer, inner),
    )
    private val second = LoopBinding(binding = "b2", path = "p2", entryValues = listOf("v3"), backEdges = emptyList())

    @Test
    fun `references follow field order and omit a null label`() {
        val nodes = listOf("b1", "p1", "v1", "v2", "w1", "b2", "p2", "v3")
        val ids = LoopRecord(listOf(first, second)).references(
            node = nodes::indexOf,
            label = { if (it == outer.label) 10 else null },
            source = { if (it == "s1") 11 else 12 },
        )
        assertEquals(listOf(0, 1, 2, 3, 2, 11, 10, 4, 12, 4, 5, 6, 7), ids)
    }

    @Test
    fun `references propagate the mapper failure`() {
        val failure = IllegalStateException("Missing label")
        val thrown = assertFailsWith<IllegalStateException> {
            LoopRecord(listOf(first)).references(node = { 1 }, label = { throw failure }, source = { 2 })
        }
        assertSame(failure, thrown)
    }

    @Test
    fun `back edges replace previous values in arrival order`() {
        val third = first.copy(binding = "b3", path = "p3")
        val arrivals = listOf(
            "b2" to inner,
            "b1" to inner,
            "unknown" to outer,
            "b2" to outer.copy(value = second.path),
            "b2" to outer,
        )
        val result = listOf(first, second, third).withBackEdges(arrivals) { binding, edge ->
            edge.value == binding.path
        }
        assertEquals(
            listOf(
                first.copy(backEdges = listOf(inner)),
                second.copy(backEdges = listOf(inner, outer)),
                third.copy(backEdges = emptyList()),
            ),
            result,
        )
    }
}
