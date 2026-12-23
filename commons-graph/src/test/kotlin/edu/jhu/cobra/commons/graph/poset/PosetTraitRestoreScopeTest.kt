/**
 * - `should read a retired held edge only during resolution` checks the scope inside a retirement notice.
 * - `should record a carrier without an interpretation view` checks restoration on plain storage.
 */
package edu.jhu.cobra.commons.graph.poset

import edu.jhu.cobra.commons.graph.EntityNotExistException
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.storage.InterpretationStorage
import edu.jhu.cobra.commons.graph.storage.ReferenceEnumerationFixture
import edu.jhu.cobra.commons.graph.storage.ReferenceEnumerationFixture.Companion.FIXED
import edu.jhu.cobra.commons.graph.storage.createGraphStorage
import edu.jhu.cobra.commons.graph.storage.graphWriteMerge
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class PosetTraitRestoreScopeTest {
    @Test
    fun `should read a retired held edge only during resolution`() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val graph = TestGraph(view)
        graph.getLabeledEdges(Label("held")).toList()
        val source = view.addNode()
        val target = view.addNode()
        val buffer = view.openBuffer(ReferenceEnumerationFixture())
        val edge = view.addEdge(source, target, FIXED)
        buffer.hold()
        val sources = mutableListOf<Int>()
        view.addRevertListener {
            graph.restoreLabelIndex(setOf(edge)) { id ->
                sources += view.getEdgeStructure(id).src
                null
            }
            assertFailsWith<EntityNotExistException> { view.getEdgeStructure(edge) }
        }

        view.retire(listOf(buffer), listOf(source))

        assertEquals(listOf(source), sources)
    }

    @Test
    fun `should record a carrier without an interpretation view`() {
        val graph = TestGraph()
        graph.addNode("a")
        graph.addNode("b")
        val edge = graph.addEdge("a", "b", "rel")
        val label = Label("later")
        assertEquals(emptyList(), graph.getLabeledEdges(label).toList())
        graph.storage.atomic { edge.recordStoredLabels(setOf(label)) }

        graph.restoreLabelIndex(setOf(edge.storageId)) { edge }

        assertEquals(listOf(edge), graph.getLabeledEdges(label).toList())
    }
}
