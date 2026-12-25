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
 * - `retry after a decode failure visits only the unfinished segment` -- decoded segments are not visited again.
 * - `retry counts a partly decoded segment once and reaches the later ones` -- its discard then drops every name.
 * - `discard_undecodableReferenceClosesTheBuffer` -- a failing flush reaches the caller, the buffer and its parent
 *   close, the storage reverts, the retirement index holds nothing of them and new writes succeed.
 * - `discard_undecodableReferenceClosesACommittedChild` -- the parent drops a child whose flush fails and commits.
 * - `discard_undecodableParentReferenceStaysPending` -- a retained reference raises again when its own buffer closes.
 * - `discard_undecodableRetainedReferenceReleasesAHeldBuffer` -- a held buffer ends though an open one cannot decode.
 * - `commit_undecodableReferenceLeavesTheBufferOpen` -- a flush that fails before a publication changes nothing.
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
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

    @Test
    fun `retry after a decode failure visits only the unfinished segment`() {
        for (size in listOf(0, 1, 4, 16, 64)) {
            val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
            val stored = view.addNode(emptyMap())
            val parent = view.openBuffer(PartialEnumeration())
            val work = parent.stack.work
            repeat(size) {
                val child = view.openBuffer()
                view.addNode(naming(stored))
                child.commit()
            }
            val last = view.openBuffer()
            val node = view.addNode(naming(MISSING))
            val before = work.flushSegmentVisits
            assertDecodeFailure { view.flushPendingReferences() }
            assertEquals(size + 1L, work.flushSegmentVisits - before)
            view.atomic { view.setNodeProperties(node, mapOf(ReferenceEnumerationFixture.REFERENCE to null)) }
            val failed = work.flushSegmentVisits
            view.flushPendingReferences()
            val retried = work.flushSegmentVisits
            view.flushPendingReferences()
            assertEquals(1L, retried - failed)
            assertEquals(0L, work.flushSegmentVisits - retried)
            assertEquals(if (size == 0) emptySet() else setOf(stored), view.retainedNames(emptyList()))
            last.discard()
            parent.discard()
        }
    }

    @Test
    fun `retry counts a partly decoded segment once and reaches the later ones`() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val (first, second, third) = List(3) { view.addNode(emptyMap()) }
        val enumeration = PartialEnumeration()
        val parent = view.openBuffer(enumeration)
        val work = parent.stack.work
        val children = listOf(listOf(first), listOf(second, MISSING), listOf(third)).map { names ->
            view.openBuffer().also {
                names.forEach { name -> view.addNode(naming(name)) }
                it.commit()
            }
        }
        val before = work.flushSegmentVisits
        assertDecodeFailure { view.flushPendingReferences() }
        val failed = work.flushSegmentVisits
        enumeration.missing = null
        view.flushPendingReferences()
        assertEquals(listOf(2L, 2L), listOf(failed - before, work.flushSegmentVisits - failed))
        assertEquals(setOf(first, second, MISSING, third), view.retainedNames(emptyList()))
        children[1].discard()
        assertEquals(setOf(first, third), view.retainedNames(emptyList()))
        parent.discard()
    }

    @Test
    fun discard_undecodableReferenceClosesTheBuffer() {
        val base = createGraphStorage()
        val view = InterpretationStorage(base, ::graphWriteMerge)
        val stored = view.addNode(emptyMap())
        val link = view.addEdge(stored, stored, TAG, emptyMap())
        val parent = view.openBuffer(PartialEnumeration())
        val child = view.openBuffer()
        val named = view.addNode(naming(stored))
        view.atomic { view.setEdgeProperties(link, naming(named)) }
        view.addEdge(stored, named, TAG, emptyMap())
        val unresolved = view.addNode(naming(MISSING))
        val segments = child.segments.toList()
        val notices = ArrayList<RevertNotice>()
        view.addRevertListener { notices += it }

        assertDecodeFailure { child.discard() }

        assertEquals(WriteBuffer.State.DISCARDED, child.state)
        assertEquals(setOf(named, unresolved), notices.single().removed.nodes)
        parent.discard()
        base.atomic { base.clearActiveLayer() }
        assertNotIndexed(parent.stack, segments, link)
        val later = view.openBuffer(PartialEnumeration())
        val added = view.addNode(emptyMap())
        view.flushPendingReferences()
        later.commit()
        assertEquals(setOf(added), view.nodeIDs)
    }

    @Test
    fun discard_undecodableReferenceClosesACommittedChild() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val parent = view.openBuffer(PartialEnumeration())
        val child = view.openBuffer()
        view.addNode(naming(MISSING))
        child.commit()
        val later = view.addNode(emptyMap())

        assertDecodeFailure { child.discard() }

        assertEquals(WriteBuffer.State.DISCARDED, child.state)
        parent.commit()
        assertEquals(setOf(later), view.nodeIDs)
    }

    @Test
    fun discard_undecodableParentReferenceStaysPending() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val parent = view.openBuffer(PartialEnumeration())
        view.addNode(naming(MISSING))
        val child = view.openBuffer()
        view.addNode(emptyMap())

        assertDecodeFailure { child.discard() }
        assertDecodeFailure { parent.discard() }

        assertEquals(WriteBuffer.State.DISCARDED to WriteBuffer.State.DISCARDED, child.state to parent.state)
        assertEquals(emptySet(), view.nodeIDs)
        view.flushPendingReferences()
    }

    @Test
    fun discard_undecodableRetainedReferenceReleasesAHeldBuffer() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val held = view.openBuffer(PartialEnumeration())
        view.addNode(emptyMap())
        held.hold()
        val open = view.openBuffer(PartialEnumeration())
        view.addNode(naming(MISSING))

        assertDecodeFailure { held.discard() }
        assertDecodeFailure { open.discard() }

        assertEquals(WriteBuffer.State.DISCARDED to WriteBuffer.State.DISCARDED, held.state to open.state)
        assertEquals(emptySet(), view.nodeIDs)
    }

    @Test
    fun commit_undecodableReferenceLeavesTheBufferOpen() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val stored = view.addNode(emptyMap())
        val buffer = view.openBuffer(PartialEnumeration())
        val deleted = view.addNode(emptyMap())
        view.flushPendingReferences()
        view.atomic { view.deleteNode(deleted) }
        view.addNode(naming(MISSING))

        assertDecodeFailure { buffer.commit() }

        assertEquals(WriteBuffer.State.OPEN, buffer.state)
        assertDecodeFailure { buffer.discard() }
        assertEquals(setOf(stored), view.nodeIDs)
    }

    private fun assertDecodeFailure(discard: () -> Unit) =
        assertEquals(DECODE_FAILURE, assertFailsWith<IllegalStateException> { discard() }.message)

    // The index keeps no segment of [segments], no row, no name and no edit of the stored edge [edge].
    private fun assertNotIndexed(stack: BufferStack, segments: List<Segment>, edge: Int) {
        val index = checkNotNull(stack.retirementIndex)
        segments.forEach { assertFailsWith<NoSuchElementException> { index.getOrder(it) } }
        assertEquals(emptySet(), index.rows.entries.keys)
        assertEquals(emptySet(), index.references.outsideNames(emptySet()).toSet())
        assertEquals(false, index.references.hasOutsideReference(edge, emptySet(), edge = true))
        index.flush()
    }

    // Refuses a value that names [missing], as a codec does for an entity its registry does not hold.
    private class PartialEnumeration(
        private val resolved: ReferenceEnumerationFixture = ReferenceEnumerationFixture(),
    ) : ReferenceEnumeration by resolved {
        var missing: Int? = MISSING

        override fun inContent(name: String, value: PropertyValue): Collection<Int> =
            resolved.inContent(name, value).onEach { check(it != missing) { DECODE_FAILURE } }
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
        const val DECODE_FAILURE = "The value names an entity no registry holds"
        const val MISSING = Int.MAX_VALUE
        val EMPTY_IDS = StorageEntityIds(emptySet(), emptySet())

        fun naming(node: Int): Map<String, IValue> =
            mapOf(ReferenceEnumerationFixture.REFERENCE to ReferenceEnumerationFixture.refs(node))

        fun removed(nodes: Set<Int>, edge: Int, structure: EdgeStructure): RevertNotice =
            RevertNotice(
                StorageEntityIds(nodes, setOf(edge)), EMPTY_IDS, mapOf(edge to structure),
            )
    }
}
