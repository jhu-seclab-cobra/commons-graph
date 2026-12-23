/**
 * Tests of the rows of the publication record the other runtime tests leave: what a discarded child keeps, which
 * references a later write hides, what plain mutation sees of held content, and what one commit or publication writes.
 *
 * - `rows_childDiscardKeepsTheParentWrites` -- an open and a committed child discarded beside a held allocator
 * - `rows_laterOverwriteDoesNotHideAnEarlierReference` -- an executed overwrite of a payload in a later record
 * - `rows_heldAddedFixedEdgeIsHiddenFromPlainMutation` -- a held fixed edge is neither shown nor mutable
 * - `rows_publicationReplaysOncePerWrite` -- each held write is applied once, including content on new nodes.
 *   A refused publication writes nothing.
 * - `should restrict restored edge reads to their scope` -- selected structures and properties, without mutation.
 * - `should restore the outer edge read scope after a nested failure` -- nested and exceptional cleanup.
 * - `should keep visible edge properties during restored reads` -- held changes never replace ordinary images.
 * - `restored reads skip unrelated held buffers` checks visits during the retirement callback.
 * - `plain writes defer holding and merge laws` checks initialization and ordinary segment allocation.
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.EntityNotExistException
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.storage.ReferenceEnumerationFixture.Companion.FIXED
import edu.jhu.cobra.commons.graph.storage.ReferenceEnumerationFixture.Companion.REFERENCE
import edu.jhu.cobra.commons.graph.storage.ReferenceEnumerationFixture.Companion.refs
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.IntVal
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

internal class HeldVisibilityTest {
    private lateinit var counted: CountingStorage
    private lateinit var view: InterpretationStorage
    private lateinit var probe: StorageProbe
    private val notices = mutableListOf<RevertNotice>()
    private val references = ReferenceEnumerationFixture()
    private var stored = 0
    private var other = 0

    @BeforeTest
    fun setUp() {
        counted = CountingStorage(createGraphStorage())
        view = InterpretationStorage(counted, ::graphWriteMerge)
        probe = StorageProbe(view, counted, notices)
        stored = view.addNode(named("stored"))
        other = view.addNode(named("other"))
        view.addRevertListener { notices += it }
    }

    private fun named(name: String): Map<String, IValue> = mapOf("name" to StrVal(name))

    private fun raw(name: String): Int = counted.nodeIDs.count { counted.getNodeProperty(it, "name") == StrVal(name) }

    private fun held(writes: () -> Unit): HoldableBuffer =
        view.openBuffer(references).also {
            writes()
            it.hold()
        }

    @Test
    fun rows_childDiscardKeepsTheParentWrites() {
        val a = held { view.addNode(named("x")) }
        val p = view.openBuffer(references)
        view.addNode(named("y"))
        val open = view.openBuffer()
        view.addNode(named("z"))
        open.discard()
        val child = view.openBuffer()
        view.addNode(named("w"))
        child.commit()
        child.discard()

        p.commit()

        assertEquals<List<Any?>>(
            listOf(1, 0, 0, 0, WriteBuffer.State.HELD),
            listOf(raw("y"), raw("z"), raw("w"), raw("x"), a.state),
        )
    }

    @Test
    fun rows_laterOverwriteDoesNotHideAnEarlierReference() {
        var x = 0
        val a = held { x = view.addNode(named("x")) }
        val p = view.openBuffer(references)
        val y = view.addNode(named("y"))
        val child = view.openBuffer()
        view.atomic { view.setNodeProperties(y, mapOf(REFERENCE to refs(x))) }
        child.commit()
        view.atomic { view.setNodeProperties(y, mapOf(REFERENCE to StrVal("none"))) }

        probe.assertRefused("overwrite", Refusal(listOf(a, p), open = p)) { p.commit() }

        view.publish(listOf(a))
        p.commit()
        assertEquals(listOf(1, 1), listOf(raw("x"), raw("y")), "overwrite")
    }

    @Test
    fun rows_heldAddedFixedEdgeIsHiddenFromPlainMutation() {
        var edge = 0
        val a = held { edge = view.addEdge(stored, other, FIXED, mapOf("p" to StrVal("v"))) }
        val plain = view.openBuffer()
        val scope = Refusal(listOf(a, plain))

        probe.assertRejected<EntityNotExistException>("setter", scope) {
            view.atomic { view.setEdgeProperties(edge, mapOf("p" to StrVal("w"))) }
        }
        probe.assertRejected<EntityNotExistException>("deletion", scope) { view.atomic { view.deleteEdge(edge) } }

        assertEquals(false, edge in view.edgeIDs)
        assertEquals(false, view.containsEdge(edge))
        plain.discard()
        view.publish(listOf(a))
        assertEquals(StrVal("v"), view.getEdgeProperty(edge, "p"))
    }

    @Test
    fun `should restrict restored edge reads to their scope`() {
        val buffer = view.openBuffer(references)
        val edge = view.addEdge(stored, other, FIXED, named("held"))
        val hidden = view.addEdge(other, stored, FIXED, named("other"))
        buffer.hold()
        val mutations = counted.mutations

        view.addRevertListener {
            view.withRestoredEdges(setOf(edge)) {
                assertEquals(stored, view.getEdgeStructure(edge).src)
                assertFailsWith<EntityNotExistException> { view.getEdgeStructure(hidden) }
            }
        }
        view.retire(listOf(buffer), listOf(stored))

        assertEquals(mutations, counted.mutations)
        assertFailsWith<EntityNotExistException> { view.getEdgeStructure(edge) }
        assertFailsWith<EntityNotExistException> { view.getEdgeProperty(edge, "name") }
        assertFailsWith<EntityNotExistException> {
            view.withRestoredEdges(setOf(edge)) { view.getEdgeStructure(edge) }
        }
    }

    @Test
    fun `should restore the outer edge read scope after a nested failure`() {
        val buffer = view.openBuffer(references)
        val outer = view.addEdge(stored, other, FIXED, named("outer"))
        val inner = view.addEdge(other, stored, FIXED, named("inner"))
        buffer.hold()

        view.addRevertListener {
            view.withRestoredEdges(setOf(outer)) {
                assertFailsWith<IllegalStateException> {
                    view.withRestoredEdges(setOf(inner)) {
                        error("inner failure")
                    }
                }
                assertEquals(StrVal("outer"), view.getEdgeProperty(outer, "name"))
                throw IllegalArgumentException("outer failure")
            }
        }
        assertFailsWith<IllegalArgumentException> { view.retire(listOf(buffer), listOf(stored)) }

        assertFailsWith<EntityNotExistException> { view.getEdgeProperty(outer, "name") }
        assertFailsWith<EntityNotExistException> {
            view.withRestoredEdges(setOf(outer)) { view.getEdgeProperty(outer, "name") }
        }
    }

    @Test
    fun `should keep visible edge properties during restored reads`() {
        val edge = view.addEdge(stored, other, FIXED, named("base"))
        val parent = view.openBuffer(references)
        val child = view.openBuffer()
        view.atomic { view.setEdgeProperties(edge, named("held")) }
        child.commit()
        parent.hold()
        val actual = mutableListOf<IValue?>()
        view.addRevertListener {
            actual += view.withRestoredEdges(setOf(edge)) { view.getEdgeProperty(edge, "name") }
        }

        view.retire(listOf(child), emptyList())

        assertEquals(listOf<IValue?>(StrVal("base")), actual)
    }

    @Test
    fun rows_publicationReplaysOncePerWrite() {
        var x = 0
        val a =
            held {
                x = view.addNode(named("x"))
                view.addNode(named("w"))
                view.atomic { view.setNodeProperties(stored, mapOf("note" to IntVal(1))) }
            }
        val b = held { view.atomic { view.setNodeProperties(x, named("vB")) } }
        val before = counted.mutations
        val additions = counted.writes
        val updates = counted.nodeUpdates.size
        val existing = counted.nodeIDs.toSet()

        probe.assertRefused("alone", Refusal(listOf(a, b))) { view.publish(listOf(b)) }
        assertEquals(before, counted.mutations)
        view.publish(listOf(a))
        val added = counted.nodeIDs - existing
        assertEquals(additions + 2, counted.writes)
        assertEquals(2, added.size)
        val changes = counted.nodeUpdates.drop(updates)
        assertEquals(added, changes.filter { it in added }.toSet())
        assertEquals(2, changes.count { it in added })
        assertEquals(1, changes.count { it in existing })
        assertEquals(before + 5, counted.mutations)

        view.publish(listOf(b))
        assertEquals(additions + 2, counted.writes)
        assertEquals(updates + 4, counted.nodeUpdates.size)
        assertEquals(before + 6, counted.mutations)
        assertNull(probe.stack.held)
    }

    @Test
    fun `plain writes defer holding and merge laws`() {
        assertNull(probe.merge)
        val plain = view.openBuffer()
        view.addEdge(stored, other, FIXED)
        assertEquals(false, plain is HoldableBuffer)
        assertEquals(listOf(Segment::class.java), plain.segments.map { it.javaClass })
        assertEquals(false to false, view.holdingReady to view.mergeReady)
        plain.commit()
        assertEquals(false to false, view.holdingReady to view.mergeReady)
        assertNull(probe.merge)
        view.openBuffer(references)
        assertEquals(true to true, view.holdingReady to view.mergeReady)
    }

    @Test
    fun `restored reads skip unrelated held buffers`() {
        assertEquals(listOf(0, 0, 0), listOf(2, 4, 8).map(::restoredBufferVisits))
    }

    private fun restoredBufferVisits(count: Int): Int {
        val local = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val source = local.addNode()
        val target = local.addNode()
        val buffers = mutableListOf<HoldableBuffer>()
        val edges = List(count) {
            val buffer = local.openBuffer(references)
            buffers += buffer
            local.addEdge(source, target, FIXED, named("held")).also { buffer.hold() }
        }
        var visits = 0
        local.addRevertListener {
            val registry = checkNotNull(buffers.first().stack.held)
            for (entry in registry.entries.values) {
                countViewReads(entry) { visits++ }
            }
            local.withRestoredEdges(setOf(edges.first())) {
                assertEquals(target, local.getEdgeStructure(edges.first()).dst)
                assertEquals(StrVal("held"), local.getEdgeProperty(edges.first(), "name"))
            }
        }
        local.retire(listOf(buffers.first()), listOf(source))
        return visits
    }
}
