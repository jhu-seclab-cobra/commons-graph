/*
 * Tests of the boundaries of a publication and of the plain path next to it, on the [InterpretationStorage] below the
 * graphs. Refusals preserve the visible and stored state.
 *
 * - `boundary_wrongInnermostHoldAndCommitChangeNothing` -- holding or committing a buffer with a nested buffer open
 * - `boundary_unusableMembersFailWithoutChange` -- a nonempty group with an open or a discarded member
 * - `boundary_successfulPublicationLeavesAnOpenBufferPrivate` -- an empty or nonempty open buffer stays open and
 *   private, and its retry sees the new prefix
 * - `boundary_removalOfWhatAnOpenBufferChangesRefusesUntilItIsDiscarded` -- a publication that deletes an edge an open
 *   buffer changes
 * - `merge_changerBeforeItsAllocatorFailsAtomically` -- a changer alone fails with both held; the allocator first,
 *   or both in a group of either order, give the changer's value
 * - `merge_earliestPinSurvivesTwoMovesWithAnInterveningWrite` -- a stored value that moves twice keeps the earliest
 *   before-image of a later writer
 * - `merge_immutableLawRefusesAnyChangeOfAStoredValue` -- a fixed-content property declared immutable
 * - `commit_equalContentOfAStoredNodeBesideItsFixedEdgeIsAdmitted` -- a commit that writes a value equal to the stored
 *   one of a node whose fixed edge a held buffer needs is admitted
 * - `plain_pathAfterARealHoldAndReleaseAsksNothing` -- plain buffers ask no reference question, build
 *   no holding part and write the underlying storage once per outermost commit
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphMergeLaws
import edu.jhu.cobra.commons.graph.GraphWrite
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.PropertyMergeLaw
import edu.jhu.cobra.commons.graph.storage.ReferenceEnumerationFixture.Companion.FIXED
import edu.jhu.cobra.commons.graph.storage.ReferenceEnumerationFixture.Companion.REFERENCE
import edu.jhu.cobra.commons.graph.storage.ReferenceEnumerationFixture.Companion.refs
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

internal class PublicationBoundaryTest {
    private lateinit var base: LayeredContentStorage
    private lateinit var view: InterpretationStorage
    private lateinit var probe: StorageProbe
    private val notices = mutableListOf<RevertNotice>()
    private val references = ReferenceEnumerationFixture()
    private var stored = 0
    private var other = 0
    private var link = 0

    @BeforeTest
    fun setUp() = build(::graphWriteMerge)

    private fun build(mergeLaws: () -> WriteMerge) {
        notices.clear()
        base = createGraphStorage()
        view = InterpretationStorage(base, mergeLaws)
        probe = StorageProbe(view, base, notices)
        stored = view.addNode(named("stored"))
        other = view.addNode(named("other"))
        link = view.addEdge(stored, other, "link", mapOf("p" to StrVal("v0")))
        view.addRevertListener { notices += it }
    }

    private fun named(name: String): Map<String, IValue> = mapOf("name" to StrVal(name))

    private fun raw(name: String): Int = base.nodeIDs.count { base.getNodeProperty(it, "name") == StrVal(name) }

    private fun held(writes: () -> Unit): HoldableBuffer =
        view.openBuffer(references).also {
            writes()
            it.hold()
        }

    @Test
    fun boundary_wrongInnermostHoldAndCommitChangeNothing() {
        val outer = view.openBuffer(references)
        val x = view.addNode(named("x"))
        val inner = view.openBuffer(references)
        val y = view.addNode(named("y"))

        assertFailsWith<IllegalStateException> { outer.hold() }
        assertFailsWith<IllegalStateException> { outer.commit() }

        assertEquals(listOf(StrVal("x"), StrVal("y")), listOf(x, y).map { view.getNodeProperty(it, "name") })
        assertEquals(listOf(0, 0), listOf(raw("x"), raw("y")))
        assertEquals(emptyList(), notices)
        inner.commit()
        assertEquals(listOf(0, 0), listOf(raw("x"), raw("y")))
        outer.commit()
        assertEquals(listOf(1, 1), listOf(raw("x"), raw("y")))
    }

    @Test
    fun boundary_unusableMembersFailWithoutChange() {
        val a = held { view.addNode(named("x")) }
        val open = view.openBuffer(references)
        val dropped = view.openBuffer(references).also { it.discard() }

        probe.assertRefused("open", Refusal(listOf(a, open))) { view.publish(listOf(a, open)) }
        probe.assertRefused("discarded", Refusal(listOf(a, open, dropped))) { view.publish(listOf(a, dropped)) }

        assertEquals(listOf(WriteBuffer.State.HELD, 0), listOf(a.state, raw("x")))
    }

    @Test
    fun boundary_successfulPublicationLeavesAnOpenBufferPrivate() {
        for (nonempty in listOf(false, true)) {
            setUp()
            val a = held { view.addNode(named("x")) }
            val p = view.openBuffer(references)
            if (nonempty) view.addNode(named("y"))
            val before = listOf(raw("x"), raw("y"))

            view.publish(listOf(a))

            assertEquals(listOf(0, 0), before, "nonempty=$nonempty")
            assertEquals<List<Any?>>(
                listOf(WriteBuffer.State.OPEN, p, 1, 0),
                listOf(p.state, probe.stack.top, raw("x"), raw("y")),
                "nonempty=$nonempty",
            )
            p.commit()
            assertEquals(listOf(1, if (nonempty) 1 else 0), listOf(raw("x"), raw("y")), "nonempty=$nonempty")
        }
    }

    @Test
    fun boundary_removalOfWhatAnOpenBufferChangesRefusesUntilItIsDiscarded() {
        val a = held { view.atomic { view.deleteEdge(link) } }
        val p = view.openBuffer(references)
        view.atomic { view.setEdgeProperties(link, mapOf("p" to StrVal("vP"))) }

        probe.assertRefused("publish", Refusal(listOf(a, p), open = p)) { view.publish(listOf(a)) }

        p.discard()
        view.publish(listOf(a))
        assertEquals(false, base.containsEdge(link))
    }

    @Test
    fun merge_changerBeforeItsAllocatorFailsAtomically() {
        for (nested in listOf(false, true)) for (order in listOf("separate", "ab", "ba")) {
            setUp()
            val case = "nested=$nested order=$order"
            var x = 0
            val a = held { x = view.addNode(named("vA")) }
            val b =
                held {
                    val child = if (nested) view.openBuffer() else null
                    view.atomic { view.setNodeProperties(x, named("vB")) }
                    child?.commit()
                }
            assertSame(a, view.nodeSupplier(x), case)
            if (order == "separate") {
                probe.assertRefused("$case alone", Refusal(listOf(a, b))) { view.publish(listOf(b)) }
                view.publish(listOf(a))
                view.publish(listOf(b))
            } else {
                view.publish(if (order == "ab") listOf(a, b) else listOf(b, a))
            }

            assertEquals<List<Any?>>(
                listOf(StrVal("vB"), null, 1),
                listOf(view.getNodeProperty(x, "name"), view.nodeSupplier(x), raw("vB")),
                case,
            )
        }
    }

    @Test
    fun merge_earliestPinSurvivesTwoMovesWithAnInterveningWrite() {
        for (restore in listOf(false, true)) {
            setUp()
            val case = "restore=$restore"
            val b = held { view.atomic { view.setNodeProperties(stored, named("vB")) } }
            val a = held { view.atomic { view.setNodeProperties(stored, named("vA")) } }
            view.publish(listOf(a))
            val c = held { view.atomic { view.setNodeProperties(stored, named(if (restore) "stored" else "vC")) } }
            view.publish(listOf(c))

            if (restore) {
                view.publish(listOf(b))
                assertEquals<Any?>(StrVal("vB"), base.getNodeProperty(stored, "name"), case)
            } else {
                probe.assertConflict(case, Refusal(listOf(b))) { view.publish(listOf(b)) }
                assertEquals<List<Any?>>(
                    listOf(StrVal("vC"), WriteBuffer.State.HELD),
                    listOf(base.getNodeProperty(stored, "name"), b.state),
                    case,
                )
            }
        }
    }

    @Test
    fun merge_immutableLawRefusesAnyChangeOfAStoredValue() {
        val laws =
            object : GraphMergeLaws {
                override fun edgePropertyLaw(name: String): PropertyMergeLaw =
                    if (name == "p") PropertyMergeLaw.IMMUTABLE else super.edgePropertyLaw(name)
            }
        build { WriteMerge(laws) }
        val a = held { view.atomic { view.setEdgeProperties(link, mapOf("p" to StrVal("vA"))) } }
        val heard = notices.size

        probe.assertConflict("immutable", Refusal(listOf(a))) { view.publish(listOf(a)) }

        assertEquals<List<Any?>>(
            listOf(StrVal("v0"), WriteBuffer.State.HELD, 0),
            listOf(base.getEdgeProperty(link, "p"), a.state, notices.size - heard),
        )
    }

    @Test
    fun commit_equalContentOfAStoredNodeBesideItsFixedEdgeIsAdmitted() {
        val target = view.addNode(emptyMap())
        val fixed = view.addEdge(stored, target, FIXED, emptyMap())
        view.atomic { view.setNodeProperties(stored, mapOf("p" to StrVal("v0"))) }
        val a = view.openBuffer(references)
        view.addNode(mapOf(REFERENCE to refs(stored)))
        a.hold()
        val equal = view.openBuffer(references)
        view.atomic { view.setNodeProperties(stored, mapOf("p" to StrVal("v0"))) }

        equal.commit()

        assertEquals<List<Any?>>(
            listOf(true, StrVal("v0"), WriteBuffer.State.HELD),
            listOf(base.containsEdge(fixed), base.getNodeProperty(stored, "p"), a.state),
        )
    }

    @Test
    fun plain_pathAfterARealHoldAndReleaseAsksNothing() {
        val counted = CountingStorage(createGraphStorage())
        val fixture = ReferenceEnumerationFixture()
        val local = InterpretationStorage(counted, ::graphWriteMerge)
        val first = local.openBuffer(fixture)
        local.addNode(named("x"))
        first.hold()
        first.discard()
        val asked = fixture.run { listOf(propertyCalls, metaCalls, tagCalls, fixedCalls) }
        counted.writes = 0

        val root = local.openBuffer()
        local.addNode(named("y"))
        local.openBuffer().also { local.addNode(named("z")) }.commit()
        local.openBuffer().also { local.addNode(named("w")) }.discard()
        root.commit()
        local.openBuffer().commit()
        local.transferTo(createGraphStorage())
        local.clear()

        assertEquals<List<Any?>>(
            listOf(asked, listOf(true, true), null, 2),
            listOf(
                fixture.run { listOf(propertyCalls, metaCalls, tagCalls, fixedCalls) },
                listOf(local.holdingReady, local.mergeReady),
                held(local),
                counted.writes,
            ),
        )
    }

    private fun held(target: InterpretationStorage): Any? =
        BufferStack::class.java.getField("held").get(
            InterpretationStorage::class.java.getDeclaredField("stack").apply { isAccessible = true }.get(target),
        )
}

/** A storage that counts the node and edge additions that reach it. */
internal class CountingStorage(
    private val inner: RevertibleContentStorage,
) : RevertibleContentStorage by inner,
    LayerReads {
    override val registered =
        object : ContentAccess by inner.registered {
            context(scope: GraphWrite<*>)
            override fun setNodeContents(
                id: Int,
                properties: ContentUpdates,
            ) {
                mutations++
                nodeUpdates.add(id)
                inner.registered.setNodeContents(id, properties)
            }

            context(scope: GraphWrite<*>)
            override fun setEdgeContents(
                id: Int,
                properties: ContentUpdates,
            ) {
                mutations++
                inner.registered.setEdgeContents(id, properties)
            }
        }

    override fun getEdgeProperties(
        id: Int,
        layer: StorageLayer,
    ): Map<String, IValue>? = inner.edgeRow(id, layer)

    override val propertyFamilies get() = inner.propertyFamilies
    override fun hasActiveEdgeProperty(id: Int, name: String): Boolean = inner.hasActiveEdgeProperty(id, name)

    override fun getEdgeProperty(id: Int, name: String, layer: StorageLayer): IValue? =
        inner.edgeProperty(id, name, layer)

    val nodeUpdates = mutableListOf<Int>()
    var writes = 0

    /** Every mutation that reaches the storage: additions, property changes, deletions and metadata. */
    var mutations = 0

    override fun addNode(properties: Map<String, IValue>): Int {
        writes++
        mutations++
        return inner.addNode(properties)
    }

    override fun addEdge(src: Int, dst: Int, tag: String, properties: Map<String, IValue>): Int {
        mutations++
        return inner.addEdge(src, dst, tag, properties)
    }

    context(scope: GraphWrite<*>)
    override fun setNodeProperties(id: Int, properties: Map<String, IValue?>) {
        mutations++
        inner.setNodeProperties(id, properties)
    }

    context(scope: GraphWrite<*>)
    override fun setEdgeProperties(id: Int, properties: Map<String, IValue?>) {
        mutations++
        inner.setEdgeProperties(id, properties)
    }

    context(scope: GraphWrite<*>)
    override fun deleteNode(id: Int) {
        mutations++
        inner.deleteNode(id)
    }

    context(scope: GraphWrite<*>)
    override fun deleteEdge(id: Int) {
        mutations++
        inner.deleteEdge(id)
    }

    override fun setMeta(name: String, value: IValue?) {
        mutations++
        inner.setMeta(name, value)
    }
}
