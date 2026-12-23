/**
 * Tests of the revert notices an [InterpretationStorage] announces: a revert of the underlying storage and the
 * discard of a write buffer each name the removed and restored nodes and edges, with the structures of the edges
 * visible before, in the view's logical IDs.
 *
 * - `revert_baseRestoreTranslatesRestoredEntities` -- a base revert restoring promoted nodes, a deleted edge and
 *   a promoted edge announces the logical IDs of the published entities, with the promoted edge's endpoints
 * - `revert_baseRemovalTranslatesRemovedEntities` -- entities written after the freeze are announced removed in
 *   logical IDs and lose their translation; the frozen endpoint the new edge promoted is announced restored
 * - `revert_publishedEdgeKeepsLogicalIdAcrossDeletion` -- a published edge deleted with no buffer returns under its
 *   negative ID, and its storage ID stays hidden
 * - `revert_publishedEdgeDeletedOnPublicationKeepsLogicalId` -- the same for an edge the publishing buffer deletes
 * - `revert_heldGroupPublishedKeepsLogicalIdsAcrossDeletion` -- an edge a held group published keeps its logical ID
 *   across a base deletion and revert, and the revert notice restores it under that ID
 * - `revert_baseClearDropsEveryTranslation` -- clearing the underlying storage leaves no stale translation for the
 *   storage IDs it hands out again
 * - `discard_outermostBufferRemovesItsAdds` -- an outermost discard removes what the buffer added
 * - `discard_nestedBufferKeepsParentWrites` -- a nested discard leaves the parent's additions and announces the
 *   parent's edge restored when the child changed it
 * - `discard_committedChildRestoresDeletedBaseEdge` -- discarding a committed child that deleted a stored edge
 *   announces it restored and reappeared
 * - `discard_parentDropsCommittedChild` -- a parent discard drops the committed child's writes with its own
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.storage.IStorage.EdgeStructure
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

internal class InterpretationStorageRevertTest {

    private lateinit var base: LayeredContentStorage
    private lateinit var view: InterpretationStorage
    private val notices = mutableListOf<RevertNotice>()

    private val properties: Map<String, IValue> = mapOf("name" to StrVal("node"))
    private val changed: Map<String, IValue?> = mapOf("name" to StrVal("changed"))
    private val tag = "link"

    @BeforeTest
    fun setUp() {
        base = createGraphStorage()
        view = InterpretationStorage(base, ::graphWriteMerge)
        view.addRevertListener { notices += it }
    }

    private fun ids(
        nodes: Set<Int> = emptySet(),
        edges: Set<Int> = emptySet(),
    ) = StorageEntityIds(nodes, edges)

    // Publishes two nodes and an edge between them through a committed buffer; returns their logical IDs.
    private fun publishPair(): Triple<Int, Int, Int> {
        val buffer = view.openBuffer()
        val source = view.addNode(properties)
        val destination = view.addNode(properties)
        val edge = view.addEdge(source, destination, tag, properties)
        buffer.commit()
        return Triple(source, destination, edge)
    }

    @Test
    fun revert_baseRestoreTranslatesRestoredEntities() {
        val (source, destination, edge) = publishPair()
        val other = view.addEdge(source, destination, "second", properties)
        base.freeze()
        view.atomic { view.setNodeProperties(source, changed) }
        view.atomic { view.setEdgeProperties(other, changed) }
        view.atomic { view.deleteEdge(edge) }
        notices.clear()

        base.atomic { base.clearActiveLayer() }

        assertEquals(
            RevertNotice(
                removed = ids(),
                restored = ids(setOf(source, destination), setOf(edge, other)),
                edgeStructuresBefore = mapOf(other to EdgeStructure(source, destination, "second")),
            ),
            notices.single(),
        )
    }

    @Test
    fun revert_baseRemovalTranslatesRemovedEntities() {
        val (source, _, _) = publishPair()
        base.freeze()
        val added = view.addNode(properties)
        val edge = view.addEdge(source, added, tag, properties)
        notices.clear()

        base.atomic { base.clearActiveLayer() }

        assertEquals(
            Triple(
                RevertNotice(
                    ids(setOf(added), setOf(edge)),
                    ids(setOf(source)),
                    mapOf(edge to EdgeStructure(source, added, tag)),
                ),
                false,
                false,
            ),
            Triple(notices.single(), view.containsNode(added), view.containsEdge(edge)),
        )
    }

    @Test
    fun revert_publishedEdgeKeepsLogicalIdAcrossDeletion() {
        val (source, destination, edge) = publishPair()
        base.freeze()
        view.atomic { view.deleteEdge(edge) }

        base.atomic { base.clearActiveLayer() }

        assertEquals(
            Triple(true, EdgeStructure(source, destination, tag), setOf(edge)),
            Triple(edge < 0 && view.containsEdge(edge), view.getEdgeStructure(edge), view.edgeIDs),
        )
    }

    @Test
    fun revert_publishedEdgeDeletedOnPublicationKeepsLogicalId() {
        val (_, _, edge) = publishPair()
        base.freeze()
        val buffer = view.openBuffer()
        view.atomic { view.deleteEdge(edge) }
        buffer.commit()
        notices.clear()

        base.atomic { base.clearActiveLayer() }

        assertEquals(setOf(edge) to setOf(edge), notices.single().restored.edges to view.edgeIDs)
    }

    @Test
    fun revert_heldGroupPublishedKeepsLogicalIdsAcrossDeletion() {
        val references = ReferenceEnumerationFixture()
        val buffer = view.openBuffer(references)
        val source = view.addNode(properties)
        val destination = view.addNode(properties)
        val edge = view.addEdge(source, destination, tag, properties)
        buffer.hold()
        view.publish(listOf(buffer))
        base.freeze()
        view.atomic { view.deleteEdge(edge) }
        notices.clear()

        base.atomic { base.clearActiveLayer() }

        assertEquals(
            Triple(setOf(edge), EdgeStructure(source, destination, tag), setOf(edge)),
            Triple(notices.single().restored.edges, view.getEdgeStructure(edge), view.edgeIDs),
        )
    }

    @Test
    fun revert_baseClearDropsEveryTranslation() {
        val (_, _, edge) = publishPair()
        base.freeze()
        view.atomic { view.deleteEdge(edge) }

        base.clear()
        val node = view.addNode(properties)
        val reused = view.addNode(properties)
        val reusedEdge = view.addEdge(node, reused, tag, properties)

        assertEquals(
            Triple(setOf(node, reused), setOf(reusedEdge), true),
            Triple(view.nodeIDs, view.edgeIDs, node >= 0),
        )
    }

    @Test
    fun discard_outermostBufferRemovesItsAdds() {
        val (source, _, _) = publishPair()
        val buffer = view.openBuffer()
        val added = view.addNode(properties)
        val edge = view.addEdge(source, added, tag, properties)
        notices.clear()

        buffer.discard()

        assertEquals(
            RevertNotice(ids(setOf(added), setOf(edge)), ids(), mapOf(edge to EdgeStructure(source, added, tag))),
            notices.single(),
        )
    }

    @Test
    fun discard_nestedBufferKeepsParentWrites() {
        val parent = view.openBuffer()
        val source = view.addNode(properties)
        val destination = view.addNode(properties)
        val edge = view.addEdge(source, destination, tag, properties)
        val child = view.openBuffer()
        view.atomic { view.setEdgeProperties(edge, changed) }
        view.atomic { view.setNodeProperties(source, changed) }
        notices.clear()

        child.discard()

        assertEquals(
            Triple(
                RevertNotice(
                    ids(),
                    ids(setOf(source), setOf(edge)),
                    mapOf(edge to EdgeStructure(source, destination, tag)),
                ),
                setOf(source, destination) to setOf(edge),
                properties,
            ),
            Triple(notices.single(), view.nodeIDs to view.edgeIDs, view.getEdgeProperties(edge)),
        )
        parent.discard()
    }

    @Test
    fun discard_committedChildRestoresDeletedBaseEdge() {
        val (_, _, edge) = publishPair()
        val parent = view.openBuffer()
        val child = view.openBuffer()
        view.atomic { view.deleteEdge(edge) }
        child.commit()
        notices.clear()

        child.discard()

        assertEquals(
            Pair(RevertNotice(ids(), ids(edges = setOf(edge)), emptyMap()), true),
            notices.single() to view.containsEdge(edge),
        )
        parent.discard()
    }

    @Test
    fun discard_parentDropsCommittedChild() {
        val parent = view.openBuffer()
        val source = view.addNode(properties)
        val child = view.openBuffer()
        val destination = view.addNode(properties)
        val edge = view.addEdge(source, destination, tag, properties)
        child.commit()
        notices.clear()

        parent.discard()

        assertEquals(
            Pair(
                RevertNotice(
                    ids(setOf(source, destination), setOf(edge)),
                    ids(),
                    mapOf(edge to EdgeStructure(source, destination, tag)),
                ),
                emptySet<Int>(),
            ),
            notices.single() to view.nodeIDs,
        )
    }
}
