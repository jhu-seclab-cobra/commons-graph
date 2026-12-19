/**
 * Tests of the loop record, its node mapping and its positional codec.
 *
 * - `round trip keeps repeated entry values and several back edges in order` -- encode then decode gives an equal record
 *   and the positional form
 * - `an empty record round trips` -- no binding gives an empty list
 * - `mapNodes changes every node and keeps order, labels and repeated values` -- the transform reaches binding, path,
 *   entry values, sources and arrival values
 * - `a binding of the wrong size fails` -- an element with three fields raises IllegalStateException
 * - `an element that is no list fails` -- a text where a binding, an entry list or an arrival is expected
 * - `a field that is no text fails` -- a number where an ID or a label core is expected
 */
package edu.jhu.cobra.commons.graph.record

import edu.jhu.cobra.commons.graph.poset.Label
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.IntVal
import edu.jhu.cobra.commons.value.ListVal
import edu.jhu.cobra.commons.value.strVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class LoopRecordCodecTest {

    private val record = LoopRecord(
        listOf(
            LoopBinding(
                binding = "b1",
                path = "p1",
                entryValues = listOf("v1", "v2", "v1"),
                backEdges = listOf(
                    BackEdgeValue("s1", Label("outer"), "w1"),
                    BackEdgeValue("s2", Label("inner"), "w1"),
                ),
            ),
            LoopBinding("b2", "p2", listOf("v3"), emptyList()),
        )
    )

    private fun malformed(binding: IValue) =
        assertFailsWith<IllegalStateException> { LoopRecordCodec.decode(ListVal(listOf(binding))) }

    @Test
    fun `round trip keeps repeated entry values and several back edges in order`() {
        val stored = LoopRecordCodec.encode(record)
        assertEquals(
            ListVal(
                listOf(
                    ListVal(
                        listOf(
                            "b1".strVal,
                            "p1".strVal,
                            ListVal(listOf("v1".strVal, "v2".strVal, "v1".strVal)),
                            ListVal(
                                listOf(
                                    ListVal(listOf("s1".strVal, "outer".strVal, "w1".strVal)),
                                    ListVal(listOf("s2".strVal, "inner".strVal, "w1".strVal)),
                                )
                            ),
                        )
                    ),
                    ListVal(listOf("b2".strVal, "p2".strVal, ListVal(listOf("v3".strVal)), ListVal(emptyList()))),
                )
            ),
            stored,
        )
        assertEquals(record, LoopRecordCodec.decode(stored))
    }

    @Test
    fun `an empty record round trips`() {
        val empty = LoopRecord<String>(emptyList())
        assertEquals(ListVal(emptyList()), LoopRecordCodec.encode(empty))
        assertEquals(empty, LoopRecordCodec.decode(ListVal(emptyList())))
    }

    @Test
    fun `mapNodes changes every node and keeps order, labels and repeated values`() {
        val mapped = record.mapNodes { "<$it>" }
        val first = mapped.bindings.first()
        assertEquals("<b1>", first.binding)
        assertEquals("<p1>", first.path)
        assertEquals(listOf("<v1>", "<v2>", "<v1>"), first.entryValues)
        assertEquals(
            listOf(
                BackEdgeValue("<s1>", Label("outer"), "<w1>"),
                BackEdgeValue("<s2>", Label("inner"), "<w1>"),
            ),
            first.backEdges,
        )
        assertEquals(listOf("<b1>", "<b2>"), mapped.bindings.map { it.binding })
    }

    @Test
    fun `a binding of the wrong size fails`() {
        malformed(ListVal(listOf("b".strVal, "p".strVal, ListVal(emptyList()))))
    }

    @Test
    fun `an element that is no list fails`() {
        malformed("binding".strVal)
        malformed(ListVal(listOf("b".strVal, "p".strVal, "entries".strVal, ListVal(emptyList()))))
        malformed(ListVal(listOf("b".strVal, "p".strVal, ListVal(emptyList()), ListVal(listOf("arrival".strVal)))))
        malformed(
            ListVal(
                listOf(
                    "b".strVal,
                    "p".strVal,
                    ListVal(emptyList()),
                    ListVal(listOf(ListVal(listOf("s".strVal, "l".strVal)))),
                )
            )
        )
    }

    @Test
    fun `a field that is no text fails`() {
        malformed(ListVal(listOf(IntVal(1), "p".strVal, ListVal(emptyList()), ListVal(emptyList()))))
        malformed(ListVal(listOf("b".strVal, "p".strVal, ListVal(listOf(IntVal(1))), ListVal(emptyList()))))
        malformed(
            ListVal(
                listOf(
                    "b".strVal,
                    "p".strVal,
                    ListVal(emptyList()),
                    ListVal(listOf(ListVal(listOf("s".strVal, IntVal(1), "w".strVal)))),
                )
            )
        )
    }
}
