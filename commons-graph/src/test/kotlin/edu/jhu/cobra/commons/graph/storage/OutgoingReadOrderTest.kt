/**
 * The order and the suppliers of outgoing-edge reads across the end of an open buffer, a retirement and a held discard
 * (design-construction.md, Read scope):
 *
 * - `should keep outgoing read order and suppliers across discard and retirement` -- the stored edges come first,
 *   then the held and open additions in segment order without the deleted edge, and each supplied read names the
 *   buffers that still wrote one of its edges or the deletion.
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.storage.ReferenceEnumerationFixture.Companion.FIXED
import kotlin.test.Test
import kotlin.test.assertEquals

internal class OutgoingReadOrderTest {
    @Test
    fun `should keep outgoing read order and suppliers across discard and retirement`() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val references = ReferenceEnumerationFixture()
        val source = view.addNode()
        val target = view.addNode()
        val stored = view.addEdge(source, target, FIXED, emptyMap())
        val first = view.openBuffer(references)
        val firstEdge = view.addEdge(source, target, FIXED, emptyMap())
        first.hold()
        val second = view.openBuffer(references)
        val secondEdge = view.addEdge(source, target, FIXED, emptyMap())
        second.hold()
        val open = view.openBuffer()
        view.atomic { view.deleteEdge(stored) }
        val openEdge = view.addEdge(source, target, FIXED, emptyMap())

        assertReads(view, source, listOf(openEdge), listOf(firstEdge, secondEdge, openEdge), setOf(first, second, open))
        open.discard()
        assertReads(view, source, listOf(stored), listOf(stored, firstEdge, secondEdge), setOf(first, second))
        view.retire(listOf(second), emptyList())
        assertReads(view, source, listOf(stored), listOf(stored, firstEdge), setOf(first))
        first.discard()
        assertReads(view, source, listOf(stored), listOf(stored), emptySet())
    }

    private fun assertReads(
        view: InterpretationStorage,
        source: Int,
        plain: List<Int>,
        supplied: List<Int>,
        suppliers: Set<WriteBuffer>,
    ) {
        assertEquals(plain, view.getOutgoingEdges(source).toList())
        val read = view.supplied.outgoingEdges(source)
        assertEquals(supplied, read.value.toList())
        assertEquals(suppliers, read.suppliers)
    }
}
