/**
 * Tests of how long the writes of a superseded evaluation stay in the [InterpretationStorage]: selective retirement of
 * held buffers and of buffers committed into an open parent, below the graphs.
 *
 * - `retire_keepsReachableAllocationsAndFixedContent` -- a retired buffer keeps the allocation a root reaches and the
 *   fixed edge of a kept source, and drops the other allocations and the semantic edge
 * - `retire_followsPayloadReferencesOfStructuredValues` -- references inside a nested list property keep their node
 * - `retire_returnsTheBuffersLeftEmpty` -- a buffer with nothing left is released and returned
 * - `retire_keepsTheRetainedChildOfAReleasedParent` -- a parent with no own write stays held for its retained child
 * - `retire_dropsChangesToStoredEntities` -- changes to and deletions of stored entities leave with the evaluation
 * - `retire_refusesToDropAnAllocationAnotherWriteReaches` -- a dropped allocation another buffer refers to stops the
 *   retirement before any change
 * - `retire_refusesToDropAnAllocationAPayloadNames` -- a dropped allocation a retained property value names stops the
 *   retirement before any change
 * - `retainedNames_namesWhatTheOtherRetainedWritesReach` -- the nodes a write outside the superseded buffers changes,
 *   ends an edge at or names in a payload are returned, and an allocation no such write reaches is not
 * - `retire_keepsTheAllocationsRetainedNamesReturns` -- with those nodes as roots the retirement keeps the allocations
 *   the other writes reach and drops the rest without a refusal
 * - `retire_keepsAStoredEdgeHiddenWhileAnyHeldBufferWritesIt` -- of two held buffers deleting one stored edge,
 *   retiring one leaves the edge shown and the other buffer held; releasing the other leaves it shown
 * - `retire_liveRootKeepsOneOfRepeatedAllocations` -- of three evaluations allocating one value, a live root keeps one
 * - `cost_enumerationQuestionsPerStage` -- writing asks none; holding captures original references and supplied
 *   reads add none; retirement reads captured original metadata and decodes final properties/types, and publication
 *   enumerates final writers
 * - `retire_keepsLateFixedRecordFromAnotherAllocator` -- a fixed edge from a node another held buffer allocated stays
 *   with its target while the source stays retained
 * - `retire_selectorSeesAllocationsOutsideSupersededSubset` -- the selector receives the allocations retained outside
 *   the retired buffers, whether or not a root names them
 * - `retire_selectsWholeRecordsWithEqualTypesDifferently` -- of two edges of one type the selector keeps the one whose
 *   content it requires, in either candidate order
 * - `retire_reconsidersSelectionUntilReferencesStabilize` -- a record refused in one round is selected in a later
 *   round once the references of an earlier selection grew the retained set
 * - `retire_dropsSemanticEffectsWithRetainedEndpoints` -- a semantic edge between two retained allocations leaves the
 *   view while the required creation edge stays
 * - `cost_selectorAndFixedContentInspectionCountsReachedWork` -- the selector rounds, questions and retained sets of
 *   a retirement
 * - `commit_refusesAPayloadNamingAnUnpublishedHeldNode` -- an outermost commit whose node property, edge property,
 *   edge type or metadata value names a node a held buffer added is refused, direct or through a committed child,
 *   with an explicit or an inherited codec, and every write stays private
 * - `commit_executedPayloadReferencesSurviveALaterDeletion` -- a later deletion of a payload an earlier record wrote
 *   leaves the refusal in all five locations
 * - `discard_refusesWhileAnOpenWriteNamesTheNodeByPayload` -- releasing a held allocator is refused while an open
 *   buffer's value names its node
 * - `commit_leavesIndependentFamiliesAndVisibilityAlone` -- an independent buffer with a committed child commits its
 *   own writes in order while another stays held and visible
 * - `retire_keepsMetadataWhoseReferencesSurvive` -- a metadata write stays while the buffer retains a write and the
 *   nodes it names survive
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.storage.IStorage.EdgeStructure
import edu.jhu.cobra.commons.graph.storage.ReferenceEnumerationFixture.Companion.FIXED
import edu.jhu.cobra.commons.graph.storage.ReferenceEnumerationFixture.Companion.META_REFERENCE
import edu.jhu.cobra.commons.graph.storage.ReferenceEnumerationFixture.Companion.REFERENCE
import edu.jhu.cobra.commons.graph.storage.ReferenceEnumerationFixture.Companion.SEMANTIC
import edu.jhu.cobra.commons.graph.storage.ReferenceEnumerationFixture.Companion.refs
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.IntVal
import edu.jhu.cobra.commons.value.ListVal
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class BufferProtectionLifetimeTest {
    private lateinit var base: LayeredContentStorage
    private lateinit var view: InterpretationStorage
    private val notices = mutableListOf<RevertNotice>()
    private val references = ReferenceEnumerationFixture(metaNames = setOf(META_REFERENCE, "live_ref"))
    private var stored = 0
    private lateinit var probe: StorageProbe

    private fun alloc(
        name: String,
        vararg refersTo: Int,
    ): Int {
        val properties = mutableMapOf<String, IValue>("name" to StrVal(name))
        if (refersTo.isNotEmpty()) properties[REFERENCE] = refs(*refersTo)
        return view.addNode(properties)
    }

    private fun ids(
        nodes: Set<Int> = emptySet(),
        edges: Set<Int> = emptySet(),
    ) = StorageEntityIds(nodes, edges)

    private fun names(): Set<String> =
        view.nodeIDs.mapNotNullTo(HashSet()) { (view.getNodeProperty(it, "name") as? StrVal)?.core }

    @BeforeTest
    fun setUp() {
        base = createGraphStorage()
        view = InterpretationStorage(base, ::graphWriteMerge)
        stored = view.addNode(mapOf("name" to StrVal("stored")))
        view.addRevertListener { notices += it }
        probe = StorageProbe(view, base, notices)
    }

    @Test
    fun retire_keepsReachableAllocationsAndFixedContent() {
        val buffer = view.openBuffer(references)
        val root = alloc("root")
        val kept = alloc("kept")
        val dropped = alloc("dropped")
        val fixed = view.addEdge(root, kept, FIXED, emptyMap())
        val semantic = view.addEdge(root, dropped, SEMANTIC, emptyMap())
        view.atomic { view.setNodeProperties(root, mapOf(REFERENCE to refs(kept))) }
        buffer.hold()
        notices.clear()

        val emptied = view.retire(listOf(buffer), listOf(root))

        val expected =
            RevertNotice(
                removed = ids(setOf(dropped), setOf(semantic)),
                restored = ids(setOf(root, kept), setOf(fixed)),
                edgeStructuresBefore =
                    mapOf(
                        fixed to EdgeStructure(root, kept, FIXED),
                        semantic to EdgeStructure(root, dropped, SEMANTIC),
                    ),
            )
        assertEquals<Triple<Any?, Any?, Any?>>(
            Triple(emptyList<WriteBuffer>(), setOf("root", "kept", "stored"), expected),
            Triple(emptied, names(), notices.single()),
        )
        assertEquals(
            listOf(true, false),
            listOf(view.supplied.containsEdge(fixed).value, view.supplied.containsEdge(semantic).value),
        )
    }

    @Test
    fun retire_followsPayloadReferencesOfStructuredValues() {
        val buffer = view.openBuffer(references)
        val deep = alloc("deep")
        val element = alloc("element")
        val unused = alloc("unused")
        val table =
            view.addNode(
                mapOf(
                    "name" to StrVal("table"),
                    REFERENCE to ListVal(listOf(IntVal(element.toLong()), ListVal(listOf(IntVal(deep.toLong()))))),
                ),
            )
        buffer.hold()

        view.retire(listOf(buffer), listOf(table))

        assertEquals(setOf("table", "element", "deep", "stored"), names())
        assertTrue(references.propertyCalls > 0)
        assertFalse(view.containsNode(unused))
    }

    @Test
    fun retire_returnsTheBuffersLeftEmpty() {
        val outer = view.openBuffer(references)
        alloc("lost")
        outer.hold()
        val parent = view.openBuffer(references)
        val child = view.openBuffer(references)
        val childLost = alloc("childLost")
        child.commit()

        val emptied = view.retire(listOf(outer, child), emptyList())

        val discarded = listOf(WriteBuffer.State.DISCARDED, WriteBuffer.State.DISCARDED)
        assertEquals<Triple<Any?, Any?, Any?>>(
            Triple(setOf(outer, child), discarded, setOf("stored")),
            Triple(emptied.toSet(), listOf(outer.state, child.state), names()),
        )
        assertFalse(view.containsNode(childLost))
        parent.discard()
    }

    @Test
    fun retire_keepsTheRetainedChildOfAReleasedParent() {
        val outer = view.openBuffer(references)
        val inner = view.openBuffer(references)
        val live = alloc("live")
        alloc("dead")
        inner.commit()
        outer.hold()

        val emptied = view.retire(listOf(outer), listOf(live))

        assertEquals<List<Any?>>(
            listOf(emptyList<WriteBuffer>(), WriteBuffer.State.HELD, setOf("live", "stored"), inner),
            listOf(emptied, outer.state, names(), view.nodeSupplier(live)),
        )
    }

    @Test
    fun retire_dropsChangesToStoredEntities() {
        val other = view.addNode(mapOf("name" to StrVal("other")))
        val link = view.addEdge(stored, other, "link", mapOf("p" to StrVal("base")))
        val buffer = view.openBuffer(references)
        view.atomic { view.setNodeProperties(stored, mapOf("name" to StrVal("changed"))) }
        view.atomic { view.setEdgeProperties(link, mapOf("p" to StrVal("changed"))) }
        view.atomic { view.deleteEdge(link) }
        buffer.hold()
        notices.clear()

        val emptied = view.retire(listOf(buffer), emptyList())

        val expected =
            RevertNotice(ids(), ids(setOf(stored), setOf(link)), mapOf(link to EdgeStructure(stored, other, "link")))
        assertEquals<Triple<Any?, Any?, Any?>>(
            Triple(listOf(buffer), expected, StrVal("base")),
            Triple(emptied, notices.single(), view.getEdgeProperty(link, "p")),
        )
    }

    @Test
    fun retire_refusesToDropAnAllocationAnotherWriteReaches() {
        val buffer = view.openBuffer(references)
        val target = alloc("target")
        buffer.hold()
        val later = view.openBuffer(references)
        view.addEdge(view.addNode(mapOf("name" to StrVal("later"))), target, SEMANTIC, emptyMap())
        notices.clear()

        probe.assertRefused("retire", Refusal(listOf(buffer, later))) {
            view.retire(listOf(buffer), emptyList())
        }

        assertEquals<List<Any?>>(
            listOf(true, WriteBuffer.State.HELD, emptyList<RevertNotice>()),
            listOf(view.containsNode(target), buffer.state, notices),
        )
        later.discard()
    }

    @Test
    fun retire_refusesToDropAnAllocationAPayloadNames() {
        val buffer = view.openBuffer(references)
        val target = alloc("target")
        buffer.hold()
        val naming = view.openBuffer(references)
        alloc("naming", target)
        naming.hold()
        notices.clear()

        probe.assertRefused("retire", Refusal(listOf(buffer, naming))) {
            view.retire(listOf(buffer), emptyList())
        }

        assertEquals<List<Any?>>(
            listOf(true, WriteBuffer.State.HELD, emptyList<RevertNotice>()),
            listOf(view.containsNode(target), buffer.state, notices),
        )
    }

    private fun supersededWithOutsideNames(): Pair<HoldableBuffer, List<Int>> {
        val buffer = view.openBuffer(references)
        val allocations = listOf(alloc("edgeTarget"), alloc("payloadTarget"), alloc("changed"), alloc("dropped"))
        buffer.hold()
        val other = view.openBuffer(references)
        view.addEdge(alloc("later"), allocations[0], SEMANTIC, emptyMap())
        alloc("naming", allocations[1])
        view.atomic { view.setNodeProperties(allocations[2], mapOf("p" to StrVal("other"))) }
        other.hold()
        notices.clear()
        return buffer to allocations
    }

    @Test
    fun retainedNames_namesWhatTheOtherRetainedWritesReach() {
        val (buffer, allocations) = supersededWithOutsideNames()

        val named = view.retainedNames(listOf(buffer))

        assertEquals(allocations.take(3), allocations.filter { it in named })
    }

    @Test
    fun retire_keepsTheAllocationsRetainedNamesReturns() {
        val (buffer, _) = supersededWithOutsideNames()

        view.retire(listOf(buffer), view.retainedNames(listOf(buffer)))

        assertEquals(
            setOf("stored", "edgeTarget", "payloadTarget", "changed", "later", "naming"),
            names(),
        )
    }

    @Test
    fun retire_keepsAStoredEdgeHiddenWhileAnyHeldBufferWritesIt() {
        val edge = view.addEdge(stored, view.addNode(mapOf("name" to StrVal("end"))), SEMANTIC, emptyMap())
        val first = view.openBuffer(references)
        view.atomic { view.deleteEdge(edge) }
        first.hold()
        val second = view.openBuffer(references)
        view.atomic { view.deleteEdge(edge) }
        second.hold()
        val deleter = view.openBuffer(references)
        view.atomic { view.deleteEdge(edge) }
        deleter.hold()

        view.retire(listOf(first), emptyList())

        assertEquals(
            listOf(true, WriteBuffer.State.DISCARDED, WriteBuffer.State.HELD),
            listOf(view.containsEdge(edge), first.state, second.state),
        )
        probe.assertRefused("third deleter", Refusal(listOf(first, second, deleter))) { view.publish(listOf(deleter)) }
        assertEquals(true, base.containsEdge(edge))
        second.discard()
        assertEquals(true, view.containsEdge(edge))
        view.publish(listOf(deleter))
        assertEquals(false, base.containsEdge(edge))
    }

    @Test
    fun retire_liveRootKeepsOneOfRepeatedAllocations() {
        val component = view.openBuffer(references)
        val evaluations = List(3) {
            view.openBuffer(references).also {
                alloc("ax")
                it.commit()
            }
        }
        val kept = view.nodeIDs.filter { view.getNodeProperty(it, "name") == StrVal("ax") }.toList()
        component.hold()

        val emptied = view.retire(evaluations.take(2), listOf(kept[1]))

        assertEquals<List<Any?>>(
            listOf(listOf(evaluations[0]), 2, evaluations[1]),
            listOf(
                emptied,
                view.nodeIDs.count { view.getNodeProperty(it, "name") == StrVal("ax") },
                view.nodeSupplier(kept[1]),
            ),
        )
    }

    @Test
    fun retire_keepsLateFixedRecordFromAnotherAllocator() {
        val first = view.openBuffer(references)
        val root = alloc("root")
        first.hold()
        val later = view.openBuffer(references)
        val child = alloc("child")
        val edge = view.addEdge(root, child, FIXED, emptyMap())
        later.hold()

        val emptied = view.retire(listOf(later), listOf(root))

        val held = WriteBuffer.State.HELD
        val kept = listOf(view.containsNode(root), view.containsNode(child), view.supplied.containsEdge(edge).value)
        val suppliers = listOf(view.nodeSupplier(root), view.nodeSupplier(child))
        val structure = view.supplied.edgeStructure(edge).value to view.supplied.containsEdge(edge).suppliers
        assertEquals<List<Any?>>(
            listOf(emptyList<WriteBuffer>(), listOf(held, held), listOf(true, true, true), listOf(first, later)),
            listOf(emptied, listOf(first.state, later.state), kept, suppliers),
        )
        assertEquals(EdgeStructure(root, child, FIXED) to setOf(later), structure)
    }

    @Test
    fun retire_selectorSeesAllocationsOutsideSupersededSubset() {
        val first = view.openBuffer(references)
        val root = alloc("root")
        val unrelated = alloc("unrelated")
        first.hold()
        val later = view.openBuffer(references)
        val child = alloc("child")
        view.addEdge(root, child, FIXED, emptyMap())
        later.hold()

        view.retire(listOf(later), emptyList())

        assertEquals<List<Any?>>(
            listOf(setOf(root, unrelated), true),
            listOf(references.selections.single { it.first is EdgeRecord }.second, view.containsNode(child)),
        )
    }

    @Test
    fun retire_selectsWholeRecordsWithEqualTypesDifferently() {
        for (reversed in listOf(false, true)) {
            setUp()
            val keep = mapOf("keep" to StrVal("yes"))
            val drop = mapOf("keep" to StrVal("no"))
            val selecting =
                ReferenceEnumerationFixture(
                    selector = { record, retained ->
                        record is EdgeRecord && record.src in retained && record.properties["keep"] == StrVal("yes")
                    },
                )
            val buffer = view.openBuffer(selecting)
            val root = alloc("root")
            val wanted = alloc("wanted")
            val unwanted = alloc("unwanted")
            val edges = listOf(wanted to keep, unwanted to drop).let { if (reversed) it.asReversed() else it }
            val ids =
                edges.associate { (target, properties) ->
                    target to view.addEdge(root, target, "link", properties)
                }
            buffer.hold()

            view.retire(listOf(buffer), listOf(root))

            assertEquals<List<Any?>>(
                listOf(true, false, true, false),
                listOf(
                    view.containsNode(wanted),
                    view.containsNode(unwanted),
                    view.supplied.containsEdge(ids.getValue(wanted)).value,
                    view.supplied.containsEdge(ids.getValue(unwanted)).value,
                ),
                "reversed=$reversed",
            )
        }
    }

    @Test
    fun retire_reconsidersSelectionUntilReferencesStabilize() {
        val chain = chainedSelection()

        view.retire(listOf(chain.buffer), listOf(chain.root))

        val rounds = references.selections.filter { (record, _) -> record is EdgeRecord && record.src == chain.second }
        assertEquals<List<Any?>>(
            listOf(true, true, true, true, listOf(false, true)),
            listOf(
                view.containsNode(chain.second),
                view.containsNode(chain.third),
                view.supplied.containsEdge(chain.early).value,
                view.supplied.containsEdge(chain.late).value,
                rounds.map { (_, retained) -> chain.second in retained },
            ),
        )
    }

    // A root with a fixed edge to a first node, which names a second node by payload; the second node has a fixed edge
    // to a third. The late edge is written first, so the first round refuses it.
    private class Chain(
        val buffer: HoldableBuffer,
        val root: Int,
        val second: Int,
        val third: Int,
        val early: Int,
        val late: Int,
    )

    private fun chainedSelection(): Chain {
        val buffer = view.openBuffer(references)
        val root = alloc("root")
        val second = alloc("second")
        val third = alloc("third")
        val first = alloc("first", second)
        val late = view.addEdge(second, third, FIXED, emptyMap())
        val early = view.addEdge(root, first, FIXED, emptyMap())
        buffer.hold()
        return Chain(buffer, root, second, third, early, late)
    }

    @Test
    fun retire_dropsSemanticEffectsWithRetainedEndpoints() {
        val buffer = view.openBuffer(references)
        val root = alloc("root")
        val kept = alloc("kept")
        val fixed = view.addEdge(root, kept, FIXED, emptyMap())
        val semantic = view.addEdge(root, kept, SEMANTIC, emptyMap())
        view.atomic { view.setNodeProperties(stored, mapOf("name" to StrVal("renamed"))) }
        buffer.hold()
        notices.clear()

        view.retire(listOf(buffer), listOf(root))

        assertEquals<List<Any?>>(
            listOf(true, true, true, false, StrVal("stored"), setOf(semantic)),
            listOf(
                view.containsNode(root),
                view.containsNode(kept),
                view.supplied.containsEdge(fixed).value,
                view.supplied.containsEdge(semantic).value,
                view.getNodeProperty(stored, "name"),
                notices.single().removed.edges,
            ),
        )
    }

    @Test
    fun cost_selectorAndFixedContentInspectionCountsReachedWork() {
        val chain = chainedSelection()
        val before = asked()

        view.retire(listOf(chain.buffer), listOf(chain.root))

        // Round 1 asks the five unmarked creation records, both fixed edges and the three other nodes, and keeps the
        // edge at the root; its reference grows the retained set; round 2 asks the refused edge and the one node
        // still unmarked, and keeps the edge; nothing is left to ask. The enumeration is asked once per property
        // value of each of the four marked nodes, and once per type of each of the two kept edges.
        assertEquals<List<Any?>>(
            listOf(listOf(5, 0, 2, 7), 7),
            listOf(asked().zip(before) { total, earlier -> total - earlier }, references.selections.size),
        )
    }

    @Test
    fun retire_keepsMetadataWhoseReferencesSurvive() {
        val parent = view.openBuffer(references)
        val child = view.openBuffer(references)
        val live = alloc("live")
        val dead = alloc("dead")
        view.setMeta("counter", IntVal(7))
        view.setMeta(META_REFERENCE, refs(dead))
        view.setMeta("live_ref", refs(live))
        child.commit()

        view.retire(listOf(child), listOf(live))

        assertEquals<List<Any?>>(
            listOf(IntVal(7), null, refs(live)),
            listOf(view.getMeta("counter"), view.getMeta(META_REFERENCE), view.getMeta("live_ref")),
        )
        parent.discard()
    }

    private fun asked(): List<Int> =
        listOf(references.propertyCalls, references.metaCalls, references.tagCalls, references.fixedCalls)

    // The questions the runtime puts to the enumeration of a holdable buffer, per stage. Plain buffers have no enumeration.
    @Test
    fun cost_enumerationQuestionsPerStage() {
        val buffer = view.openBuffer(references)
        val root = alloc("root")
        val kept = alloc("kept")
        val lost = alloc("lost", kept)
        view.addEdge(root, kept, FIXED, mapOf("name" to StrVal("fixed")))
        view.addEdge(root, lost, SEMANTIC, mapOf("name" to StrVal("semantic")))
        view.atomic { view.setNodeProperties(stored, mapOf("name" to StrVal("renamed"))) }
        view.setMeta(META_REFERENCE, refs(root))
        val writing = asked()
        buffer.hold()
        val holding = asked()
        view.supplied.nodeContents(root)
        view.supplied.outgoingEdges(root)
        val reading = asked()
        view.retire(listOf(buffer), listOf(root))
        val retiring = asked()
        view.publish(listOf(buffer))
        val publishing = asked()

        val none = listOf(0, 0, 0, 0)
        assertEquals<List<Any?>>(
            listOf(none, listOf(7, 1, 2, 0), listOf(7, 1, 2, 0),
                listOf(10, 1, 3, 6), listOf(3, 1, 1, 0)),
            listOf(
                writing,
                holding,
                reading,
                retiring,
                publishing.zip(retiring) { total, before -> total - before },
            ),
        )
    }

    private fun named(name: String): Map<String, IValue> = mapOf("name" to StrVal(name))

    // The count of storage nodes named [name]: what an outermost commit or a publication wrote.
    private fun raw(name: String): Int = base.nodeIDs.count { base.getNodeProperty(it, "name") == StrVal(name) }

    private fun rawId(name: String): Int = base.nodeIDs.single { base.getNodeProperty(it, "name") == StrVal(name) }

    private fun rawEdges(tag: String): Int = base.edgeIDs.count { base.getEdgeStructure(it).tag == tag }

    private val tagTargets = mutableMapOf<String, Collection<Int>>()
    private val payloads = ReferenceEnumerationFixture(tagNames = tagTargets)

    // The write of [kind] that names node [x] through the codec; [y] and [y2] are P's own allocations.
    private fun payloadWrite(
        kind: String,
        x: Int,
        y: Int,
        y2: Int,
    ) {
        when (kind) {
            "nodeProperty" -> view.atomic { view.setNodeProperties(y, mapOf(REFERENCE to refs(x))) }
            "changedNode" -> view.atomic { view.setNodeProperties(stored, mapOf(REFERENCE to refs(x))) }
            "edgeProperty" -> view.addEdge(y, y2, "link2", mapOf(REFERENCE to refs(x)))
            "edgeType" -> view.addEdge(y, y2, "named", emptyMap())
            else -> view.setMeta(META_REFERENCE, refs(x))
        }
    }

    private fun refusedPayload(
        kind: String,
        mode: String,
    ) {
        setUp()
        tagTargets.clear()
        val case = "kind=$kind mode=$mode"
        val a = view.openBuffer(payloads)
        val x = view.addNode(named("x"))
        a.hold()
        tagTargets["named"] = listOf(x)
        val p = view.openBuffer(payloads)
        val y = view.addNode(named("y"))
        val y2 = view.addNode(named("y2"))
        if (mode == "direct") {
            payloadWrite(kind, x, y, y2)
        } else {
            val child = if (mode == "explicit") view.openBuffer(payloads) else view.openBuffer()
            payloadWrite(kind, x, y, y2)
            child.commit()
        }

        probe.assertRefused(case, Refusal(listOf(a, p), open = p)) { p.commit() }

        assertEquals(listOf(0, 0), listOf(raw("y"), raw("y2")), case)
        view.publish(listOf(a))
        p.commit()
        assertEquals(listOf(1, 1, 1), listOf(raw("x"), raw("y"), raw("y2")), case)
    }

    @Test
    fun commit_executedPayloadReferencesSurviveALaterDeletion() {
        for (kind in listOf("nodeProperty", "changedNode", "edgeProperty", "edgeType", "meta")) {
            setUp()
            tagTargets.clear()
            val a = view.openBuffer(payloads)
            val x = view.addNode(named("x"))
            a.hold()
            tagTargets["named"] = listOf(x)
            val p = view.openBuffer(payloads)
            val y = view.addNode(named("y"))
            val z = view.addNode(named("z"))
            val child = view.openBuffer()
            payloadWrite(kind, x, y, z)
            child.commit()
            deletePayload(kind, y)

            probe.assertRefused(kind, Refusal(listOf(a, p, child), open = p)) { p.commit() }

            view.publish(listOf(a))
            p.commit()
            assertEquals(listOf(1, 1, 1), listOf(raw("x"), raw("y"), raw("z")), kind)
        }
    }

    // Removes what [payloadWrite] of [kind] wrote, in the open buffer after the record that wrote it.
    private fun deletePayload(
        kind: String,
        y: Int,
    ) {
        when (kind) {
            "nodeProperty" -> view.atomic { view.setNodeProperties(y, mapOf(REFERENCE to null)) }
            "changedNode" -> view.atomic { view.setNodeProperties(stored, mapOf(REFERENCE to null)) }
            "meta" -> view.setMeta(META_REFERENCE, null)
            else -> {
                val tag = if (kind == "edgeType") "named" else "link2"
                view.atomic { view.deleteEdge(view.edgeIDs.single { view.getEdgeStructure(it).tag == tag }) }
            }
        }
    }

    @Test
    fun commit_refusesAPayloadNamingAnUnpublishedHeldNode() {
        val kinds = listOf("nodeProperty", "changedNode", "edgeProperty", "edgeType", "meta")
        for (kind in kinds) for (mode in listOf("direct", "inherited", "explicit")) refusedPayload(kind, mode)
    }

    @Test
    fun commit_acceptsAPayloadNamingALaterOwnNode() {
        val a = view.openBuffer(payloads)
        view.addNode(named("x"))
        a.hold()
        val p = view.openBuffer(payloads)
        val y = view.addNode(named("y"))
        view.atomic { view.setNodeProperties(y, mapOf(REFERENCE to refs(y - 1))) }
        val child = view.openBuffer()
        val z = view.addNode(named("z"))
        child.commit()
        assertEquals(y - 1, z)

        p.commit()

        assertEquals(listOf(0, 1, 1), listOf(raw("x"), raw("y"), raw("z")))
        assertEquals(refs(z), base.getNodeProperty(rawId("y"), REFERENCE))
        view.publish(listOf(a))
    }

    @Test
    fun discard_refusesWhileAnOpenWriteNamesTheNodeByPayload() {
        for (kind in listOf("structural", "payload")) for (nested in listOf(false, true)) {
            setUp()
            val case = "$kind nested=$nested"
            val a = view.openBuffer(payloads)
            val x = view.addNode(named("x"))
            a.hold()
            val p = view.openBuffer(payloads)
            val y = view.addNode(named("y"))
            val child = if (nested) view.openBuffer() else null
            if (kind == "structural") view.addEdge(y, x, "link2", emptyMap()) else payloadWrite("nodeProperty", x, y, y)
            child?.commit()

            probe.assertRefused(case, Refusal(listOfNotNull(a, p, child), open = p)) { a.discard() }
            assertEquals(true, view.containsNode(x), case)
            p.discard()
            a.discard()

            assertEquals(listOf(0, 0), listOf(raw("x"), raw("y")), case)
        }
    }

    @Test
    fun commit_leavesIndependentFamiliesAndVisibilityAlone() {
        val events = recordNodeBindings(view)
        val a = view.openBuffer(references)
        val x = view.addNode(named("x"))
        val hidden = view.addEdge(x, stored, "link2", emptyMap())
        a.hold()
        val p = view.openBuffer(references)
        val y = view.addNode(mapOf("name" to StrVal("y"), "v" to StrVal("v1")))
        val child = view.openBuffer()
        val z = view.addNode(named("z"))
        child.commit()
        view.atomic { view.setNodeProperties(y, mapOf("v" to StrVal("v2"))) }

        p.commit()

        assertEquals(listOf(y, z), events)

        assertEquals<List<Any?>>(
            listOf(0, 1, 1, StrVal("v2"), a, false, 0),
            listOf(
                raw("x"),
                raw("y"),
                raw("z"),
                base.getNodeProperty(rawId("y"), "v"),
                view.nodeSupplier(x),
                view.containsEdge(hidden),
                rawEdges("link2"),
            ),
        )
        val ids = view.nodeIDs
        view.publish(listOf(a))
        assertEquals(listOf(y, z, x), events)
        assertEquals<List<Any?>>(
            listOf(1, 1, 1, ids, 1, true),
            listOf(raw("x"), raw("y"), raw("z"), view.nodeIDs, rawEdges("link2"), view.containsEdge(hidden)),
        )
    }
}
