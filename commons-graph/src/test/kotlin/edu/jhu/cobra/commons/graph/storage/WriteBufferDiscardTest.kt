/**
 * Tests of the chronological suffix removed by an innermost [WriteBuffer] discard.
 *
 * - `discard_emptyChildSkipsEarlierSiblings` -- empty children never inspect sibling references.
 * - `discard_childSubtreeSkipsEarlierSiblings` -- children and committed descendants leave siblings and notices intact.
 * - `discard_committedChildRefusesLaterParentReference` -- a later parent edge still prevents arbitrary child removal.
 * - `discard_committedChildKeepsLaterIndependentWrites` -- arbitrary removal preserves a later parent segment.
 * - `discard_afterHeldReleaseKeepsTheOpenSuffix` -- releasing a held prefix leaves the open child removable.
 * - `discard_afterHeldRetirementKeepsTheOpenSuffix` -- replacing a held projection leaves the open suffix intact.
 * - `discard_afterSiblingRetirementKeepsTheOpenSuffix` -- pruning a committed sibling preserves subtree membership.
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.storage.IStorage.EdgeStructure
import edu.jhu.cobra.commons.value.IValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class WriteBufferDiscardTest {
    @Test
    fun discard_emptyChildSkipsEarlierSiblings() {
        listOf(0, 1, 4, 16, 64).forEach { verifyDiscardEmptyChildSkipsEarlierSiblings(it) }
    }

    private fun verifyDiscardEmptyChildSkipsEarlierSiblings(siblings: Int) {
        val prefix = Prefix(siblings)
        val child = prefix.view.openBuffer()

        child.discard()

        prefix.assertKept(
            RevertNotice(EMPTY_IDS, EMPTY_IDS, emptyMap()),
        )
    }

    @Test
    fun discard_childSubtreeSkipsEarlierSiblings() {
        listOf(0, 1, 4, 16, 64).forEach { verifyDiscardChildSubtreeSkipsEarlierSiblings(it) }
    }

    private fun verifyDiscardChildSubtreeSkipsEarlierSiblings(siblings: Int) {
        val prefix = Prefix(siblings)
        val child = prefix.view.openBuffer()
        val source = prefix.view.addNode(emptyMap())
        val grandchild = prefix.view.openBuffer()
        val target = prefix.view.addNode(emptyMap())
        val edge = prefix.view.addEdge(source, target, TAG, emptyMap())
        grandchild.commit()

        child.discard()

        prefix.assertKept(removed(setOf(source, target), edge, EdgeStructure(source, target, TAG)))
    }

    @Test
    fun discard_committedChildRefusesLaterParentReference() {
        val prefix = Prefix(1)
        val child = prefix.view.openBuffer()
        val added = prefix.view.addNode(emptyMap())
        child.commit()
        val endpoint = prefix.view.addNode(emptyMap())
        val edge = prefix.view.addEdge(added, endpoint, TAG, emptyMap())

        val refusal = assertFailsWith<IllegalStateException> { child.discard() }

        assertEquals("A retained write refers to an entity the discarded buffer adds", refusal.message)
        assertEquals(WriteBuffer.State.COMMITTED, child.state)
        assertEquals(emptyList(), prefix.notices)
        prefix.parent.commit()
        assertEquals(EdgeStructure(added, endpoint, TAG), prefix.view.getEdgeStructure(edge))
    }

    @Test
    fun discard_committedChildKeepsLaterIndependentWrites() {
        val prefix = Prefix(1)
        val child = prefix.view.openBuffer()
        val added = prefix.view.addNode(emptyMap())
        child.commit()
        val later = prefix.view.addNode(emptyMap())

        child.discard()
        prefix.parent.commit()

        assertEquals(false to true, prefix.view.containsNode(added) to prefix.view.containsNode(later))
        assertEquals(StorageEntityIds(setOf(added), emptySet()), prefix.notices.single().removed)
    }

    @Test
    fun discard_afterHeldReleaseKeepsTheOpenSuffix() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val held = view.openBuffer(ReferenceEnumerationFixture())
        view.addNode(emptyMap())
        held.hold()
        val parent = view.openBuffer()
        val child = view.openBuffer()
        val added = view.addNode(emptyMap())

        held.discard()
        child.discard()
        parent.commit()

        assertEquals(emptySet(), view.nodeIDs)
        assertEquals(false, view.containsNode(added))
    }

    @Test
    fun discard_afterHeldRetirementKeepsTheOpenSuffix() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val held = view.openBuffer(ReferenceEnumerationFixture())
        val kept = view.addNode(emptyMap())
        view.addNode(emptyMap())
        held.hold()
        val parent = view.openBuffer()
        val child = view.openBuffer()
        view.addNode(emptyMap())

        view.retire(listOf(held), listOf(kept))
        child.discard()
        parent.commit()

        assertEquals(setOf(kept), view.nodeIDs)
        held.discard()
    }

    @Test
    fun discard_afterSiblingRetirementKeepsTheOpenSuffix() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val parent = view.openBuffer(ReferenceEnumerationFixture())
        val sibling = view.openBuffer()
        view.addNode(emptyMap())
        sibling.commit()
        val child = view.openBuffer()
        view.addNode(emptyMap())

        val released = view.retire(listOf(sibling), emptyList())
        child.discard()
        parent.commit()

        assertEquals(listOf(sibling), released)
        assertEquals(emptySet(), view.nodeIDs)
    }

    private class Prefix(siblings: Int) {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val parent = view.openBuffer()
        val notices = ArrayList<RevertNotice>()
        private val references = ArrayList<ReferenceVisits>()
        private val kept: StorageEntityIds

        init {
            repeat(siblings) { appendSibling() }
            kept = StorageEntityIds(view.nodeIDs, view.edgeIDs)
            view.addRevertListener { notices += it }
        }

        private fun appendSibling() {
            val sibling = view.openBuffer()
            val source = view.addNode(emptyMap())
            val target = view.addNode(emptyMap())
            view.addEdge(source, target, TAG, emptyMap())
            sibling.commit()
            val visits = ReferenceVisits()
            // Count the first collection read of Segment.references without a production hook or altered contents.
            EntityWrites::class.java.getDeclaredField("changed").apply { isAccessible = true }
                .set(sibling.segments.single().nodes, visits)
            references += visits
        }

        fun assertKept(notice: RevertNotice) {
            val visits = references.sumOf { it.visits }
            assertEquals(0, visits, "Retained Segment.references visits")
            assertEquals(kept.nodes to kept.edges, view.nodeIDs to view.edgeIDs)
            assertEquals(listOf(notice), notices)
            parent.commit()
            assertEquals(WriteBuffer.State.COMMITTED, parent.state)
            assertEquals(kept.nodes to kept.edges, view.nodeIDs to view.edgeIDs)
        }
    }

    private class ReferenceVisits : LinkedHashMap<Int, MutableMap<String, IValue?>>() {
        var visits = 0
            private set

        override val keys: MutableSet<Int>
            get() {
                visits++
                return super.keys
            }
    }

    private companion object {
        const val TAG = "link"
        val EMPTY_IDS = StorageEntityIds(emptySet(), emptySet())

        fun removed(nodes: Set<Int>, edge: Int, structure: EdgeStructure): RevertNotice =
            RevertNotice(
                StorageEntityIds(nodes, setOf(edge)), EMPTY_IDS, mapOf(edge to structure),
            )
    }
}
