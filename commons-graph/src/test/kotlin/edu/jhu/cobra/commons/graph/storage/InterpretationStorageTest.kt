/**
 * Unit tests of [InterpretationStorage] over a layered storage, below the graphs: ID translation, revert
 * notifications, the operations a buffer forbids, and the layer reads of one edge.
 *
 * - `storage_withoutBufferWritesUnderlyingStorage` -- with no buffer open a node lands in the underlying storage
 *   under the same ID
 * - `storage_publishedNodeKeepsLogicalId` -- a buffered node keeps its negative ID after the commit publishes it
 * - `storage_baseRevertAnnouncedInLogicalIds` -- a revert of the underlying storage reaches the view's listeners
 *   with the published node's logical ID
 * - `storage_deleteOutsideOwnAddsRejected` -- an open buffer may not delete a node it did not add
 * - `storage_bufferedPointReadAvoidsUnrelatedRow` -- one property read never materializes other buffered properties
 * - `storage_bufferedPointReadAndWriteIgnoreUnrelatedSegments` -- a fixed property read and write use the same
 *   backing operations as unrelated buffered segments grow
 * - `storage_bufferedPointRespectsNestedUndoNullAndDeletion` -- named deletions, row reads, entity deletion and
 *   nested discard agree with the buffer's point index
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.EntityNotExistException
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class InterpretationStorageTest {

    private lateinit var base: LayeredContentStorage
    private lateinit var view: InterpretationStorage

    private val properties: Map<String, IValue> = mapOf("name" to StrVal("node"))
    private val stored: Map<String, IValue> = mapOf("kind" to StrVal("old"))

    @BeforeTest
    fun setUp() {
        base = createGraphStorage()
        view = InterpretationStorage(base, ::graphWriteMerge)
    }

    @Test
    fun storage_withoutBufferWritesUnderlyingStorage() {
        val id = view.addNode(properties)

        assertEquals(properties, base.getNodeProperties(id))
    }

    @Test
    fun storage_publishedNodeKeepsLogicalId() {
        val buffer = view.openBuffer()
        val id = view.addNode(properties)

        buffer.commit()

        assertEquals(Triple(true, properties, 1), Triple(id < 0, view.getNodeProperties(id), base.nodeIDs.size))
    }

    @Test
    fun storage_baseRevertAnnouncedInLogicalIds() {
        base.freeze()
        val buffer = view.openBuffer()
        val id = view.addNode(properties)
        buffer.commit()
        val announced = mutableListOf<Set<Int>>()
        view.addRevertListener { notice -> announced += notice.removed.nodes }

        base.atomic { base.clearActiveLayer() }

        assertEquals(listOf(setOf(id)) to false, announced to view.containsNode(id))
    }

    @Test
    fun storage_deleteOutsideOwnAddsRejected() {
        val stored = view.addNode(properties)
        view.openBuffer()

        assertFailsWith<IllegalStateException> { view.atomic { view.deleteNode(stored) } }
    }

    @Test
    fun storage_bufferedPointReadAvoidsUnrelatedRow() {
        val id = storedEdge()
        base.freeze()
        var rowReads = 0
        val counted =
            object : RevertibleContentStorage by base {
                override val registered =
                    object : ContentAccess by base.registered {
                        override fun getEdgeContents(id: Int): ContentMap {
                            rowReads++
                            return base.registered.getEdgeContents(id)
                        }
                    }

                override fun getEdgeProperties(id: Int): Map<String, IValue> {
                    rowReads++
                    return base.getEdgeProperties(id)
                }
            }
        val pointView = InterpretationStorage(counted, ::graphWriteMerge)
        pointView.openBuffer()
        pointView.atomic { pointView.setEdgeProperties(id, mapOf("other" to StrVal("change"))) }

        val selected = pointView.getEdgeProperty(id, "kind")

        assertEquals(Triple(StrVal("old"), 0, StrVal("change")), Triple(selected, rowReads,
            pointView.getEdgeProperty(id, "other")))
    }

    @Test
    fun storage_bufferedPointReadAndWriteIgnoreUnrelatedSegments() {
        val id = storedEdge()
        base.freeze()
        val costs = ArrayList<Triple<Int, Int, Int>>()
        for (width in listOf(0, 2, 4, 8)) {
            var rowReads = 0
            var pointReads = 0
            var presenceReads = 0
            val counted =
                object : RevertibleContentStorage by base {
                    override val registered =
                        object : ContentAccess by base.registered {
                            override fun getEdgeContent(
                                id: Int,
                                name: String,
                                layer: StorageLayer,
                            ) = base.registered.getEdgeContent(id, name, layer).also { pointReads++ }

                            override fun getEdgeContents(id: Int): ContentMap {
                                rowReads++
                                return base.registered.getEdgeContents(id)
                            }
                        }

                    override fun getEdgeProperties(id: Int): Map<String, IValue> {
                        rowReads++
                        return base.getEdgeProperties(id)
                    }

                    override fun getEdgeProperty(
                        id: Int,
                        name: String,
                    ): IValue? {
                        pointReads++
                        return base.getEdgeProperty(id, name)
                    }

                    override fun containsEdge(id: Int): Boolean {
                        presenceReads++
                        return base.containsEdge(id)
                    }
                }
            val pointView = InterpretationStorage(counted, ::graphWriteMerge)
            val outer = pointView.openBuffer()
            repeat(width) { index ->
                val child = pointView.openBuffer()
                pointView.atomic { pointView.setEdgeProperties(id, mapOf("other-$index" to StrVal("changed"))) }
                child.commit()
            }
            rowReads = 0
            pointReads = 0
            presenceReads = 0

            assertEquals(StrVal("old"), pointView.getEdgeProperty(id, "kind"))
            pointView.atomic { pointView.setEdgeProperties(id, mapOf("kind" to StrVal("new"))) }
            assertEquals(StrVal("new"), pointView.getEdgeProperty(id, "kind"))
            costs += Triple(rowReads, pointReads, presenceReads)
            outer.discard()
            assertEquals(StrVal("old"), pointView.getEdgeProperty(id, "kind"))
        }
        assertEquals(List(4) { Triple(0, 1, 1) }, costs)
    }

    @Test
    fun storage_bufferedPointRespectsNestedUndoNullAndDeletion() {
        val id = storedEdge()
        base.freeze()
        val outer = view.openBuffer()
        val child = view.openBuffer()
        view.atomic { view.setEdgeProperties(id, mapOf("kind" to null, "other" to StrVal("added"))) }
        assertEquals(null, view.getEdgeProperty(id, "kind"))
        assertEquals(mapOf("other" to StrVal("added")), view.getEdgeProperties(id))
        child.commit()
        assertEquals(null, view.getEdgeProperty(id, "kind"))
        child.discard()
        assertEquals(StrVal("old"), view.getEdgeProperty(id, "kind"))

        view.atomic { view.setEdgeProperties(id, mapOf("kind" to StrVal("new"))) }
        view.atomic { view.deleteEdge(id) }
        assertFailsWith<EntityNotExistException> { view.getEdgeProperty(id, "kind") }
        outer.discard()
        assertEquals(StrVal("old"), view.getEdgeProperty(id, "kind"))
        assertEquals(true, (outer.segments + child.segments).all { it.pointKeys.isEmpty() && it.pointOrder < 0 })
    }

    // An edge between two new nodes, added with no buffer open.
    private fun storedEdge(): Int = view.addEdge(view.addNode(properties), view.addNode(properties), "e", stored)
}
