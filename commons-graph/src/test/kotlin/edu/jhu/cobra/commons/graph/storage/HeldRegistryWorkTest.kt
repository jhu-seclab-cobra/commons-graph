/** Held-registry owner lookups and outside-family admission work against the number of unrelated held buffers.
 * - `a drop tests only its own registry entry`: one entry per drop with 1, 2, 4 or 8 held buffers.
 * - `a refresh tests only the segments the retirement touched`: unrelated held buffers add no refresh visit.
 * - `ordinary commit admission enumerates no held payload`: unequal stored edits read the selector set by membership.
 * - `ordinary commit admission still refuses a required edge change`: the membership set holds the named source.
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.storage.ReferenceEnumerationFixture.Companion.refs
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class HeldRegistryWorkTest {
    @Test
    fun `refresh pins only matching open writers and drop keeps projection order`() {
        for (width in listOf(1, 4, 16, 64)) {
            val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
            val codec = ReferenceEnumerationFixture()
            val held = heldBuffers(view, codec, width)
            val target = held[width / 2]
            val id = target.segments.single().nodes.added.keys.single()
            val open = view.openBuffer(codec)
            repeat(width) {
                val child = view.openBuffer()
                view.addNode(emptyMap())
                child.commit()
            }
            view.atomic { view.setNodeProperties(id, mapOf("p" to StrVal("new"))) }
            val before = view.workSnapshot()
            view.retire(listOf(target), listOf(id))
            assertEquals(2L, view.workSnapshot().pinMovedVisits - before.pinMovedVisits)
            assertEquals(StrVal("new"), view.getNodeProperty(id, "p"))
            open.discard()
            target.discard()
            assertEquals(held - target, open.stack.projections.map { it.owner }.toList())
            assertEquals(0, open.stack.segments.size)
        }
    }

    @Test
    fun `discard checks indexed dependencies including a late reference and its withdrawal`() {
        for (count in listOf(0, 1, 2, 4, 8, 64)) {
            val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
            val codec = ReferenceEnumerationFixture()
            val stored = view.addNode(emptyMap())
            val target = view.openBuffer(codec)
            val id = view.addNode(emptyMap())
            view.addNode(mapOf("ref" to refs(id)))
            target.hold()
            heldBuffers(view, codec, count) { mapOf("ref" to refs(stored)) }
            val last = view.openBuffer(codec)
            val owner = view.addNode(mapOf("ref" to refs(id)))
            val before = view.bufferedCounts().held
            val work = target.stack.work
            val decodes = work.payloadReferenceDecodes
            assertFailsWith<IllegalStateException> { target.discard() }
            assertEquals(before, view.bufferedCounts().held)
            assertEquals(WriteBuffer.State.HELD, target.state)
            assertTrue(view.containsNode(id))
            view.atomic { view.setNodeProperties(owner, mapOf("ref" to null)) }
            target.discard()
            assertFalse(view.containsNode(id))
            assertEquals(0L, work.discardSegments)
            assertEquals(decodes, work.payloadReferenceDecodes)
            assertEquals(1L, work.heldDropVisits)
            last.discard()
        }
    }

    @Test
    fun `additions and equal writes inspect no outside families or segments`() {
        for (width in listOf(1, 4, 16, 64)) {
            val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
            val stored = view.addNode(mapOf("p" to StrVal("same")))
            val codec = ReferenceEnumerationFixture()
            heldBuffers(view, codec, width)
            val root = view.openBuffer(codec)
            repeat(width) {
                val child = view.openBuffer()
                view.addNode(emptyMap())
                child.commit()
            }
            view.atomic { view.setNodeProperties(stored, mapOf("p" to StrVal("same"))) }
            root.commit()
            assertEquals(0L, root.stack.work.admissionFamilies)
            assertEquals(0L, root.stack.work.admissionSegments)
            assertEquals(0, codec.fixedCalls)
            assertEquals(2 * width + 1, view.nodeIDs.size)
        }
    }

    @Test
    fun `a drop tests only its own registry entry`() {
        for (count in listOf(1, 2, 4, 8)) {
            val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
            val codec = ReferenceEnumerationFixture()
            val held = heldBuffers(view, codec, count)
            for (buffer in listOf(held.last(), held.first()).distinct()) {
                val before = view.workSnapshot().heldDropVisits
                buffer.discard()
                assertEquals(1L, view.workSnapshot().heldDropVisits - before, "drop visits with $count held buffers")
            }
        }
    }

    @Test
    fun `a refresh tests only the segments the retirement touched`() {
        for (count in listOf(1, 2, 4, 8)) {
            val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
            val codec = ReferenceEnumerationFixture()
            val unrelated = heldBuffers(view, codec, count)
            val target = view.openBuffer(codec)
            val kept = view.addNode(emptyMap())
            val dropped = view.addNode(emptyMap())
            target.hold()
            val before = view.workSnapshot()
            assertEquals(emptyList(), view.retire(listOf(target), listOf(kept)))
            val visits = view.workSnapshot().heldRefreshVisits - before.heldRefreshVisits
            assertEquals(1L, visits, "refresh visits with $count unrelated held buffers")
            assertEquals(0L, view.workSnapshot().heldDropVisits - before.heldDropVisits)
            assertTrue(view.containsNode(kept))
            assertFalse(view.containsNode(dropped), "the rebuilt projection omits the unreached node")
            unrelated.forEach { assertTrue(view.containsNode(it.segments.single().nodes.added.keys.single())) }
        }
    }

    @Test
    fun `ordinary commit admission enumerates no held payload`() {
        for (count in listOf(1, 2, 4, 8)) {
            val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
            val first = view.addNode(mapOf("p" to StrVal("v0")))
            val second = view.addNode(mapOf("p" to StrVal("v0")))
            val codec = ReferenceEnumerationFixture()
            heldBuffers(view, codec, count) { mapOf(ReferenceEnumerationFixture.REFERENCE to refs(first, second)) }
            val buffer = view.openBuffer(codec)
            view.atomic { view.setNodeProperties(first, mapOf("p" to StrVal("v1"))) }
            val child = view.openBuffer()
            view.addNode(emptyMap())
            child.commit()
            view.atomic { view.setNodeProperties(second, mapOf("p" to StrVal("v1"))) }
            val before = view.workSnapshot().payloadReferenceDecodes
            buffer.commit()
            assertEquals(0L, view.workSnapshot().payloadReferenceDecodes - before, "admission decodes with $count held buffers")
            assertEquals(StrVal("v1"), view.getNodeProperties(second)["p"])
            assertEquals(2 * count, codec.selections.size, "each unequal record asks each held family's codec once")
            assertEquals(2L * count, buffer.stack.work.admissionFamilies)
            assertEquals(2L * count, buffer.stack.work.admissionSegments)
        }
    }

    @Test
    fun `ordinary commit admission still refuses a required edge change`() {
        for (count in listOf(1, 2, 4)) {
            val base = createGraphStorage()
            val view = InterpretationStorage(base, ::graphWriteMerge)
            val source = view.addNode(emptyMap())
            val target = view.addNode(emptyMap())
            val edge = view.addEdge(source, target, ReferenceEnumerationFixture.FIXED, mapOf("p" to StrVal("v0")))
            val codec = ReferenceEnumerationFixture()
            heldBuffers(view, codec, count)
            val relying = view.openBuffer(codec)
            view.addNode(mapOf(ReferenceEnumerationFixture.REFERENCE to refs(source)))
            relying.hold()
            val buffer = view.openBuffer(codec)
            view.atomic { view.setEdgeProperties(edge, mapOf("p" to StrVal("v1"))) }
            assertFailsWith<IllegalStateException> { buffer.commit() }
            assertEquals(StrVal("v0"), base.getEdgeProperty(edge, "p"))
            assertTrue(codec.selections.any { (_, retained) -> source in retained })
            buffer.discard()
        }
    }

    // Holds [count] buffers of [codec], each adding one node with the properties [properties] gives.
    private fun heldBuffers(
        view: InterpretationStorage,
        codec: ReferenceEnumerationFixture,
        count: Int,
        properties: () -> Map<String, IValue> = ::emptyMap,
    ): List<HoldableBuffer> =
        (0 until count).map {
            view.openBuffer(codec).also { buffer ->
                view.addNode(properties())
                buffer.hold()
            }
        }
}
