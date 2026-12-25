/**
 * Tests of the publication of a group of held buffers on an [InterpretationStorage]: nodes bind before edges, a
 * reference resolves to the underlying storage or the group, and a write to a record another group published merges
 * under the laws the graph and the caller declare.
 *
 * - `publish_bindsNodesOfEveryBufferBeforeAnyEdge` -- buffers referring to one another publish in any order
 * - `publish_rejectsAnEndpointHeldOutsideTheGroup` -- an edge whose endpoint no group buffer adds fails closed
 * - `publish_rejectsAPayloadReferenceHeldOutsideTheGroup` -- a nested property value naming such a node fails closed
 * - `publish_acceptsPayloadReferencesInsideTheGroup` -- the same nested value resolves when the group adds the node
 * - `publish_mergesDuplicateEdgeIntoThePublishedOne` -- labels union, the duplicate's ID is removed, the edge restored
 * - `publish_duplicateEdgesAcrossHeldBuffersGiveOneEdge` -- two buffers adding one triple publish one edge
 * - `publish_declaredLawsTakeMaximumOfWeightAndCounter` -- an edge property and a metadata name merge by maximum
 * - `publish_conflictingRemovalFailsBeforeAnyWrite` -- a removal against a differing write fails closed
 * - `publish_undeclaredKeyFailsClosed` -- a stored value that moved from the before-image fails unless equal
 * - `publish_groupWritersOfOneKeyMustAgree` -- two buffers of one group writing differing values fail
 * - `publish_writerWithTwoSegmentsKeepsItsFirstBeforeImage` -- a key absent at the first write stays absent in the
 *   writer's change when a nested child rewrites it, so the decided value publishes without a conflict
 * - `publish_writerWithTwoSegmentsKeepsItsFirstMetadataBeforeImage` -- the same for a metadata name
 * - `publish_lateEdgePropertyConflictChangesNothing` -- an edge property conflict after a valid early write fails
 *   with the buffers, nodes and bindings unchanged and no notice
 * - `publish_lateMetadataConflictChangesNothing` -- the same for a metadata name
 * - `publish_keepsTheValueAnOpenBufferSawWhenAnotherGroupMovesTheKey` -- a group published while a holdable buffer
 *   is open moves a key the buffer wrote; the buffer's later publication fails on the value it first saw
 * - `publish_keyWrittenAfterAnotherGroupMovedItUsesTheMovedValue` -- the same group published before the write
 *   leaves the later publication without a conflict
 * - `publish_keepsTheMetadataValueAnOpenBufferSawWhenAnotherGroupMovesIt` -- the same for a metadata name
 * - `publish_changeToANodeAnotherHeldBufferAddedUsesTheValueItSaw` -- a buffer changes a node a held buffer added;
 *   the added node publishes first and the change then merges against the value the buffer saw
 * - `publish_changeToANodeAnotherHeldBufferAddedPublishesWithItsGroup` -- the same two buffers publish together and
 *   the change folds into the added node
 * - `publish_addedImageMovesBeforeWriterHolds` -- a publication replaces the image of a node a held buffer added while
 *   a buffer that wrote it is open; the writer's later publication fails on the value it first saw
 * - `publish_retiredChildChangesImageBeforeWriterHolds` -- the same when a retirement rebuilds the held buffer
 * - `publish_changesStoredValueEqualToBeforeImage` -- a lone change of an untouched key is written
 * - `publish_emptyGroupFailsBeforeAnyLookup` -- an empty group is an illegal argument on a view that never opened a
 *   holdable buffer, on one whose registry is cached empty and on one with a live held buffer; nothing initializes
 *   and nothing changes
 * - `publish_unheldMembersFailWithoutInitializing` -- a nonempty group on a view with no held buffer, or of a buffer
 *   another view holds, is an illegal state and builds no holding machinery
 * - `beforeImages_selectionPreservesOwnOrderAndPerIndexVisits` -- the selected own segments keep their order and each
 *   index is visited once
 * - `publish_twoRetirementsKeepTheFirstNullPin`, `publish_twoRetirementsKeepTheFirstPresentPin`,
 *   `publish_twoPublicationsKeepTheEdgeAndMetadataFirstPins`,
 *   `publish_discardedChildPinsAreUnused` -- an open writer keeps its first pin through two image moves
 * - `beforeImages_unpublishedNodeResolvesOncePerEntity` -- three projections, the node in the last one: a node with
 *   two changed keys, and a key written again by a later segment, each take three projection lookups, a fully pinned
 *   node none; the values are the projection's, else the earliest pin, a null pin included
 * - `beforeImages_unpublishedNodeResolvesOncePerHoldAcrossRecords` -- a node whose keys are first written by two
 *   records takes three projection lookups in all, one per projection
 * - `beforeImages_storedEntityResolvesOncePerHoldAcrossRecords` -- a stored node and a stored edge whose fresh keys
 *   are split across two records each check their presence once
 * - `beforeImages_storedNodeReadsOnlyWhatIsNeeded` -- a stored node whose keys are all pinned reads the storage not at
 *   all, and one with two unpinned keys checks its presence once
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphMergeLaws
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.PropertyMergeLaw
import edu.jhu.cobra.commons.graph.storage.IStorage.EdgeStructure
import edu.jhu.cobra.commons.graph.storage.ReferenceEnumerationFixture.Companion.REFERENCE
import edu.jhu.cobra.commons.graph.storage.ReferenceEnumerationFixture.Companion.refs
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.IntVal
import edu.jhu.cobra.commons.value.ListVal
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

internal class PublicationMergeTest {
    private lateinit var base: LayeredContentStorage
    private lateinit var view: InterpretationStorage
    private lateinit var probe: StorageProbe
    private val notices = mutableListOf<RevertNotice>()
    private val references = ReferenceEnumerationFixture()
    private var stored = 0
    private var other = 0

    private val maximum =
        PropertyMergeLaw { current, changes ->
            (changes.mapNotNull { it.after } + listOfNotNull(current)).maxByOrNull { (it as IntVal).toInt() }
        }
    private val laws =
        object : GraphMergeLaws {
            override fun edgePropertyLaw(name: String): PropertyMergeLaw =
                if (name == WEIGHT) maximum else super.edgePropertyLaw(name)
        }

    @BeforeTest
    fun setUp() {
        base = createGraphStorage()
        view = InterpretationStorage(base) { WriteMerge(laws) { if (it == COUNTER) maximum else PropertyMergeLaw.EQUAL_OR_FAIL } }
        probe = StorageProbe(view, base, notices)
        stored = view.addNode(mapOf("name" to StrVal("stored")))
        other = view.addNode(mapOf("name" to StrVal("other")))
        view.addRevertListener { notices += it }
    }

    private fun labels(vararg names: String): IValue = ListVal(names.map(::StrVal))

    private fun labelsOf(edge: Int): List<String> =
        (view.getEdgeProperty(edge, LABELS) as ListVal).map { (it as StrVal).core }

    // Opens a holdable buffer, runs [writes] in it and holds it.
    private fun held(writes: () -> Unit): HoldableBuffer =
        view.openBuffer(references).also {
            writes()
            it.hold()
        }

    private fun node(name: String): Int = view.addNode(mapOf("name" to StrVal(name)))

    @Test
    fun publish_bindsNodesOfEveryBufferBeforeAnyEdge() {
        val first = held { node("a") }
        val a = view.nodeIDs.single { view.getNodeProperty(it, "name") == StrVal("a") }
        var b = 0
        var edge = 0
        val second =
            held {
                b = node("b")
                edge = view.addEdge(b, a, LINK, emptyMap())
            }

        view.publish(listOf(second, first))

        assertEquals(
            Triple(EdgeStructure(b, a, LINK), 4, true),
            Triple(view.getEdgeStructure(edge), base.nodeIDs.size, a < 0 && b < 0),
        )
    }

    @Test
    fun publish_rejectsAnEndpointHeldOutsideTheGroup() {
        var a = 0
        held { a = node("a") }
        var edge = 0
        val second = held { edge = view.addEdge(a, stored, LINK, emptyMap()) }
        val nodesBefore = base.nodeIDs.toSet()
        notices.clear()

        probe.assertRefused("publish", Refusal(listOf(second))) { view.publish(listOf(second)) }

        assertEquals(
            Triple(nodesBefore, false, WriteBuffer.State.HELD),
            Triple(base.nodeIDs.toSet(), view.containsEdge(edge), second.state),
        )
        assertEquals(emptyList(), notices)
    }

    @Test
    fun publish_rejectsAPayloadReferenceHeldOutsideTheGroup() {
        var a = 0
        held { a = node("a") }
        val second =
            held {
                view.addNode(mapOf("name" to StrVal("b"), REFERENCE to ListVal(listOf(refs(a), refs(stored)))))
            }
        val nodesBefore = base.nodeIDs.toSet()

        probe.assertRefused("publish", Refusal(listOf(second))) { view.publish(listOf(second)) }

        assertEquals(Pair(nodesBefore, WriteBuffer.State.HELD), Pair(base.nodeIDs.toSet(), second.state))
    }

    @Test
    fun publish_acceptsPayloadReferencesInsideTheGroup() {
        var a = 0
        val first = held { a = node("a") }
        var b = 0
        val second =
            held {
                b = view.addNode(mapOf("name" to StrVal("b"), REFERENCE to ListVal(listOf(refs(a), refs(stored)))))
            }

        view.publish(listOf(first, second))

        assertEquals(
            Pair(WriteBuffer.State.COMMITTED to WriteBuffer.State.COMMITTED, ListVal(listOf(refs(a), refs(stored)))),
            Pair(first.state to second.state, view.getNodeProperty(b, REFERENCE)),
        )
    }

    @Test
    fun publish_mergesDuplicateEdgeIntoThePublishedOne() {
        val published = view.addEdge(stored, other, LINK, mapOf(LABELS to labels("x")))
        val buffer = view.openBuffer(references)
        val duplicate = view.addEdge(stored, other, LINK, mapOf(LABELS to labels("y")))
        buffer.hold()
        notices.clear()

        view.publish(listOf(buffer))

        assertEquals(
            Triple(setOf(published), listOf("x", "y"), false),
            Triple(view.edgeIDs, labelsOf(published), view.containsEdge(duplicate)),
        )
        assertEquals(
            RevertNotice(
                removed = StorageEntityIds(emptySet(), setOf(duplicate)),
                restored = StorageEntityIds(emptySet(), setOf(published)),
                edgeStructuresBefore =
                    mapOf(
                        duplicate to EdgeStructure(stored, other, LINK),
                        published to EdgeStructure(stored, other, LINK),
                    ),
            ),
            notices.single(),
        )
    }

    @Test
    fun publish_duplicateEdgesAcrossHeldBuffersGiveOneEdge() {
        val first = held { view.addEdge(stored, other, LINK, mapOf(LABELS to labels("x"))) }
        val second = held { view.addEdge(stored, other, LINK, mapOf(LABELS to labels("y"))) }

        view.publish(listOf(first))
        view.publish(listOf(second))

        val edge = view.edgeIDs.single()
        assertEquals(
            Pair(listOf("x", "y"), EdgeStructure(stored, other, LINK)),
            labelsOf(edge) to view.getEdgeStructure(edge),
        )
    }

    @Test
    fun publish_declaredLawsTakeMaximumOfWeightAndCounter() {
        val published = view.addEdge(stored, other, LINK, mapOf(WEIGHT to IntVal(2)))
        view.setMeta(COUNTER, IntVal(5))
        val first =
            held {
                view.addEdge(stored, other, LINK, mapOf(WEIGHT to IntVal(1)))
                view.setMeta(COUNTER, IntVal(7))
            }
        val second =
            held {
                view.addEdge(stored, other, LINK, mapOf(WEIGHT to IntVal(3)))
                view.setMeta(COUNTER, IntVal(6))
            }

        view.publish(listOf(second, first))

        assertEquals(
            Triple(IntVal(3), IntVal(7), setOf(published)),
            Triple(view.getEdgeProperty(published, WEIGHT), view.getMeta(COUNTER), view.edgeIDs),
        )
    }

    @Test
    fun publish_counterPublishedLaterNeverMovesBack() {
        view.setMeta(COUNTER, IntVal(5))
        val first = held { view.setMeta(COUNTER, IntVal(7)) }
        val second = held { view.setMeta(COUNTER, IntVal(6)) }

        view.publish(listOf(first))
        view.publish(listOf(second))

        assertEquals(IntVal(7), view.getMeta(COUNTER))
    }

    @Test
    fun publish_conflictingRemovalFailsBeforeAnyWrite() {
        val remover = held { view.atomic { view.setNodeProperties(stored, mapOf("name" to null)) } }
        val writer = held { view.atomic { view.setNodeProperties(stored, mapOf("name" to StrVal("x"))) } }
        view.publish(listOf(remover))
        notices.clear()

        probe.assertConflict("publish", Refusal(listOf(writer))) { view.publish(listOf(writer)) }

        assertEquals<Triple<Any?, Any?, Any?>>(
            Triple(null, WriteBuffer.State.HELD, emptyList<RevertNotice>()),
            Triple(view.getNodeProperty(stored, "name"), writer.state, notices),
        )
    }

    @Test
    fun publish_undeclaredKeyFailsClosed() {
        view.atomic { view.setNodeProperties(stored, mapOf("p" to StrVal("v0"))) }
        val first = held { view.atomic { view.setNodeProperties(stored, mapOf("p" to StrVal("v1"))) } }
        val equal = held { view.atomic { view.setNodeProperties(stored, mapOf("p" to StrVal("v1"))) } }
        val differing = held { view.atomic { view.setNodeProperties(stored, mapOf("p" to StrVal("v2"))) } }

        view.publish(listOf(first))
        view.publish(listOf(equal))
        probe.assertConflict("publish", Refusal(listOf(differing))) { view.publish(listOf(differing)) }

        assertEquals(
            Triple(StrVal("v1"), WriteBuffer.State.COMMITTED, WriteBuffer.State.HELD),
            Triple(view.getNodeProperty(stored, "p"), equal.state, differing.state),
        )
    }

    @Test
    fun publish_groupWritersOfOneKeyMustAgree() {
        val first = held { view.atomic { view.setNodeProperties(stored, mapOf("p" to StrVal("a"))) } }
        val second = held { view.atomic { view.setNodeProperties(stored, mapOf("p" to StrVal("b"))) } }

        probe.assertConflict("publish", Refusal(listOf(first, second))) { view.publish(listOf(first, second)) }

        assertNull(view.getNodeProperty(stored, "p"))
    }

    @Test
    fun publish_changesStoredValueEqualToBeforeImage() {
        val buffer = held { view.atomic { view.setNodeProperties(stored, mapOf("name" to StrVal("changed"))) } }
        assertEquals(StrVal("stored"), view.getNodeProperty(stored, "name"))

        view.publish(listOf(buffer))

        assertEquals(StrVal("changed"), view.getNodeProperty(stored, "name"))
    }

    @Test
    fun publish_writerWithTwoSegmentsKeepsItsFirstBeforeImage() {
        val holdable = view.openBuffer(references)
        view.atomic { view.setNodeProperties(stored, mapOf("p" to StrVal("v1"))) }
        val child = view.openBuffer()
        view.atomic { view.setNodeProperties(stored, mapOf("p" to StrVal("v2"))) }
        child.commit()
        holdable.hold()

        view.publish(listOf(holdable))

        assertEquals(StrVal("v2"), view.getNodeProperty(stored, "p"))
    }

    @Test
    fun publish_writerWithTwoSegmentsKeepsItsFirstMetadataBeforeImage() {
        val holdable = view.openBuffer(references)
        view.setMeta("m", StrVal("v1"))
        val child = view.openBuffer()
        view.setMeta("m", StrVal("v2"))
        child.commit()
        holdable.hold()

        view.publish(listOf(holdable))

        assertEquals(StrVal("v2"), view.getMeta("m"))
    }

    @Test
    fun publish_lateEdgePropertyConflictChangesNothing() {
        val edge = view.addEdge(stored, other, LINK, mapOf("w" to StrVal("0")))
        val valid = held { view.addEdge(other, stored, LINK, emptyMap()) }
        val first = held { view.atomic { view.setEdgeProperties(edge, mapOf("w" to StrVal("a"))) } }
        val second = held { view.atomic { view.setEdgeProperties(edge, mapOf("w" to StrVal("b"))) } }
        val stateBefore = listOf(base.edgeIDs.toSet(), view.edgeIDs.toSet(), base.getEdgeProperty(edge, "w"))
        notices.clear()

        val trio = listOf(valid, first, second)
        probe.assertConflict("publish", Refusal(trio)) { view.publish(trio) }

        assertEquals(
            Pair(stateBefore, listOf(WriteBuffer.State.HELD, WriteBuffer.State.HELD, WriteBuffer.State.HELD)),
            Pair(
                listOf(base.edgeIDs.toSet(), view.edgeIDs.toSet(), base.getEdgeProperty(edge, "w")),
                listOf(valid.state, first.state, second.state),
            ),
        )
        assertEquals(emptyList(), notices)
    }

    @Test
    fun publish_lateMetadataConflictChangesNothing() {
        val valid = held { view.addEdge(other, stored, LINK, emptyMap()) }
        val first = held { view.setMeta("m", StrVal("a")) }
        val second = held { view.setMeta("m", StrVal("b")) }
        val stateBefore = listOf(base.edgeIDs.toSet(), view.edgeIDs.toSet(), base.getMeta("m"))
        notices.clear()

        val trio = listOf(valid, first, second)
        probe.assertConflict("publish", Refusal(trio)) { view.publish(trio) }

        assertEquals(
            Pair(stateBefore, listOf(WriteBuffer.State.HELD, WriteBuffer.State.HELD, WriteBuffer.State.HELD)),
            Pair(
                listOf(base.edgeIDs.toSet(), view.edgeIDs.toSet(), base.getMeta("m")),
                listOf(valid.state, first.state, second.state),
            ),
        )
        assertEquals(emptyList(), notices)
    }

    @Test
    fun publish_keepsTheValueAnOpenBufferSawWhenAnotherGroupMovesTheKey() {
        val moving = held { view.atomic { view.setNodeProperties(stored, mapOf("p" to StrVal("v1"))) } }
        val open = view.openBuffer(references)
        view.atomic { view.setNodeProperties(stored, mapOf("p" to StrVal("v2"))) }
        view.publish(listOf(moving))
        open.hold()

        probe.assertConflict("publish", Refusal(listOf(open))) { view.publish(listOf(open)) }

        assertEquals(StrVal("v1") to WriteBuffer.State.HELD, view.getNodeProperty(stored, "p") to open.state)
    }

    @Test
    fun publish_keyWrittenAfterAnotherGroupMovedItUsesTheMovedValue() {
        val moving = held { view.atomic { view.setNodeProperties(stored, mapOf("p" to StrVal("v1"))) } }
        val open = view.openBuffer(references)
        view.publish(listOf(moving))
        view.atomic { view.setNodeProperties(stored, mapOf("p" to StrVal("v2"))) }
        open.hold()

        view.publish(listOf(open))

        assertEquals(StrVal("v2"), view.getNodeProperty(stored, "p"))
    }

    @Test
    fun publish_keepsTheMetadataValueAnOpenBufferSawWhenAnotherGroupMovesIt() {
        val moving = held { view.setMeta("m", StrVal("v1")) }
        val open = view.openBuffer(references)
        view.setMeta("m", StrVal("v2"))
        view.publish(listOf(moving))
        open.hold()

        probe.assertConflict("publish", Refusal(listOf(open))) { view.publish(listOf(open)) }

        assertEquals(StrVal("v1"), view.getMeta("m"))
    }

    @Test
    fun publish_changeToANodeAnotherHeldBufferAddedUsesTheValueItSaw() {
        val added = view.openBuffer(references)
        val node = view.addNode(mapOf("name" to StrVal("vA")))
        added.hold()
        val changing = view.openBuffer(references)
        view.atomic { view.setNodeProperties(node, mapOf("name" to StrVal("vB"))) }
        changing.hold()

        view.publish(listOf(added))
        view.publish(listOf(changing))

        assertEquals(StrVal("vB"), view.getNodeProperty(node, "name"))
    }

    @Test
    fun publish_changeToANodeAnotherHeldBufferAddedPublishesWithItsGroup() {
        val added = view.openBuffer(references)
        val node = view.addNode(mapOf("name" to StrVal("vA")))
        added.hold()
        val changing = view.openBuffer(references)
        view.atomic { view.setNodeProperties(node, mapOf("name" to StrVal("vB"))) }
        changing.hold()

        view.publish(listOf(added, changing))

        assertEquals(StrVal("vB"), view.getNodeProperty(node, "name"))
    }

    @Test
    fun publish_addedImageMovesBeforeWriterHolds() {
        for (nested in listOf(false, true)) {
            for (reverse in listOf(false, true)) {
                setUp()
                var x = 0
                val a = held { x = node("vA") }
                val c = held { view.atomic { view.setNodeProperties(x, mapOf("name" to StrVal("vC"))) } }
                val b = view.openBuffer(references)
                val child = if (nested) view.openBuffer() else null
                view.atomic { view.setNodeProperties(x, mapOf("name" to StrVal("vB"))) }
                child?.commit()
                view.publish(if (reverse) listOf(c, a) else listOf(a, c))
                b.hold()

                probe.assertConflict("publish", Refusal(listOf(b))) { view.publish(listOf(b)) }

                assertEquals(StrVal("vC") to WriteBuffer.State.HELD, view.getNodeProperty(x, "name") to b.state)
            }
        }
    }

    @Test
    fun publish_retiredChildChangesImageBeforeWriterHolds() {
        val a = view.openBuffer(references)
        val x = node("v0")
        val child = view.openBuffer()
        view.atomic { view.setNodeProperties(x, mapOf("name" to StrVal("vA"))) }
        child.commit()
        a.hold()
        val b = view.openBuffer(references)
        view.atomic { view.setNodeProperties(x, mapOf("name" to StrVal("vB"))) }
        view.retire(listOf(child), listOf(x))
        b.hold()
        view.publish(listOf(a))

        probe.assertConflict("publish", Refusal(listOf(b))) { view.publish(listOf(b)) }

        assertEquals(StrVal("v0") to WriteBuffer.State.HELD, view.getNodeProperty(x, "name") to b.state)
    }

    @Test
    fun publish_emptyGroupFailsBeforeAnyLookup() {
        val freshBase = createGraphStorage()
        val fresh = InterpretationStorage(freshBase, ::graphWriteMerge)
        val freshProbe = StorageProbe(fresh, freshBase, emptyList())
        freshProbe.assertRejected<IllegalArgumentException>("fresh") { fresh.publish(emptyList()) }
        val initialized = listOf(fresh.holdingReady, fresh.mergeReady)

        view.openBuffer(references).commit()
        probe.assertRejected<IllegalArgumentException>("cached") { view.publish(emptyList()) }
        val a = held { node("a") }
        probe.assertRejected<IllegalArgumentException>("live", Refusal(listOf(a))) { view.publish(emptyList()) }

        assertEquals(
            listOf(false, false, WriteBuffer.State.HELD, 0),
            initialized + listOf(a.state, base.nodeIDs.count { base.getNodeProperty(it, "name") == StrVal("a") }),
        )
    }

    @Test
    fun publish_unheldMembersFailWithoutInitializing() {
        val freshBase = createGraphStorage()
        val fresh = InterpretationStorage(freshBase, ::graphWriteMerge)
        val freshProbe = StorageProbe(fresh, freshBase, emptyList())
        val plain = fresh.openBuffer()
        plain.commit()
        val foreign = InterpretationStorage(createGraphStorage(), ::graphWriteMerge).openBuffer(references)
        foreign.hold()
        val scope = Refusal(listOf(plain, foreign))

        freshProbe.assertRefused("committed", scope) { fresh.publish(listOf(plain)) }
        freshProbe.assertRefused("foreign", scope) { fresh.publish(listOf(foreign)) }

        assertEquals(
            listOf(false, false, WriteBuffer.State.HELD),
            listOf(fresh.holdingReady, fresh.mergeReady, foreign.state),
        )
    }

    @Test
    fun beforeImages_unpublishedNodeResolvesOncePerEntity() {
        val twoKeys = mapOf(UNPUBLISHED to mapOf<String, IValue?>("a" to StrVal("vB"), "b" to StrVal("vB")))
        val again = mapOf(UNPUBLISHED to mapOf<String, IValue?>("a" to StrVal("vC")))
        val fresh = base.freezeWith(listOf(twoKeys))
        val repeated = base.freezeWith(listOf(twoKeys, again, again))
        val pinned = base.freezeWith(listOf(twoKeys), pins = { own -> pinned(own.first(), UNPUBLISHED) })

        assertEquals<List<Any?>>(
            listOf(
                mapOf("a" to StrVal("vA"), "b" to StrVal("vA2")), listOf(3, listOf(1), 0),
                mapOf("a" to StrVal("vA"), "b" to StrVal("vA2")), listOf(3, listOf(1, 1, 1), 0),
                mapOf("a" to null, "b" to StrVal("vP")), listOf(0, listOf(1), 0),
            ),
            listOf(
                fresh.images.nodes
                    .getValue(UNPUBLISHED)
                    .mapValues { entry -> entry.value?.snapshot() },
                fresh.counts,
                repeated.images.nodes
                    .getValue(UNPUBLISHED)
                    .mapValues { entry -> entry.value?.snapshot() },
                repeated.counts,
                pinned.images.nodes
                    .getValue(UNPUBLISHED)
                    .mapValues { entry -> entry.value?.snapshot() },
                pinned.counts,
            ),
        )
    }

    @Test
    fun beforeImages_storedNodeReadsOnlyWhatIsNeeded() {
        val counting = BeforeImageReadCounter(base)
        val twoKeys = mapOf(stored to mapOf<String, IValue?>("a" to StrVal("vB"), "b" to StrVal("vB")))
        counting.freezeWith(listOf(twoKeys))
        val unpinnedReads = counting.reads.toList()
        counting.reads.clear()
        counting.freezeWith(
            listOf(twoKeys),
            pins = { segments -> pinned(segments.first(), stored) },
        )

        assertEquals<List<List<String>>>(
            listOf(listOf("contains", "property", "property"), emptyList()),
            listOf(unpinnedReads, counting.reads.toList()),
        )
    }

    @Test
    fun beforeImages_unpublishedNodeResolvesOncePerHoldAcrossRecords() {
        val first = mapOf(UNPUBLISHED to mapOf<String, IValue?>("a" to StrVal("vB")))
        val second = mapOf(UNPUBLISHED to mapOf<String, IValue?>("b" to StrVal("vB")))
        val frozen = base.freezeWith(listOf(first, second))

        assertEquals<List<Any?>>(
            listOf(mapOf("a" to StrVal("vA"), "b" to StrVal("vA2")), listOf(3, listOf(1, 1), 0)),
            listOf(
                frozen.images.nodes
                    .getValue(UNPUBLISHED)
                    .mapValues { entry -> entry.value?.snapshot() },
                frozen.counts,
            ),
        )
    }

    @Test
    fun beforeImages_storedEntityResolvesOncePerHoldAcrossRecords() {
        val link = view.addEdge(stored, other, "link", mapOf("p" to StrVal("base")))
        val counting = BeforeImageReadCounter(base)
        val key = { name: String -> mapOf<String, IValue?>(name to StrVal("vB")) }
        counting.freezeWith(listOf(mapOf(stored to key("a")), mapOf(stored to key("b"))))
        val nodeReads = counting.reads.toList()
        counting.reads.clear()
        counting.freezeWith(
            listOf(emptyMap(), emptyMap()),
            edgeWrites = listOf(mapOf(link to key("a")), mapOf(link to key("b"))),
        )

        assertEquals<List<List<String>>>(
            listOf(
                listOf("contains", "property", "property"),
                listOf("containsEdge", "edgeProperty", "edgeProperty"),
            ),
            listOf(nodeReads, counting.reads.toList()),
        )
    }

    @Test
    fun beforeImages_selectionPreservesOwnOrderAndPerIndexVisits() {
        val reads = ViewReads({ true }, { true }, { error("unused") })
        val stack = BufferStack(base, LogicalIds(), LogicalIds(), reads, {})
        val writer = WriteBuffer(null, stack)
        val projection =
            Segment(writer).also {
                it.nodes.added[UNPUBLISHED] = linkedMapOf("p" to PropertyValue.legacy(StrVal("vA")))
            }
        val first =
            Segment(writer).also {
                it.nodes.changed[UNPUBLISHED] = linkedMapOf("p" to PropertyValue.legacy(StrVal("vB")))
            }
        val last =
            Segment(writer).also {
                it.nodes.changed[UNPUBLISHED] = linkedMapOf("p" to PropertyValue.legacy(StrVal("vC")))
            }
        val segments = CountingSegments(listOf(projection, first, last))
        val stored = StoredValues(base, LogicalIds(), LogicalIds())

        val selected = BeforeImages.select(
            SelectionInput(segments.subList(1, 3), segments.subList(0, 1).asSequence(), setOf(first, last), emptyMap(), stored),
        )

        assertEquals<List<Any?>>(
            listOf(listOf(first, last), listOf(1, 1, 1), 0, StrVal("vA")),
            listOf(
                selected.own,
                segments.gets.toList(),
                segments.walks,
                selected.images.nodes[UNPUBLISHED]
                    ?.get("p")
                    ?.snapshot(),
            ),
        )
    }

    @Test
    fun publish_twoRetirementsKeepTheFirstNullPin() {
        val a = view.openBuffer(references)
        val x = node("x")
        val first = view.openBuffer()
        view.atomic { view.setNodeProperties(x, mapOf("p" to StrVal("middle"))) }
        first.commit()
        val second = view.openBuffer()
        view.atomic { view.setNodeProperties(x, mapOf("p" to null)) }
        second.commit()
        a.hold()
        val b = view.openBuffer(references)
        view.atomic { view.setNodeProperties(x, mapOf("p" to StrVal("b1"))) }
        view.retire(listOf(second), listOf(x))
        view.atomic { view.setNodeProperties(x, mapOf("p" to StrVal("b2"))) }
        view.retire(listOf(first), listOf(x))
        b.hold()

        view.publish(listOf(a))
        view.publish(listOf(b))

        assertEquals(StrVal("b2"), view.getNodeProperty(x, "p"))
    }

    @Test
    fun publish_twoRetirementsKeepTheFirstPresentPin() {
        val a = view.openBuffer(references)
        val x = node("x")
        val first = view.openBuffer()
        view.atomic { view.setNodeProperties(x, mapOf("p" to StrVal("one"))) }
        first.commit()
        val second = view.openBuffer()
        view.atomic { view.setNodeProperties(x, mapOf("p" to StrVal("two"))) }
        second.commit()
        a.hold()
        val b = view.openBuffer(references)
        view.atomic { view.setNodeProperties(x, mapOf("p" to StrVal("b1"))) }
        view.retire(listOf(second), listOf(x))
        val firstPin = b.pins.values.map { it.nodes[x]?.get("p")?.snapshot() }
        view.atomic { view.setNodeProperties(x, mapOf("p" to StrVal("b2"))) }
        view.retire(listOf(first), listOf(x))

        assertEquals<List<Any?>>(
            listOf(listOf(StrVal("two")), firstPin),
            listOf(firstPin, b.pins.values.map { it.nodes[x]?.get("p")?.snapshot() }),
        )
        b.discard()
    }

    @Test
    fun publish_twoPublicationsKeepTheEdgeAndMetadataFirstPins() {
        val edge = view.addEdge(stored, other, LINK, mapOf(WEIGHT to IntVal(1)))
        view.setMeta(COUNTER, IntVal(1))
        val a = held { moveEdgeAndCounter(edge, 2) }
        val c = held { moveEdgeAndCounter(edge, 3) }
        val b = view.openBuffer(references)
        moveEdgeAndCounter(edge, 7)

        view.publish(listOf(a))
        view.atomic { view.setEdgeProperties(edge, mapOf(WEIGHT to IntVal(8))) }
        view.publish(listOf(c))

        val images = b.pins.values.single()
        assertEquals<List<Any?>>(
            listOf(IntVal(1), IntVal(1)),
            listOf(images.edges.getValue(edge)[WEIGHT]?.snapshot(), images.meta[COUNTER]),
        )
    }

    private fun moveEdgeAndCounter(
        edge: Int,
        value: Long,
    ) {
        view.atomic { view.setEdgeProperties(edge, mapOf(WEIGHT to IntVal(value))) }
        view.setMeta(COUNTER, IntVal(value))
    }

    @Test
    fun publish_discardedChildPinsAreUnused() {
        val moving = held { view.atomic { view.setNodeProperties(stored, mapOf("p" to StrVal("v1"))) } }
        val parent = view.openBuffer(references)
        view.atomic { view.setNodeProperties(stored, mapOf("name" to StrVal("vB"))) }
        val child = view.openBuffer()
        view.atomic { view.setNodeProperties(stored, mapOf("p" to StrVal("child"))) }
        child.commit()
        view.publish(listOf(moving))
        child.discard()
        parent.hold()

        view.publish(listOf(parent))

        assertEquals(
            listOf<Any?>(StrVal("vB"), StrVal("v1")),
            listOf(view.getNodeProperty(stored, "name"), view.getNodeProperty(stored, "p")),
        )
    }

    private companion object {
        const val LINK = "link"
        const val LABELS = "labels"
        const val WEIGHT = "weight"
        const val COUNTER = "counter"
    }
}

private class BeforeImageReadCounter(
    private val inner: ContentStorage,
) : ContentStorage by inner {
    override val registered =
        object : ContentAccess by inner.registered {
            override fun getNodeContent(
                id: Int,
                name: String,
            ) = inner.registered.getNodeContent(id, name).also { reads += "property" }

            override fun getEdgeContent(
                id: Int,
                name: String,
                layer: StorageLayer,
            ) = inner.registered.getEdgeContent(id, name, layer).also { reads += "edgeProperty" }
        }

    val reads = mutableListOf<String>()

    override fun containsNode(id: Int): Boolean {
        reads += "contains"
        return inner.containsNode(id)
    }

    override fun getNodeProperty(
        id: Int,
        name: String,
    ): IValue? {
        reads += "property"
        return inner.getNodeProperty(id, name)
    }

    override fun containsEdge(id: Int): Boolean {
        reads += "containsEdge"
        return inner.containsEdge(id)
    }

    override fun getEdgeProperty(
        id: Int,
        name: String,
    ): IValue? {
        reads += "edgeProperty"
        return inner.getEdgeProperty(id, name)
    }
}

// The result of a selection and the visits it made. [counts]: the elements read of the projection prefix, the
// reads of each element after it, and the walks over the whole list.
private class Frozen(
    selected: Selection,
    segments: CountingSegments,
    prefix: Int,
) {
    val images = selected.images
    val counts = listOf(segments.gets.take(prefix).sum(), segments.gets.drop(prefix), segments.walks)
}

// The projections a lookup scans, counting the elements it visits and the walks over the whole list.
private class CountingSegments(
    private val items: List<Segment>,
) : AbstractList<Segment>() {
    val gets = IntArray(items.size)
    var walks = 0
        private set

    override fun iterator(): Iterator<Segment> {
        walks++
        return super.iterator()
    }

    override val size: Int get() = items.size

    override fun get(index: Int): Segment {
        gets[index]++
        return items[index]
    }
}

private const val UNPUBLISHED = -1

// The three projections of three held buffers, the node [UNPUBLISHED] only in the last, and a buffer that writes;
// one selection pass runs over the projections followed by the writer's segments.
private fun ContentStorage.freezeWith(
    writes: List<Map<Int, Map<String, IValue?>>>,
    edgeWrites: List<Map<Int, Map<String, IValue?>>> = emptyList(),
    pins: (List<Segment>) -> Map<Segment, BeforeImages> = { emptyMap() },
    projected: Map<String, IValue> = mapOf("a" to StrVal("vA"), "b" to StrVal("vA2")),
): Frozen {
    val source = this
    val references = ReferenceEnumerationFixture()
    val reads = ViewReads({ true }, { true }, { error("unused") })
    val stack = BufferStack(source, LogicalIds(), LogicalIds(), reads, {})
    val registry = HeldBuffers(stack, source, reads, {})
    val owners = List(3) { HoldableBuffer(null, stack, references, registry) }
    val projections = owners.map { Segment(it) }
    projections.last().nodes.added[UNPUBLISHED] =
        LinkedHashMap(projected.mapValues { PropertyValue.legacy(it.value) })
    val writer = HoldableBuffer(null, stack, references, registry)
    val own =
        writes.mapIndexed { index, changes ->
            Segment(writer).also { segment ->
                changes.forEach { (id, change) ->
                    segment.nodes.changed[id] =
                        LinkedHashMap(change.mapValues { it.value?.let(PropertyValue::legacy) })
                }
                edgeWrites.getOrNull(index)?.forEach { (id, change) ->
                    segment.edges.changed[id] =
                        LinkedHashMap(change.mapValues { it.value?.let(PropertyValue::legacy) })
                }
            }
        }
    val segments = CountingSegments(projections + own)
    val selected =
        BeforeImages.select(
            SelectionInput(
                segments.subList(projections.size, segments.size),
                segments.subList(0, projections.size).asSequence(),
                own.toSet(),
                pins(own),
                StoredValues(source, LogicalIds(), LogicalIds()),
            ),
        )
    return Frozen(selected, segments, projections.size)
}

// The pins of [segment]: key a absent when it first wrote [node], key b holding vP.
private fun pinned(
    segment: Segment,
    node: Int,
): Map<Segment, BeforeImages> =
    mapOf(
        segment to
            BeforeImages().also {
                it.nodes[node] =
                    mutableMapOf(
                        "a" to null,
                        "b" to PropertyValue.legacy(StrVal("vP")),
                    )
            },
    )
