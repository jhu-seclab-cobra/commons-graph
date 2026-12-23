/**
 * A run of property reads of one edge through an interpretation view.
 * - `a run resolves the tag of the edge once where single reads resolve it per name` counts structure reads of the
 *   underlying storage and checks that a reader nobody calls reads nothing.
 * - `a run returns the single reads of stored, anchored, buffered and deleted edges` compares both forms, values
 *   and exceptions, through a freeze, an active family anchor, an open buffer and its discard.
 * - `a run inside a restored-edge read scope reads the restored image` reads a retired edge from its listener.
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.strVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

internal class EdgePropertyRunTest {
    private val families = EdgePropertyFamilies("call", "input:", "members")
    private val names = listOf("members", "input:A", "input:B", "certainty", "missing")
    private val row = mapOf("members" to "A".strVal, "input:A" to "a".strVal, "certainty" to "fixed".strVal)

    @Test
    fun `a run resolves the tag of the edge once where single reads resolve it per name`() {
        val base = createGraphStorage()
        var structureReads = 0
        val counted =
            object : LayeredContentStorage by base {
                override fun getEdgeStructure(id: Int): IStorage.EdgeStructure =
                    base.getEdgeStructure(id).also { structureReads++ }
            }
        val view = InterpretationStorage(counted, ::graphWriteMerge)
        view.bindPropertyFamilies(families)
        val id = view.addEdge(view.addNode(), view.addNode(), "plain", row)

        structureReads = 0
        val single = names.map { view.getEdgeProperty(id, it) }
        val singleReads = structureReads
        structureReads = 0
        val run = view.edgeProperties(id)
        val unreadReads = structureReads
        val together = names.map(run)

        assertEquals(single, together)
        assertEquals(listOf(names.size, 0, 1), listOf(singleReads, unreadReads, structureReads))
    }

    @Test
    fun `a run returns the single reads of stored, anchored, buffered and deleted edges`() {
        val base = createGraphStorage()
        val view = InterpretationStorage(base, ::graphWriteMerge)
        view.bindPropertyFamilies(families)
        val call = view.addEdge(view.addNode(), view.addNode(), "call", row)
        val plain = view.addEdge(view.addNode(), view.addNode(), "plain", row)
        assertSameReads(view, call, plain)
        assertEquals("a".strVal, view.edgeProperties(call)("input:A"))

        base.freeze()
        view.atomic { view.setEdgeProperties(call, mapOf("members" to "B".strVal, "input:B" to "b".strVal)) }
        assertSameReads(view, call, plain)
        // The active anchor of the family hides the frozen member.
        assertNull(view.edgeProperties(call)("input:A"))
        assertEquals("a".strVal, view.edgeProperties(plain)("input:A"))

        val buffer = view.openBuffer()
        view.atomic { view.setEdgeProperties(plain, mapOf("certainty" to "dynamic".strVal)) }
        val added = view.addEdge(view.addNode(), view.addNode(), "call", row)
        assertSameReads(view, call, plain, added)
        assertEquals("dynamic".strVal, view.edgeProperties(plain)("certainty"))
        view.atomic { view.deleteEdge(call) }
        assertSameReads(view, call, plain, added)

        buffer.discard()
        assertSameReads(view, call, plain)
        assertEquals("fixed".strVal, view.edgeProperties(plain)("certainty"))
    }

    @Test
    fun `a run inside a restored-edge read scope reads the restored image`() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val destination = view.addNode()

        fun family(): Pair<HoldableBuffer, Int> {
            val root = view.openBuffer(ReferenceEnumerationFixture())
            val edge = view.addEdge(view.addNode(), destination, "scope", row)
            return root to edge
        }
        val (first, _) = family()
        first.hold()
        val (middle, middleEdge) = family()
        val child = view.openBuffer()
        view.atomic { view.deleteEdge(middleEdge) }
        child.commit()
        middle.hold()
        val (last, _) = family()
        last.hold()
        val restored = ArrayList<IValue?>()
        view.addRevertListener {
            view.withRestoredEdges(setOf(middleEdge)) {
                assertSameReads(view, middleEdge)
                restored += view.edgeProperties(middleEdge)("certainty")
            }
        }

        view.retire(listOf(child), emptyList())

        assertEquals(listOf<IValue?>("fixed".strVal), restored)
    }

    // The values the single reads and one run give for every name, an exception by its class.
    private fun assertSameReads(
        view: InterpretationStorage,
        vararg ids: Int,
    ) {
        for (id in ids) {
            val single = outcomes { view.getEdgeProperty(id, it) }
            assertEquals(single, outcomes(view.edgeProperties(id)), "edge $id")
        }
    }

    private fun outcomes(read: (String) -> IValue?): List<Any?> = names.map { name -> runCatching { read(name) }.getOrElse { it::class } }
}
