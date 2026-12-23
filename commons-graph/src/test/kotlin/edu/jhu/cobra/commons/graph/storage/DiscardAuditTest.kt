/**
 * Tests of the records and operations that determine a discard's read-time notice.
 *
 * - `discard_changedEarlierEdgeNeedsAnEarlierStructure` -- a child lacks older structures, including after retirement.
 * - `discard_afterPublicationReportsThePublishedStructure` -- new edges and changed properties keep the notice.
 * - `publish_refusesDeletingAnEdgeTheOpenBufferTouches` -- publication cannot remove a touched stored edge.
 * - `heldDiscard_refusesRemovingANodeTheOpenBufferTouches` -- held release cannot remove a touched allocation.
 * - `retire_refusesRemovingANodeTheOpenBufferTouches` -- retirement cannot remove a touched committed allocation.
 * - `openScope_refusesAnExternalEnd` -- hold, ancestor commit, top retirement, clear and transfer cannot end the scope.
 * - `discard_afterAnUnrelatedHeldReleaseKeepsItsNotice` -- held discard and retirement preserve unrelated touches.
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.storage.IStorage.EdgeStructure
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

internal class DiscardAuditTest {
    @Test
    fun discard_changedEarlierEdgeNeedsAnEarlierStructure() {
        StructureSource.entries.forEach { verifyDiscardChangedEarlierEdgeNeedsAnEarlierStructure(it) }
    }

    private fun verifyDiscardChangedEarlierEdgeNeedsAnEarlierStructure(source: StructureSource) {
        val fixture = EarlierEdge(source)
        fixture.view.atomic { fixture.view.setEdgeProperties(fixture.edge, mapOf(PROPERTY to CHILD)) }
        assertOnlyEdgeChange(fixture.child.segments.single(), fixture.edge)
        val notices = ArrayList<RevertNotice>()
        fixture.view.addRevertListener { notices += it }

        fixture.child.discard()

        assertEquals(listOf(restored(fixture.edge, fixture.structure)), notices)
        assertEquals(HELD, fixture.view.getEdgeProperty(fixture.edge, PROPERTY))
        fixture.parent.commit()
        assertEquals(fixture.structure, fixture.view.getEdgeStructure(fixture.edge))
    }

    @Test
    fun discard_afterPublicationReportsThePublishedStructure() {
        PublicationOperation.entries.forEach { verifyDiscardAfterPublicationReportsThePublishedStructure(it) }
    }

    private fun verifyDiscardAfterPublicationReportsThePublishedStructure(operation: PublicationOperation) {
        when (operation) {
            PublicationOperation.NEW_EDGE -> assertPublicationBeforeTouch()
            PublicationOperation.CHANGED_PROPERTY -> assertPublicationAfterTouch()
        }
    }

    private fun assertPublicationBeforeTouch() {
        val fixture = HeldEdge()
        val parent = fixture.view.openBuffer()
        val child = fixture.view.openBuffer()
        val notices = ArrayList<RevertNotice>()
        fixture.view.addRevertListener { notices += it }
        assertFalse(fixture.view.containsEdge(fixture.edge))
        fixture.view.publish(listOf(fixture.held))
        assertSame(child, child.stack.top)
        assertEquals(mapOf(fixture.edge to fixture.structure), notices.single().edgeStructuresBefore)
        fixture.view.atomic { fixture.view.setEdgeProperties(fixture.edge, mapOf(PROPERTY to CHILD)) }
        notices.clear()

        child.discard()

        assertEquals(listOf(restored(fixture.edge, fixture.structure)), notices)
        assertEquals(HELD, fixture.view.getEdgeProperty(fixture.edge, PROPERTY))
        parent.commit()
    }

    private fun assertPublicationAfterTouch() {
        val fixture = StoredEdge()
        val held = fixture.view.openBuffer(ReferenceEnumerationFixture())
        fixture.view.atomic { fixture.view.setEdgeProperties(fixture.edge, mapOf(PROPERTY to PUBLISHED)) }
        held.hold()
        val child = fixture.view.openBuffer()
        fixture.view.atomic { fixture.view.setEdgeProperties(fixture.edge, mapOf(PROPERTY to CHILD)) }
        val notices = ArrayList<RevertNotice>()
        fixture.view.addRevertListener { notices += it }
        fixture.view.publish(listOf(held))
        assertSame(child, child.stack.top)
        assertEquals(mapOf(fixture.edge to fixture.structure), notices.single().edgeStructuresBefore)
        notices.clear()
        child.discard()
        assertEquals(listOf(restored(fixture.edge, fixture.structure)), notices)
        assertEquals(PUBLISHED, fixture.view.getEdgeProperty(fixture.edge, PROPERTY))
    }

    @Test
    fun publish_refusesDeletingAnEdgeTheOpenBufferTouches() {
        val fixture = StoredEdge()
        val held = fixture.view.openBuffer(ReferenceEnumerationFixture())
        fixture.view.atomic { fixture.view.deleteEdge(fixture.edge) }
        held.hold()
        val child = fixture.view.openBuffer()
        fixture.view.atomic { fixture.view.setEdgeProperties(fixture.edge, mapOf(PROPERTY to CHILD)) }
        val notices = ArrayList<RevertNotice>()
        fixture.view.addRevertListener { notices += it }

        StorageProbe(fixture.view, fixture.base, notices).assertRefused(
            "publication deletes touched edge", Refusal(listOf(held, child), open = child),
        ) { fixture.view.publish(listOf(held)) }

        child.discard()
        held.discard()
    }

    @Test
    fun heldDiscard_refusesRemovingANodeTheOpenBufferTouches() {
        val fixture = StoredEdge()
        val held = fixture.view.openBuffer(ReferenceEnumerationFixture())
        val node = fixture.view.addNode(emptyMap())
        held.hold()
        val child = fixture.view.openBuffer()
        fixture.view.atomic { fixture.view.setNodeProperties(node, mapOf(PROPERTY to CHILD)) }
        val notices = ArrayList<RevertNotice>()
        fixture.view.addRevertListener { notices += it }

        StorageProbe(fixture.view, fixture.base, notices).assertRefused(
            "held discard removes touched node", Refusal(listOf(held, child), open = child),
        ) { held.discard() }

        child.discard()
        held.discard()
    }

    @Test
    fun retire_refusesRemovingANodeTheOpenBufferTouches() {
        val fixture = StoredEdge()
        val parent = fixture.view.openBuffer(ReferenceEnumerationFixture())
        val sibling = fixture.view.openBuffer()
        val node = fixture.view.addNode(emptyMap())
        sibling.commit()
        val child = fixture.view.openBuffer()
        fixture.view.atomic { fixture.view.setNodeProperties(node, mapOf(PROPERTY to CHILD)) }
        val notices = ArrayList<RevertNotice>()
        fixture.view.addRevertListener { notices += it }

        StorageProbe(fixture.view, fixture.base, notices).assertRefused(
            "retirement removes touched node", Refusal(listOf(parent, sibling, child), open = child),
        ) { fixture.view.retire(listOf(sibling), emptyList()) }

        child.discard()
        parent.discard()
    }

    @Test
    fun openScope_refusesAnExternalEnd() {
        OpenOperation.entries.forEach { verifyOpenScopeRefusesAnExternalEnd(it) }
    }

    private fun verifyOpenScopeRefusesAnExternalEnd(operation: OpenOperation) {
        val open = OpenBuffers()
        val notices = ArrayList<RevertNotice>()
        open.stored.view.addRevertListener { notices += it }

        StorageProbe(open.stored.view, open.stored.base, notices).assertRefused(
            operation.name, Refusal(listOf(open.parent, open.sibling, open.child), open.target, open.child),
        ) { open.attempt(operation) }

        open.child.discard()
        open.parent.discard()
    }

    @Test
    fun discard_afterAnUnrelatedHeldReleaseKeepsItsNotice() {
        HeldOperation.entries.forEach { verifyDiscardAfterAnUnrelatedHeldReleaseKeepsItsNotice(it) }
    }

    private fun verifyDiscardAfterAnUnrelatedHeldReleaseKeepsItsNotice(operation: HeldOperation) {
        val fixture = StoredEdge()
        val held = fixture.view.openBuffer(ReferenceEnumerationFixture())
        val node = fixture.view.addNode(emptyMap())
        held.hold()
        val child = fixture.view.openBuffer()
        fixture.view.atomic { fixture.view.setEdgeProperties(fixture.edge, mapOf(PROPERTY to CHILD)) }
        val notices = ArrayList<RevertNotice>()
        fixture.view.addRevertListener { notices += it }

        operation.release(fixture.view, held)
        assertEquals(listOf(RevertNotice(StorageEntityIds(setOf(node), emptySet()), EMPTY_IDS, emptyMap())), notices)
        notices.clear()
        child.discard()
        assertEquals(listOf(restored(fixture.edge, fixture.structure)), notices)
    }

    private fun assertOnlyEdgeChange(segment: Segment, edge: Int) {
        assertTrue(segment.nodes.isEmpty())
        assertEquals(emptyMap(), segment.edges.added)
        assertEquals(emptySet(), segment.edges.deleted)
        assertEquals<Map<Int, Map<String, IValue?>>>(
            mapOf(edge to mapOf(PROPERTY to CHILD)),
            segment.edges.changed.mapValues { it.value.mapValues { entry -> entry.value?.snapshot() } },
        )
        assertEquals(emptyMap(), segment.structures)
        assertEquals(emptyMap(), segment.relationMembership)
        assertEquals(emptyMap(), segment.meta)
    }

    internal enum class OpenOperation {
        HOLD_PARENT, HOLD_CHILD, COMMIT_PARENT, DISCARD_SIBLING, RETIRE_CHILD, CLEAR, TRANSFER,
    }
    internal enum class PublicationOperation { NEW_EDGE, CHANGED_PROPERTY }
    internal enum class HeldOperation {
        DISCARD, RETIRE;

        fun release(view: InterpretationStorage, buffer: HoldableBuffer) {
            when (this) {
                DISCARD -> buffer.discard()
                RETIRE -> view.retire(listOf(buffer), emptyList())
            }
        }
    }
    internal enum class StructureSource { LEFT, RIGHT, RETIRED_DELETION }

    private class EarlierEdge(source: StructureSource) {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val parent = view.openBuffer(ReferenceEnumerationFixture())
        val structure = EdgeStructure(view.addNode(emptyMap()), view.addNode(emptyMap()), source.name.lowercase())
        val edge = view.addEdge(structure.src, structure.dst, structure.tag, mapOf(PROPERTY to HELD))
        val child = openChild(source)

        private fun openChild(source: StructureSource): WriteBuffer {
            if (source != StructureSource.RETIRED_DELETION) return view.openBuffer()
            val deletion = view.openBuffer()
            view.atomic { view.deleteEdge(edge) }
            deletion.commit()
            val child = view.openBuffer()
            assertFalse(view.containsEdge(edge))
            val notices = ArrayList<RevertNotice>()
            view.addRevertListener { notices += it }
            view.retire(listOf(deletion), emptyList())
            assertEquals(
                listOf(RevertNotice(EMPTY_IDS, StorageEntityIds(emptySet(), setOf(edge)), emptyMap())), notices,
            )
            assertTrue(view.containsEdge(edge))
            return child
        }
    }

    private class StoredEdge {
        val base = createGraphStorage()
        val view = InterpretationStorage(base, ::graphWriteMerge)
        val structure = EdgeStructure(view.addNode(emptyMap()), view.addNode(emptyMap()), "link")
        val edge = view.addEdge(structure.src, structure.dst, structure.tag, mapOf(PROPERTY to HELD))
    }

    private class HeldEdge {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val held = view.openBuffer(ReferenceEnumerationFixture())
        val structure = EdgeStructure(view.addNode(emptyMap()), view.addNode(emptyMap()), "link")
        val edge = view.addEdge(structure.src, structure.dst, structure.tag, mapOf(PROPERTY to HELD))

        init {
            held.hold()
        }
    }

    private class OpenBuffers {
        val stored = StoredEdge()
        val parent = stored.view.openBuffer(ReferenceEnumerationFixture())
        val sibling = stored.view.openBuffer().also {
            stored.view.addNode(emptyMap())
            it.commit()
        }
        val child = stored.view.openBuffer(ReferenceEnumerationFixture())
        val target = createGraphStorage()

        init {
            stored.view.atomic { stored.view.setEdgeProperties(stored.edge, mapOf(PROPERTY to CHILD)) }
        }

        fun attempt(operation: OpenOperation) {
            when (operation) {
                OpenOperation.HOLD_PARENT -> parent.hold()
                OpenOperation.HOLD_CHILD -> child.hold()
                OpenOperation.COMMIT_PARENT -> parent.commit()
                OpenOperation.DISCARD_SIBLING -> sibling.discard()
                OpenOperation.RETIRE_CHILD -> stored.view.retire(listOf(child), emptyList())
                OpenOperation.CLEAR -> stored.view.clear()
                OpenOperation.TRANSFER -> stored.view.transferTo(target)
            }
        }
    }

    private companion object {
        const val PROPERTY = "p"
        val HELD = StrVal("held")
        val CHILD = StrVal("child")
        val PUBLISHED = StrVal("published")
        val EMPTY_IDS = StorageEntityIds(emptySet(), emptySet())

        fun restored(edge: Int, structure: EdgeStructure): RevertNotice =
            RevertNotice(EMPTY_IDS, StorageEntityIds(emptySet(), setOf(edge)), mapOf(edge to structure))
    }
}
