/** Storage work units, without a mechanism change.
 * - `payload decode counts follow lazy consumption and eager codec results`: count returned reference IDs once.
 * - `retirement counts selected original state`: root preparation and retirement use indexed outside membership.
 * - `retirement decode count includes each engine codec owner`:
 *   three live decode sites; metadata consumes captured IDs.
 * - `invalid buffer state starts no retirement`: validation failure precedes the retirement counter.
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

internal class StorageWorkTest {
    @Test
    fun `flush work separates input length from replaced and emitted references`() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val stored = view.addNode(emptyMap())
        var input = 0
        var emitted = 0
        val codec = object : ReferenceEnumeration by ReferenceEnumerationFixture() {
            override fun inContent(name: String, value: PropertyValue): Collection<Int> {
                val text = (value.snapshot() as StrVal).core
                input += text.length
                return List(text.count { it == 'r' }) { stored }.also { emitted += it.size }
            }
        }
        val buffer = view.openBuffer(codec)
        val node = view.addNode(emptyMap())
        view.flushPendingReferences()
        var prior = 0
        for (width in listOf(1, 4, 16, 64)) {
            for (text in listOf("x".repeat(width), "r".repeat(width), "r".repeat(2))) {
                view.atomic { view.setNodeProperties(node, mapOf("p" to StrVal(text))) }
                val count = text.count { it == 'r' }
                val before = view.workSnapshot().retirementIndexMaintenance
                val size = input
                val references = emitted
                view.flushPendingReferences()
                view.flushPendingReferences()
                assertEquals(text.length, input - size)
                assertEquals(count, emitted - references)
                assertEquals(1L + prior + 2 * count, view.workSnapshot().retirementIndexMaintenance - before)
                prior = count
            }
        }
        buffer.discard()
    }

    @Test
    fun `payload decode counts follow lazy consumption and eager codec results`() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val first = view.addNode(emptyMap())
        val second = view.addNode(emptyMap())
        val codec = ReferenceEnumerationFixture()
        val buffer = view.openBuffer(codec)
        try {
            val references = ReferenceEnumerationFixture.refs(first, second)
            view.addNode(mapOf(ReferenceEnumerationFixture.REFERENCE to references))
            val before = view.workSnapshot().payloadReferenceDecodes
            val payload = buffer.segments.single().payloadReferences()
            assertEquals(before, view.workSnapshot().payloadReferenceDecodes)
            assertEquals(listOf(first), payload.take(1).toList())
            assertEquals(2L, view.workSnapshot().payloadReferenceDecodes - before, "the codec eagerly returned two IDs")
            assertEquals(listOf(first, second), payload.toList())
            assertEquals(4L, view.workSnapshot().payloadReferenceDecodes - before, "a second enumeration decodes again")
        } finally {
            buffer.discard()
        }
    }

    @Test
    fun `retirement counts selected original state`() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val stored = view.addNode(emptyMap())
        val codec = ReferenceEnumerationFixture()
        val outside = view.openBuffer(codec)
        view.addNode(mapOf(ReferenceEnumerationFixture.REFERENCE to ReferenceEnumerationFixture.refs(stored)))
        outside.hold()
        val target = view.openBuffer(codec)
        view.addNode(emptyMap())
        target.hold()
        val before = view.workSnapshot()
        val roots = view.retainedNames(listOf(target))
        assertEquals(setOf(stored), roots)
        view.retire(listOf(target), roots)
        assertEquals(1L, view.workSnapshot().retirements - before.retirements)
        assertTrue(view.workSnapshot().retainedSegmentsVisited > before.retainedSegmentsVisited)
        assertEquals(0L, view.workSnapshot().payloadReferenceDecodes - before.payloadReferenceDecodes)
        assertTrue(view.workSnapshot().retirementIndexMaintenance > 0)
        assertEquals(1L, view.workSnapshot().heldDropVisits - before.heldDropVisits, "the drop finds its entry by its buffer")
        assertEquals(1L, view.workSnapshot().heldRefreshVisits - before.heldRefreshVisits, "one touched segment, no entry scan")
        assertEquals(0L, view.workSnapshot().pinMovedVisits - before.pinMovedVisits)
        outside.discard()
    }

    @Test
    fun `retirement decode count includes each engine codec owner`() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val tags = mutableMapOf<String, Collection<Int>>()
        val codec = ReferenceEnumerationFixture(tagNames = tags)
        val buffer = view.openBuffer(codec)
        val child = view.addNode(emptyMap())
        val root = view.addNode(mapOf("ref" to ReferenceEnumerationFixture.refs(child)))
        tags["fixed"] = listOf(child)
        view.addEdge(root, child, "fixed", mapOf("ref" to ReferenceEnumerationFixture.refs(child)))
        view.setMeta("meta_ref", ReferenceEnumerationFixture.refs(root))
        buffer.hold()
        val before = view.workSnapshot()
        view.retire(listOf(buffer), listOf(root))
        assertEquals(3L, view.workSnapshot().retirementPayloadReferenceDecodes - before.retirementPayloadReferenceDecodes)
        assertEquals(4L, view.workSnapshot().payloadReferenceDecodes - before.payloadReferenceDecodes)
        assertEquals(1, codec.metaCalls, "retirement reuses the metadata capture made at hold")
        assertEquals(0L, before.retirementPayloadReferenceDecodes, "index preparation is a different owner")
    }

    @Test
    fun `invalid buffer state starts no retirement`() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val buffer = view.openBuffer(ReferenceEnumerationFixture())
        try {
            val before = view.workSnapshot()
            assertFailsWith<IllegalStateException> { view.retire(listOf(buffer), emptyList()) }
            assertEquals(before.retirements, view.workSnapshot().retirements)
            assertEquals(before.retainedSegmentsVisited, view.workSnapshot().retainedSegmentsVisited)
            assertEquals(before.payloadReferenceDecodes, view.workSnapshot().payloadReferenceDecodes)
        } finally {
            buffer.discard()
        }
    }
}
