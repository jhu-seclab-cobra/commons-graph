/*
 * - `ID enumeration skips empty held projections`: fixed node and edge IDs take the same segment visits.
 * - `ID enumeration follows open and held visibility`: discard restores the base edge and publication exposes
 *   the held edge while preserving its logical ID.
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.Test
import kotlin.test.assertEquals

internal class OverlayEntityIdsTest {
    @Test
    fun `ID enumeration skips empty held projections`() {
        listOf(0, 32, 256).forEach { verifyIDEnumerationSkipsEmptyHeldProjections(it) }
    }

    private fun verifyIDEnumerationSkipsEmptyHeldProjections(size: Int) {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val a = view.addNode()
        val b = view.addNode()
        val e = view.addEdge(a, b, "stored")
        holdMetadata(view, size)
        view.openBuffer()
        val c = view.addNode()
        val f = view.addEdge(b, c, "open")

        val nodeVisits = countVisits(view) { assertEquals(setOf(a, b, c), view.nodeIDs) }
        val edgeVisits = countVisits(view) { assertEquals(setOf(e, f), view.edgeIDs) }

        println("empty projections=$size node visits=$nodeVisits edge visits=$edgeVisits")
        assertEquals(1, nodeVisits)
        assertEquals(1, edgeVisits)
    }

    @Test
    fun `ID enumeration follows open and held visibility`() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val a = view.addNode()
        val b = view.addNode()
        val e = view.addEdge(a, b, "stored")
        val held = view.openBuffer(ReferenceEnumerationFixture())
        val c = view.addNode()
        val h = view.addEdge(a, c, "held")
        held.hold()
        val open = view.openBuffer()
        view.atomic { view.deleteEdge(e) }
        val f = view.addEdge(b, a, "open")
        val nodes = setOf(a, b, c)

        assertIds(view, nodes, setOf(f))
        open.discard()
        assertIds(view, nodes, setOf(e))
        view.publish(listOf(held))
        assertIds(view, nodes, setOf(e, h))
    }

    private fun holdMetadata(
        view: InterpretationStorage,
        size: Int,
    ) {
        val references = ReferenceEnumerationFixture()
        repeat(size) { index ->
            val held = view.openBuffer(references)
            view.setMeta("unrelated$index", StrVal("value"))
            held.hold()
        }
    }

    private fun countVisits(
        view: InterpretationStorage,
        read: () -> Unit,
    ): Int {
        var visits = 0
        view.segmentReadForTest = { visits++ }
        try {
            read()
        } finally {
            view.segmentReadForTest = null
        }
        return visits
    }

    private fun assertIds(
        view: InterpretationStorage,
        nodes: Set<Int>,
        edges: Set<Int>,
    ) {
        assertEquals(nodes, view.nodeIDs)
        assertEquals(edges, view.edgeIDs)
    }
}
