/**
 * Tests of a holdable [WriteBuffer] on the [InterpretationStorage], below the graphs: the hold of a finished
 * evaluation, what a plain and a supplied read show of a held buffer, and the original allocating buffer of a node.
 *
 * - `hold_hidesEdgesChangesDeletionsAndMetadata` -- a held buffer keeps its added nodes visible and hides its edges,
 *   its changes to and deletions of entities it did not add, and its metadata; the view notifies once with no
 *   removed entity and the changed or deleted stored entities restored
 * - `hold_endsTheOutermostBufferOnce` -- only the outermost open buffer holds, and only once
 * - `hold_refusesClearAndTransferUntilReleased` -- clear and transferTo are refused while any buffer is held, an empty
 *   one included, and change nothing; they run once the last held buffer is released
 * - `hold_plainBufferCommitLeavesHeldWritesUnpublished` -- an outermost plain buffer that commits while a buffer is
 *   held publishes only its own writes; the held buffer's node reaches the storage once, with its group
 * - `commit_refusesAnEdgeOrChangeAtAnUnpublishedHeldNode` -- an edge to, or a change of, a node a held buffer added
 *   refuses the outermost commit, direct or through a committed child, and every write stays private; the commit
 *   succeeds after the held buffer publishes, and the refused buffer can discard instead
 * - `commit_refusesRemovingAnEntityAHeldBufferWrites` -- the same for a deleted stored edge a held buffer changed,
 *   in either release order, with a second dependent held writer and beside an unrelated empty held buffer
 * - `commit_refusesRemovingAMetadataNameAHeldBufferWrites` -- the same for a removed metadata name; a removal
 *   an earlier record made counts, one folded away inside a record does not
 * - `commit_overlappingValuesCommitAndPublishConflicts` -- a lawful overwrite of a value a held buffer wrote commits;
 *   the later publication of the held buffer conflicts and leaves it held
 * - `retire_selectsCurrentWholeRecord` -- the selector receives the final image of a creation record, with the changes
 *   a retained buffer made to it after the retired buffer committed, before an outside edit can retain its target
 * - `retire_selectsRequiredNodeRecord` -- a node creation record the selector requires stays with its supplier
 * - `cost_chargesEmittedClosureReferences` -- holding and retiring a two-edge chain ask 10 property, 4 tag and 7
 *   selector questions; each selector sees the complete retained set, and 2 reference IDs are emitted
 * - `lifetime_*` -- the holding registry is one object, installed with the first held root and removed with the
 *   last; clear and transferTo follow it and the open buffers
 * - `hold_keepsCommittedChildrenWithTheirParent` -- a child committed into a holdable parent is held with it, and
 *   the parent's discard releases both
 * - `hold_releaseByDiscardRemovesHeldEdges` -- discarding a held buffer reports its hidden edges removed
 * - `supplied_yieldsHeldAddsWithTheirSuppliers` -- supplied reads show the nodes and edges a held buffer added and
 *   its change to a stored edge with the buffer as supplier, and never its deletion of a stored entity
 * - `supplied_yieldsHeldEdgeChangesAndHidesNodeChanges` -- a held change to a stored edge is supplied by the held
 *   buffer beside the edge's stored properties, a held change to a stored node is not, and plain reads show neither
 * - `supplied_reportsTheCommittedChildThatWrote` -- a node a committed child added reports the child, not the held
 *   buffer that carries it
 * - `supplied_reportsALaterOpenBuffer` -- an edge or node an open buffer wrote after the hold reports that buffer
 * - `supplier_isTheOriginalAllocatingBuffer` -- a node's supplier is the buffer that added it, held or not, and
 *   null for a stored node
 * - `hold_laterBufferSeesHeldNodes` -- a buffer opened after a hold reads the held buffer's nodes
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.EntityNotExistException
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.storage.IStorage.EdgeStructure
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

internal class InterpretationStorageHoldTest {

    private lateinit var base: LayeredContentStorage
    private lateinit var view: InterpretationStorage
    private val notices = mutableListOf<RevertNotice>()
    private val references = ReferenceEnumerationFixture()
    private lateinit var probe: StorageProbe

    private var stored = 0
    private var other = 0
    private var link = 0

    private fun named(name: String): Map<String, IValue> = mapOf("name" to StrVal(name))

    private fun changedName(): Map<String, IValue?> = mapOf("name" to StrVal("changed"))

    private fun ids(
        nodes: Set<Int> = emptySet(),
        edges: Set<Int> = emptySet(),
    ) = StorageEntityIds(nodes, edges)

    @BeforeTest
    fun setUp() {
        base = createGraphStorage()
        view = InterpretationStorage(base, ::graphWriteMerge)
        stored = view.addNode(named("stored"))
        other = view.addNode(named("other"))
        link = view.addEdge(stored, other, "link", mapOf("p" to StrVal("base")))
        view.setMeta("m", StrVal("base"))
        view.addRevertListener { notices += it }
        probe = StorageProbe(view, base, notices)
    }

    @Test
    fun hold_hidesEdgesChangesDeletionsAndMetadata() {
        val buffer = view.openBuffer(references)
        val added = view.addNode(named("added"))
        val hidden = view.addEdge(added, stored, "link", emptyMap())
        view.atomic { view.setNodeProperties(stored, changedName()) }
        view.atomic { view.setEdgeProperties(link, mapOf("p" to StrVal("changed"))) }
        view.atomic { view.deleteEdge(link) }
        view.setMeta("m", StrVal("held"))
        notices.clear()

        buffer.hold()

        assertEquals<List<Any?>>(
            listOf(
                RevertNotice(ids(), ids(setOf(stored), setOf(link)), emptyMap()),
                named("added"),
                named("stored"),
                false,
                StrVal("base"),
                setOf(link),
                emptySet<Int>(),
                StrVal("base"),
            ),
            listOf(
                notices.single(),
                view.getNodeProperties(added),
                view.getNodeProperties(stored),
                view.containsEdge(hidden),
                view.getEdgeProperty(link, "p"),
                view.getOutgoingEdges(stored),
                view.getIncomingEdges(stored),
                view.getMeta("m"),
            ),
        )
        val direct = view.addNode(named("direct"))
        assertEquals<Pair<Any?, Any?>>(true to named("direct"), (direct >= 0) to base.getNodeProperties(direct))
    }

    @Test
    fun hold_endsTheOutermostBufferOnce() {
        val outer = view.openBuffer(references)
        val inner = view.openBuffer(references)

        probe.assertRefused("inner hold", Refusal(listOf(outer, inner))) { inner.hold() }
        inner.commit()
        outer.hold()

        probe.assertRefused("second hold", Refusal(listOf(outer))) { outer.hold() }
    }

    // The count of storage nodes named [name]: what an outermost commit or a publication wrote.
    private fun raw(name: String): Int = base.nodeIDs.count { base.getNodeProperty(it, "name") == StrVal(name) }

    private fun rawId(name: String): Int = base.nodeIDs.single { base.getNodeProperty(it, "name") == StrVal(name) }

    private fun rawEdges(tag: String): Int = base.edgeIDs.count { base.getEdgeStructure(it).tag == tag }

    // Runs [writes] in the open buffer, or in a plain child that commits into it.
    private fun write(
        nested: Boolean,
        writes: () -> Unit,
    ) {
        if (!nested) return writes()
        val child = view.openBuffer()
        writes()
        child.commit()
    }

    private fun stack(): BufferStack = probe.stack

    @Test
    fun hold_refusesClearAndTransferUntilReleased() {
        val outer = view.openBuffer(references)
        view.atomic { view.setNodeProperties(stored, mapOf("p" to StrVal("v"))) }
        outer.hold()
        val empty = view.openBuffer(references)
        empty.hold()
        val target = createGraphStorage()
        val buffers = listOf(outer, empty)

        probe.assertRefused("clear", Refusal(buffers, target = target)) { view.clear() }
        probe.assertRefused("transfer", Refusal(buffers, target = target)) { view.transferTo(target) }
        assertEquals(true, view.containsNode(stored))
        assertEquals(emptySet(), target.nodeIDs)
        outer.discard()
        probe.assertRefused("clear after discard", Refusal(listOf(empty), target = target)) { view.clear() }
        probe.assertRefused("transfer after discard", Refusal(listOf(empty), target = target)) {
            view.transferTo(target)
        }
        assertEquals(emptySet(), target.nodeIDs)
        empty.discard()
        view.transferTo(target)
        view.clear()

        assertEquals(listOf(2, emptySet<Int>()), listOf(target.nodeIDs.size, view.nodeIDs))
    }

    @Test
    fun hold_plainBufferCommitLeavesHeldWritesUnpublished() {
        val held = view.openBuffer(references)
        val x = view.addNode(named("x"))
        held.hold()
        val plain = view.openBuffer()
        plain.commit()
        val before = listOf(raw("x"), view.nodeSupplier(x))

        view.publish(listOf(held))

        assertEquals<List<Any?>>(
            listOf(0, held, 1, null, true),
            before + listOf(raw("x"), view.nodeSupplier(x), view.containsNode(x)),
        )
    }

    // A holds x. P allocates y and writes at x: an edge y -> x, or a change of x's properties.
    private fun refusedAtHeldNode(
        nested: Boolean,
        edge: Boolean,
    ) {
        setUp()
        val case = "nested=$nested edge=$edge"
        val a = view.openBuffer(references)
        val x = view.addNode(named("x"))
        a.hold()
        val p = view.openBuffer(references)
        var y = 0
        var e = 0
        write(nested) {
            y = view.addNode(named("y"))
            if (edge) {
                e = view.addEdge(y, x, "link2", emptyMap())
            } else {
                view.atomic { view.setNodeProperties(x, mapOf("p" to StrVal("v"))) }
            }
        }

        probe.assertRefused(case, Refusal(listOf(a, p), open = p)) { p.commit() }
        probe.assertRefused("$case repeated", Refusal(listOf(a, p), open = p)) { p.commit() }
        assertEquals(listOf(0, 0, 0), listOf(raw("x"), raw("y"), rawEdges("link2")), case)
        view.publish(listOf(a))
        assertEquals(listOf(1, 0), listOf(raw("x"), raw("y")), case)
        p.commit()

        assertEquals(listOf(1, 1, if (edge) 1 else 0), listOf(raw("x"), raw("y"), rawEdges("link2")), case)
        if (edge) {
            assertEquals(EdgeStructure(y, x, "link2"), view.getEdgeStructure(e), case)
        } else {
            assertEquals(StrVal("v"), base.getNodeProperty(rawId("x"), "p"), case)
        }
    }

    @Test
    fun commit_refusesAnEdgeOrChangeAtAnUnpublishedHeldNode() {
        for (nested in listOf(false, true)) for (edge in listOf(true, false)) refusedAtHeldNode(nested, edge)
    }

    @Test
    fun commit_refusedBufferCanDiscardLeavingTheHeldOneHeld() {
        for (nested in listOf(false, true)) {
            setUp()
            val a = view.openBuffer(references)
            val x = view.addNode(named("x"))
            a.hold()
            val p = view.openBuffer(references)
            write(nested) { view.addEdge(view.addNode(named("y")), x, "link2", emptyMap()) }
            probe.assertRefused("nested=$nested", Refusal(listOf(a, p), open = p)) { p.commit() }

            p.discard()
            val states = listOf(a.state, p.state, stack().top)
            view.publish(listOf(a))

            val expected = listOf<Any?>(WriteBuffer.State.HELD, WriteBuffer.State.DISCARDED, null)
            assertEquals(expected, states, "nested=$nested")
            assertEquals(listOf(1, 0, 0), listOf(raw("x"), raw("y"), rawEdges("link2")), "nested=$nested")
        }
    }

    // A changes the stored edge's `p` and holds; P adds y and deletes the edge.
    private fun heldChangeAndDeletion(nested: Boolean): Pair<HoldableBuffer, HoldableBuffer> {
        setUp()
        val a = view.openBuffer(references)
        view.atomic { view.setEdgeProperties(link, mapOf("p" to StrVal("vA"))) }
        a.hold()
        val p = view.openBuffer(references)
        write(nested) {
            view.addNode(named("y"))
            view.atomic { view.deleteEdge(link) }
        }
        return a to p
    }

    @Test
    fun commit_refusesRemovingAnEntityAHeldBufferWrites() {
        for (nested in listOf(false, true)) {
            val (a, p) = heldChangeAndDeletion(nested)

            probe.assertRefused("nested=$nested", Refusal(listOf(a, p), open = p)) { p.commit() }

            assertEquals(listOf(0, StrVal("base")), listOf(raw("y"), base.getEdgeProperty(link, "p")), "nested=$nested")
            assertEquals(false, view.containsEdge(link), "nested=$nested")
            p.discard()
            view.publish(listOf(a))
            assertEquals(listOf(0, StrVal("vA")), listOf(raw("y"), base.getEdgeProperty(link, "p")), "nested=$nested")
        }
    }

    @Test
    fun commit_afterTheHeldWriterPublishesDeletesTheEdge() {
        for (nested in listOf(false, true)) {
            val (a, p) = heldChangeAndDeletion(nested)
            probe.assertRefused("nested=$nested", Refusal(listOf(a, p), open = p)) { p.commit() }

            view.publish(listOf(a))
            p.commit()

            assertEquals(listOf(1, false), listOf(raw("y"), base.containsEdge(link)), "nested=$nested")
        }
    }

    @Test
    fun commit_staysRefusedWhileASecondHeldWriterDependsOnTheEntity() {
        for (nested in listOf(false, true)) for (reversed in listOf(false, true)) {
            setUp()
            val case = "nested=$nested reversed=$reversed"
            val first = view.openBuffer(references)
            view.atomic { view.setEdgeProperties(link, mapOf("p" to StrVal("vA"))) }
            first.hold()
            val second = view.openBuffer(references)
            view.atomic { view.setEdgeProperties(link, mapOf("q" to StrVal("vB"))) }
            second.hold()
            val deleter = view.openBuffer(references)
            write(nested) {
                view.addNode(named("y"))
                view.atomic { view.deleteEdge(link) }
            }
            val order = if (reversed) listOf(second, first) else listOf(first, second)

            view.publish(listOf(order[0]))
            probe.assertRefused(case, Refusal(listOf(order[1], deleter), open = deleter)) { deleter.commit() }
            assertEquals(0, raw("y"), case)
            view.publish(listOf(order[1]))
            deleter.commit()

            assertEquals(listOf(1, false), listOf(raw("y"), base.containsEdge(link)), case)
        }
    }

    @Test
    fun commit_succeedsBesideAnUnrelatedEmptyHeldBuffer() {
        for (nested in listOf(false, true)) {
            setUp()
            val empty = view.openBuffer(references)
            empty.hold()
            val p = view.openBuffer(references)
            write(nested) {
                view.addNode(named("y"))
                view.atomic { view.deleteEdge(link) }
            }

            p.commit()

            assertEquals(listOf(1, false), listOf(raw("y"), base.containsEdge(link)), "nested=$nested")
            probe.assertRefused("nested=$nested", Refusal(listOf(empty))) { view.clear() }
            empty.discard()
            view.clear()
        }
    }

    @Test
    fun commit_refusesRemovingAMetadataNameAHeldBufferWrites() {
        for (nested in listOf(false, true)) {
            setUp()
            val a = view.openBuffer(references)
            view.setMeta("m", StrVal("mA"))
            a.hold()
            val p = view.openBuffer(references)
            write(nested) {
                view.addNode(named("y"))
                view.setMeta("m", null)
            }

            probe.assertRefused("nested=$nested", Refusal(listOf(a, p), open = p)) { p.commit() }

            assertEquals(listOf(0, StrVal("base")), listOf(raw("y"), base.getMeta("m")), "nested=$nested")
            view.publish(listOf(a))
            p.commit()
            assertEquals(listOf(1, null), listOf(raw("y"), base.getMeta("m")), "nested=$nested")
        }
    }

    @Test
    fun commit_countsARemovalAnEarlierRecordMadeEvenWhenALaterOneRestores() {
        val a = view.openBuffer(references)
        view.setMeta("m", StrVal("mA"))
        a.hold()
        val p = view.openBuffer(references)
        write(true) { view.setMeta("m", null) }
        view.setMeta("m", StrVal("mP"))

        probe.assertRefused("earlier removal", Refusal(listOf(a, p), open = p)) { p.commit() }

        assertEquals(StrVal("base"), base.getMeta("m"))
    }

    @Test
    fun commit_overlappingValuesCommitAndPublishConflicts() {
        for (nested in listOf(false, true)) {
            setUp()
            val a = view.openBuffer(references)
            view.atomic { view.setNodeProperties(stored, mapOf("p" to StrVal("vA"))) }
            a.hold()
            val p = view.openBuffer(references)
            write(nested) { view.atomic { view.setNodeProperties(stored, mapOf("p" to StrVal("vP"))) } }

            p.commit()

            probe.assertConflict("nested=$nested", Refusal(listOf(a))) { view.publish(listOf(a)) }
            assertEquals(WriteBuffer.State.HELD, a.state, "nested=$nested")
            assertEquals(StrVal("vP"), base.getNodeProperty(stored, "p"), "nested=$nested")
            a.discard()
            assertEquals(StrVal("vP"), base.getNodeProperty(stored, "p"), "nested=$nested")
        }
    }

    @Test
    fun hold_keepsCommittedChildrenWithTheirParent() {
        val outer = view.openBuffer(references)
        val first = view.addNode(named("first"))
        val inner = view.openBuffer(references)
        val second = view.addNode(named("second"))
        view.atomic { view.setNodeProperties(first, changedName()) }
        inner.commit()
        outer.hold()
        assertEquals(
            named("changed") to named("second"),
            view.getNodeProperties(first) to view.getNodeProperties(second),
        )
        notices.clear()

        outer.discard()

        assertEquals<Triple<Any?, Any?, Any?>>(
            Triple(RevertNotice(ids(setOf(first, second)), ids(), emptyMap()), false, false),
            Triple(notices.single(), view.containsNode(first), view.containsNode(second)),
        )
    }

    @Test
    fun hold_releaseByDiscardRemovesHeldEdges() {
        val buffer = view.openBuffer(references)
        val added = view.addNode(named("added"))
        val hidden = view.addEdge(added, stored, "link", emptyMap())
        view.atomic { view.setNodeProperties(stored, changedName()) }
        buffer.hold()
        notices.clear()

        buffer.discard()

        assertEquals(
            RevertNotice(
                ids(setOf(added), setOf(hidden)),
                ids(setOf(stored)),
                mapOf(hidden to EdgeStructure(added, stored, "link")),
            ),
            notices.single(),
        )
    }

    @Test
    fun supplied_yieldsHeldAddsWithTheirSuppliers() {
        val buffer = view.openBuffer(references)
        val added = view.addNode(named("added"))
        val hidden = view.addEdge(added, stored, "link", named("hidden"))
        view.atomic { view.setEdgeProperties(link, mapOf("p" to StrVal("changed"))) }
        view.atomic { view.deleteEdge(link) }
        buffer.hold()
        val holders = setOf(buffer)

        val supplied = view.supplied

        assertEquals<List<Any?>>(
            listOf(
                false,
                Supplied(true, holders),
                Supplied(EdgeStructure(added, stored, "link"), holders),
                Supplied(setOf(hidden), holders),
                Supplied(setOf(hidden), holders),
                Supplied(true, emptySet()),
                Supplied<IValue?>(StrVal("changed"), holders),
                Supplied(named("hidden"), holders),
                Supplied<IValue?>(StrVal("added"), holders),
                Supplied(named("stored"), emptySet()),
            ),
            listOf(
                view.containsEdge(hidden),
                supplied.containsEdge(hidden),
                supplied.edgeStructure(hidden),
                supplied.outgoingEdges(added),
                supplied.incomingEdges(stored),
                supplied.containsEdge(link),
                supplied.edgeContents(link).let { Supplied(it.value["p"]?.snapshot(), it.suppliers) },
                supplied.edgeContents(hidden).let { row ->
                    Supplied(row.value.mapValues { it.value.snapshot() }, row.suppliers)
                },
                supplied.nodeContents(added).let { Supplied(it.value["name"]?.snapshot(), it.suppliers) },
                supplied.nodeContents(stored).let { row ->
                    Supplied(row.value.mapValues { it.value.snapshot() }, row.suppliers)
                },
            ),
        )
    }

    @Test
    fun supplied_yieldsHeldEdgeChangesAndHidesNodeChanges() {
        val buffer = view.openBuffer(references)
        view.atomic { view.setEdgeProperties(link, mapOf("q" to StrVal("held"))) }
        view.atomic { view.setNodeProperties(stored, changedName()) }
        buffer.hold()
        val holders = setOf(buffer)

        val supplied = view.supplied

        assertEquals<List<Any?>>(
            listOf(
                null,
                named("stored"),
                Supplied<IValue?>(StrVal("held"), holders),
                Supplied(mapOf("p" to StrVal("base"), "q" to StrVal("held")), holders),
                Supplied(named("stored"), emptySet()),
            ),
            listOf(
                view.getEdgeProperty(link, "q"),
                view.getNodeProperties(stored),
                supplied.edgeContents(link).let { Supplied(it.value["q"]?.snapshot(), it.suppliers) },
                supplied.edgeContents(link).let { row ->
                    Supplied(row.value.mapValues { it.value.snapshot() }, row.suppliers)
                },
                supplied.nodeContents(stored).let { row ->
                    Supplied(row.value.mapValues { it.value.snapshot() }, row.suppliers)
                },
            ),
        )
    }

    @Test
    fun supplied_reportsTheCommittedChildThatWrote() {
        val outer = view.openBuffer(references)
        val inner = view.openBuffer(references)
        val added = view.addNode(named("added"))
        inner.commit()
        outer.hold()

        assertEquals(setOf<WriteBuffer>(inner), view.supplied.nodeContents(added).suppliers)
    }

    @Test
    fun supplied_reportsALaterOpenBuffer() {
        val earlier = view.openBuffer(references)
        view.addNode(named("held"))
        earlier.hold()
        val later = view.openBuffer(references)
        val added = view.addNode(named("added"))

        assertEquals(setOf<WriteBuffer>(later), view.supplied.nodeContents(added).suppliers)
    }

    @Test
    fun supplier_isTheOriginalAllocatingBuffer() {
        val outer = view.openBuffer(references)
        val first = view.addNode(named("first"))
        val inner = view.openBuffer(references)
        val second = view.addNode(named("second"))
        inner.commit()
        assertEquals(listOf(outer, inner), listOf(view.nodeSupplier(first), view.nodeSupplier(second)))

        outer.hold()

        assertEquals(
            listOf(outer, inner, null),
            listOf(view.nodeSupplier(first), view.nodeSupplier(second), view.nodeSupplier(stored)),
        )
        assertFailsWith<EntityNotExistException> { view.nodeSupplier(-99) }
    }

    @Test
    fun hold_laterBufferSeesHeldNodes() {
        val earlier = view.openBuffer(references)
        val held = view.addNode(named("held"))
        earlier.hold()

        val later = view.openBuffer(references)
        val edge = view.addEdge(view.addNode(named("later")), held, "link", emptyMap())

        assertEquals<List<Any?>>(
            listOf(named("held"), true, Supplied(true, setOf(later))),
            listOf(view.getNodeProperties(held), view.containsEdge(edge), view.supplied.containsEdge(edge)),
        )
    }

    @Test
    fun retire_selectsCurrentWholeRecord() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val codec =
            ReferenceEnumerationFixture(
                selector = { record, kept ->
                    record is EdgeRecord && record.src in kept && when (record.tag) {
                        FIXED -> record.properties["p"] == StrVal("required")
                        else -> record.dst !in kept
                    }
                },
            )
        val parent = view.openBuffer(codec)
        val child = view.openBuffer()
        val root = view.addNode(emptyMap())
        val target = view.addNode(emptyMap())
        val edge = view.addEdge(root, target, FIXED, mapOf("p" to StrVal("old")))
        val other = view.addEdge(root, target, "before")
        child.commit()
        view.atomic { view.setEdgeProperties(edge, mapOf("p" to StrVal("required"))) }

        val emptied = view.retire(listOf(child), listOf(root))

        assertEquals<List<Any?>>(
            listOf(emptyList<WriteBuffer>(), true, true, StrVal("required")),
            listOf(emptied, view.containsNode(target), view.containsEdge(edge), view.getEdgeProperty(edge, "p")),
        )
        assertEquals(true, view.containsEdge(other))
        assertEquals(StrVal("required"), codec.selections.first { (record, _) ->
            record is EdgeRecord && record.tag == FIXED
        }.first.properties["p"])
        parent.discard()
    }

    @Test
    fun retire_selectsRequiredNodeRecord() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val codec =
            ReferenceEnumerationFixture(
                selector = { record, kept ->
                    val owner = (record.properties["owner"] as? IntVal)?.toInt()
                    record is NodeRecord && owner != null && owner in kept
                },
            )
        val a = view.openBuffer(codec)
        val root = view.addNode(emptyMap())
        val required = view.addNode(mapOf("owner" to IntVal(root.toLong())))
        a.hold()

        view.retire(listOf(a), listOf(root))

        assertEquals<List<Any?>>(listOf(true, a), listOf(view.containsNode(required), view.nodeSupplier(required)))
    }

    @Test
    fun cost_chargesEmittedClosureReferences() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val codec = ReferenceEnumerationFixture()
        val buffer = view.openBuffer(codec)
        val root = view.addNode(mapOf("name" to StrVal("root")))
        val second = view.addNode(mapOf("name" to StrVal("second")))
        val third = view.addNode(mapOf("name" to StrVal("third")))
        val first = view.addNode(mapOf("name" to StrVal("first"), REFERENCE to refs(second)))
        view.addEdge(second, third, FIXED, emptyMap())
        view.addEdge(root, first, FIXED, emptyMap())
        buffer.hold()

        view.retire(listOf(buffer), listOf(root))

        // Holding indexes five properties and two tags first. Round 1 asks five unmarked creation records with only
        // the root retained; the edge at the root is kept
        // and its reference grows the set; round 2 asks the two left.
        assertEquals<List<Any?>>(
            listOf(
                listOf(10, 0, 4, 7, 2),
                List(5) { setOf(root) } + List(2) { setOf(root, first, second) },
            ),
            listOf(
                listOf(codec.propertyCalls, codec.metaCalls, codec.tagCalls, codec.fixedCalls, codec.emitted),
                codec.selections.map { it.second },
            ),
        )
    }
}
