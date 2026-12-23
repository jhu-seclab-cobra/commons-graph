/**
 * - `publication uses the selected projection and metadata key` checks two roots and an unrelated tag.
 * - `conflicting roots leave the view and physical storage unchanged` checks preflight before publication.
 * - `a deleted addition cannot receive another edit` checks point validation within one segment.
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.EntityNotExistException
import edu.jhu.cobra.commons.graph.GraphMergeLaws
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.PropertyMergeLaw
import edu.jhu.cobra.commons.value.IntVal
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class BufferedProjectionTest {
    private val projection = AdjacencyProjection("shelves", "section", "isbn")
    private val base = StorageAccess(LayeredStorageImpl(StorageSchema(emptyList()), projection))
    private val highest = PropertyMergeLaw { current, changes ->
        (changes.mapNotNull { it.after } + listOfNotNull(current)).maxByOrNull { (it as IntVal).toInt() }
    }
    private val view = InterpretationStorage(base) {
        WriteMerge(object : GraphMergeLaws {}) { if (it == "edition") highest else PropertyMergeLaw.EQUAL_OR_FAIL }
    }
    private val shelf = view.addNode()
    private val book = mapOf("section" to StrVal("history"), "isbn" to StrVal("42"))
    private val refs = ReferenceEnumerationFixture()

    @Test
    fun `publication uses the selected projection and metadata key`() {
        val first = view.openBuffer(refs)
        val target = view.addNode(book)
        val edge = view.attachExact(shelf, target)
        view.setMeta("edition", IntVal(7))
        first.hold()
        val second = view.openBuffer(refs)
        view.addEdge(shelf, view.addNode(book), "reserves")
        view.setMeta("edition", IntVal(3))
        second.hold()

        view.publish(listOf(second, first))

        assertEquals(setOf(edge), view.getExactOutgoingEdges(shelf, StrVal("history"), StrVal("42")))
        assertEquals(target, view.getEdgeStructure(edge).dst)
        assertEquals(IntVal(7), base.getMeta("edition"))
    }

    @Test
    fun `conflicting roots leave the view and physical storage unchanged`() {
        val group = List(2) {
            val root = view.openBuffer(refs)
            view.addEdge(shelf, view.addNode(book), projection.edgeTag)
            root.hold()
            root
        }
        val before = view.supplied.outgoingEdges(shelf)

        assertFailsWith<IllegalStateException> { view.publish(group) }

        assertEquals(before, view.supplied.outgoingEdges(shelf))
        assertEquals(listOf(WriteBuffer.State.HELD, WriteBuffer.State.HELD), group.map { it.state })
        assertEquals(setOf(shelf), base.nodeIDs)
        assertEquals(emptySet(), base.edgeIDs)
    }

    @Test
    fun `a deleted addition cannot receive another edit`() {
        val root = view.openBuffer()
        val edge = view.attachExact(shelf, view.addNode(book))
        view.atomic { view.deleteEdge(edge) }
        assertFailsWith<EntityNotExistException> { view.atomic { view.setEdgeProperties(edge, book) } }
        root.discard()
    }
}
