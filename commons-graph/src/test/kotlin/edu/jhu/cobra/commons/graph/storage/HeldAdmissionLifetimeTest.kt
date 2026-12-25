/**
 * Tests of the admission of an ordinary commit beside held buffers and of the lifetime of the held registry, on the
 * [InterpretationStorage] below the graphs. Every refusal checks the complete state ([StorageProbe]) is unchanged.
 *
 * - `commit_emptyNestedCommitUnderAHeldAllocatorStoresNothing` -- a nested commit with no write keeps the parent the
 *   top and stores nothing
 * - `commit_unrelatedRemovalsSucceedAndTheHeldWriterStaysPublishable` -- unrelated edge and metadata removals
 *   commit and the writer stays publishable
 * - `refusal_keepsHeldBeforeImage` -- a refused commit leaves the held writer's before-image unchanged
 * - `nested_metadataDiscardThenPublish`, `setterDiscard_keepsTheAllocatorHeld`, `nestedOutsideDeletion_isProtected`,
 *   `nested_unrelatedRemovalsStayIndependent` -- the removal and setter refusals through a committed child record
 * - `commit_acceptsEarlierOwnEndpoints` -- an edge between two earlier own allocations commits
 * - `rehold_blocksBothOperations`, `transfer_keepsEitherSurvivor` -- clear and transfer refuse beside a held survivor
 * - `nonfixed_conflictKeepsTheHeldWriter` -- a late conflict on a non-fixed value leaves the writer held
 * - `publication_refusesAPendingDeletion` -- publishing a deletion an open buffer also makes is refused
 * - `retirement_keepsChildPrefixAndParentOrder`, `independentMetaAndPropertiesMakeNoReleaseNotice`
 * - `commit_refusedMetadataRemovalReleasesByDiscardOrPublication` -- a refused metadata removal: the discard then
 *   the publication of the writer gives its value; unrelated removals commit and the writer stays publishable
 * - `commit_refusesRemovingAnEdgeAHeldBufferDeletes` -- a removal of an edge another held buffer deletes is refused
 * - `retire_dropAndRetainAgainstAnOpenWriteNamingTheAllocation` -- a retirement that drops an allocation an open
 *   write names is refused with the registry installed; one that retains it leaves the open write refused until the
 *   publication
 * - `lifetime_twoRootsReleaseInEitherOrderWhileAnotherBufferIsOpen` -- an empty and a nonempty root
 * - `lifetime_lastReleaseByEveryRouteThenRehold` -- publish, discard and retirement as the last release while a
 *   buffer is open, and the registry and laws a later hold reuses
 * - `lifetime_partialRetirementKeepsTheProtection` -- repeated retirement that retains an allocation keeps the hold
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.storage.ReferenceEnumerationFixture.Companion.REFERENCE
import edu.jhu.cobra.commons.graph.storage.ReferenceEnumerationFixture.Companion.refs
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

internal class HeldAdmissionLifetimeTest {
    private lateinit var base: LayeredContentStorage
    private lateinit var view: InterpretationStorage
    private lateinit var probe: StorageProbe
    private val notices = mutableListOf<RevertNotice>()
    private val references = ReferenceEnumerationFixture()
    private var stored = 0
    private var other = 0
    private var link = 0

    @BeforeTest
    fun setUp() {
        base = createGraphStorage()
        view = InterpretationStorage(base, ::graphWriteMerge)
        probe = StorageProbe(view, base, notices)
        stored = view.addNode(named("stored"))
        other = view.addNode(named("other"))
        link = view.addEdge(stored, other, "link", mapOf("p" to StrVal("base")))
        view.setMeta("m", StrVal("base"))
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
    fun commit_emptyNestedCommitUnderAHeldAllocatorStoresNothing() {
        val a = held { view.addNode(named("x")) }
        val p = view.openBuffer(references)
        val stores = base.nodeIDs.size
        val q = view.openBuffer()

        q.commit()

        assertEquals<List<Any?>>(
            listOf(p, WriteBuffer.State.COMMITTED, WriteBuffer.State.OPEN, stores, 0),
            listOf(probe.stack.top, q.state, p.state, base.nodeIDs.size, raw("x")),
        )
        p.commit()
        assertEquals(listOf(stores, WriteBuffer.State.HELD), listOf(base.nodeIDs.size, a.state))
    }

    @Test
    fun commit_refusedMetadataRemovalReleasesByDiscardOrPublication() {
        val a = held { view.setMeta("m", StrVal("mA")) }
        val p = view.openBuffer(references)
        view.addNode(named("y"))
        view.setMeta("m", null)
        probe.assertRefused("removal", Refusal(listOf(a, p), open = p)) { p.commit() }

        p.discard()
        view.publish(listOf(a))

        assertEquals(listOf<Any?>(StrVal("mA"), 0), listOf(base.getMeta("m"), raw("y")))
    }

    @Test
    fun commit_unrelatedRemovalsSucceedAndTheHeldWriterStaysPublishable() {
        val spare = view.addEdge(other, stored, "spare", emptyMap())
        view.setMeta("unrelated", StrVal("u"))
        val a = held { view.atomic { view.setEdgeProperties(link, mapOf("p" to StrVal("vA"))) } }
        val p = view.openBuffer(references)
        view.addNode(named("y"))
        view.atomic { view.deleteEdge(spare) }
        view.setMeta("unrelated", null)

        p.commit()
        view.publish(listOf(a))

        assertEquals<List<Any?>>(
            listOf(1, false, null, StrVal("vA")),
            listOf(raw("y"), base.containsEdge(spare), base.getMeta("unrelated"), base.getEdgeProperty(link, "p")),
        )
    }

    @Test
    fun commit_refusesRemovingAnEdgeAHeldBufferDeletes() {
        val a = held { view.atomic { view.deleteEdge(link) } }
        val p = view.openBuffer(references)
        view.addNode(named("y"))
        view.atomic { view.deleteEdge(link) }

        probe.assertRefused("outside deletion", Refusal(listOf(a, p), open = p)) { p.commit() }

        assertEquals(listOf(true, 0), listOf(base.containsEdge(link), raw("y")))
        p.discard()
        view.publish(listOf(a))
        assertEquals(false, base.containsEdge(link))
    }

    @Test
    fun retire_dropAndRetainAgainstAnOpenWriteNamingTheAllocation() {
        for (kind in listOf("structural", "payload")) for (nested in listOf(false, true)) {
            setUp()
            val case = "$kind nested=$nested"
            var x = 0
            val a = held { x = view.addNode(named("x")) }
            val p = view.openBuffer(references)
            val y = view.addNode(named("y"))
            val child = if (nested) view.openBuffer() else null
            if (kind == "structural") {
                view.addEdge(y, x, "link2", emptyMap())
            } else {
                view.atomic { view.setNodeProperties(y, mapOf(REFERENCE to refs(x))) }
            }
            child?.commit()
            val scope = Refusal(listOfNotNull(a, p, child), open = p)

            probe.assertRefused("$case drop", scope) { view.retire(listOf(a), emptyList()) }
            assertNotNull(probe.stack.held, case)
            val kept = view.retire(listOf(a), listOf(x))

            assertEquals<List<Any?>>(
                listOf(emptyList<WriteBuffer>(), WriteBuffer.State.HELD, true, 0),
                listOf(kept, a.state, view.containsNode(x), raw("x")),
                case,
            )
            probe.assertRefused("$case retained", scope) { p.commit() }
            view.publish(listOf(a))
            p.commit()
            assertEquals(listOf(1, 1), listOf(raw("x"), raw("y")), case)
        }
    }

    @Test
    fun lifetime_twoRootsReleaseInEitherOrderWhileAnotherBufferIsOpen() {
        for (survivorFirst in listOf(false, true)) for (commit in listOf(false, true)) {
            setUp()
            val case = "survivorFirst=$survivorFirst commit=$commit"
            var x = 0
            val full = held { x = view.addNode(named("x")) }
            val empty = held {}
            val p = view.openBuffer(references)
            view.addNode(named("y"))

            if (survivorFirst) empty.discard() else full.discard()

            val survivor = if (survivorFirst) full else empty
            assertEquals(listOf(true, survivorFirst), listOf(probe.stack.held != null, view.containsNode(x)), case)
            probe.assertRefused("$case clear", Refusal(listOf(survivor, p), open = p)) { view.clear() }
            survivor.discard()
            assertNull(probe.stack.held, case)
            if (commit) p.commit() else p.discard()

            assertEquals(listOf(if (commit) 1 else 0, 0), listOf(raw("y"), raw("x")), case)
        }
    }

    @Test
    fun lifetime_lastReleaseByEveryRouteThenRehold() {
        for (route in listOf("publish", "discard", "retire")) for (commit in listOf(false, true)) {
            setUp()
            val case = "route=$route commit=$commit"
            val first = held { view.addNode(named("x")) }
            val registry = assertNotNull(probe.stack.held)
            val laws = assertNotNull(probe.merge)
            val p = view.openBuffer(references)
            view.addNode(named("y"))

            when (route) {
                "publish" -> view.publish(listOf(first))
                "discard" -> first.discard()
                else -> view.retire(listOf(first), emptyList())
            }

            assertNull(probe.stack.held, case)
            probe.assertRefused("$case clear", Refusal(listOf(p), open = p)) { view.clear() }
            val target = createGraphStorage()
            probe.assertRefused("$case transfer", Refusal(listOf(p), target, p)) { view.transferTo(target) }
            if (commit) p.commit() else p.discard()
            val expected = listOf(if (commit) 1 else 0, if (route == "publish") 1 else 0)
            assertEquals(expected, listOf(raw("y"), raw("x")), case)

            val again = held { view.addNode(named("z")) }
            assertSame(registry, probe.stack.held, case)
            assertSame(laws, probe.merge, case)
            again.discard()
            assertNull(probe.stack.held, case)
            view.transferTo(createGraphStorage())
            view.clear()
        }
    }

    @Test
    fun lifetime_partialRetirementKeepsTheProtection() {
        var x = 0
        val a =
            held {
                x = view.addNode(named("x"))
                view.addNode(named("w"))
            }
        val p = view.openBuffer(references)
        val y = view.addNode(named("y"))
        view.addEdge(y, x, "link2", emptyMap())

        repeat(2) {
            assertEquals(emptyList(), view.retire(listOf(a), listOf(x)))
            assertEquals<List<Any?>>(
                listOf(WriteBuffer.State.HELD, true, true),
                listOf(a.state, probe.stack.held != null, view.containsNode(x)),
            )
            probe.assertRefused("retired $it", Refusal(listOf(a, p), open = p)) { p.commit() }
        }
        view.publish(listOf(a))
        p.commit()

        assertEquals(
            listOf(1, 1, 0, 1),
            listOf(raw("x"), raw("y"), raw("w"), base.edgeIDs.count { base.getEdgeStructure(it).tag == "link2" }),
        )
    }

    @Test
    fun refusal_keepsHeldBeforeImage() {
        val a = held { view.setMeta("m", StrVal("mA")) }
        val before = probe.stack.held!!.beforeOf(a).meta.toMap()
        val p = view.openBuffer(references)
        view.setMeta("m", null)

        probe.assertRefused("metadata", Refusal(listOf(a, p), open = p)) { p.commit() }

        assertEquals(before, probe.stack.held!!.beforeOf(a).meta)
    }

    @Test
    fun nested_metadataDiscardThenPublish() {
        val a = held { view.setMeta("m", StrVal("mA")) }
        val p = view.openBuffer(references)
        val child = view.openBuffer()
        view.addNode(named("y"))
        view.setMeta("m", null)
        child.commit()

        probe.assertRefused("nested", Refusal(listOf(a, p, child), open = p)) { p.commit() }

        p.discard()
        view.publish(listOf(a))
        assertEquals(listOf<Any?>(StrVal("mA"), 0), listOf(base.getMeta("m"), raw("y")))
    }

    @Test
    fun commit_acceptsEarlierOwnEndpoints() {
        val a = held { view.addNode(named("x")) }
        val p = view.openBuffer(references)
        val y = view.addNode(named("y"))
        val z = view.addNode(named("z"))
        val child = view.openBuffer()
        val edge = view.addEdge(y, z, "link2", emptyMap())
        child.commit()

        p.commit()

        assertEquals(listOf(0, 1, 1), listOf(raw("x"), raw("y"), raw("z")))
        assertEquals(IStorage.EdgeStructure(y, z, "link2"), view.getEdgeStructure(edge))
        assertEquals(WriteBuffer.State.HELD, a.state)
    }

    @Test
    fun rehold_blocksBothOperations() {
        for (route in listOf("publish", "discard", "retire")) {
            setUp()
            val a = held {}
            when (route) {
                "publish" -> view.publish(listOf(a))
                "discard" -> a.discard()
                else -> view.retire(listOf(a), emptyList())
            }
            val b = held {}
            val target = createGraphStorage()

            probe.assertRefused("clear $route", Refusal(listOf(b), target)) { view.clear() }
            probe.assertRefused("transfer $route", Refusal(listOf(b), target)) { view.transferTo(target) }
        }
    }

    @Test
    fun nonfixed_conflictKeepsTheHeldWriter() {
        view.atomic { view.setNodeProperties(stored, mapOf("p" to StrVal("v0"))) }
        val a = view.openBuffer(references)
        view.atomic { view.setNodeProperties(stored, mapOf("p" to StrVal("vA"))) }
        a.hold()
        val p = view.openBuffer()
        view.atomic { view.setNodeProperties(stored, mapOf("p" to StrVal("vP"))) }
        p.commit()

        probe.assertConflict("late conflict", Refusal(listOf(a))) { view.publish(listOf(a)) }

        assertEquals(listOf(WriteBuffer.State.HELD, StrVal("vP")), listOf(a.state, base.getNodeProperty(stored, "p")))
    }

    @Test
    fun setterDiscard_keepsTheAllocatorHeld() {
        val a = held { view.addNode(named("x")) }
        val x = view.nodeIDs.single { view.getNodeProperty(it, "name") == StrVal("x") }
        val p = view.openBuffer(references)
        val child = view.openBuffer()
        view.addNode(named("y"))
        view.atomic { view.setNodeProperties(x, mapOf("p" to StrVal("v"))) }
        child.commit()

        probe.assertRefused("setter", Refusal(listOf(a, p, child), open = p)) { p.commit() }

        p.discard()
        assertEquals(listOf(WriteBuffer.State.HELD, 0), listOf(a.state, raw("y")))
    }

    @Test
    fun nestedOutsideDeletion_isProtected() {
        val a = held { view.atomic { view.deleteEdge(link) } }
        val p = view.openBuffer(references)
        val child = view.openBuffer()
        view.addNode(named("y"))
        view.atomic { view.deleteEdge(link) }
        child.commit()

        probe.assertRefused("nested deletion", Refusal(listOf(a, p, child), open = p)) { p.commit() }

        p.discard()
        view.publish(listOf(a))
        assertEquals(listOf(false, 0), listOf(base.containsEdge(link), raw("y")))
    }

    @Test
    fun nested_unrelatedRemovalsStayIndependent() {
        val spare = view.addEdge(other, stored, "spare", emptyMap())
        view.setMeta("unrelated", StrVal("u"))
        val a = held { view.atomic { view.setEdgeProperties(link, mapOf("p" to StrVal("vA"))) } }
        val p = view.openBuffer(references)
        val child = view.openBuffer()
        view.atomic { view.deleteEdge(spare) }
        view.setMeta("unrelated", null)
        child.commit()

        p.commit()
        view.publish(listOf(a))

        assertEquals<List<Any?>>(
            listOf(false, null, StrVal("vA")),
            listOf(base.containsEdge(spare), base.getMeta("unrelated"), base.getEdgeProperty(link, "p")),
        )
    }

    @Test
    fun publication_refusesAPendingDeletion() {
        val a = held { view.atomic { view.deleteEdge(link) } }
        val p = view.openBuffer()
        view.atomic { view.deleteEdge(link) }

        probe.assertRefused("pending deletion", Refusal(listOf(a, p), open = p)) { view.publish(listOf(a)) }

        p.discard()
        view.publish(listOf(a))
        assertEquals(false, base.containsEdge(link))
    }

    @Test
    fun transfer_keepsEitherSurvivor() {
        for (reverse in listOf(false, true)) {
            setUp()
            val full = held { view.addNode(named("x")) }
            val empty = held {}
            val p = view.openBuffer()
            view.addNode(named("y"))
            if (reverse) empty.discard() else full.discard()
            val survivor = if (reverse) full else empty
            val target = createGraphStorage()

            probe.assertRefused("survivor", Refusal(listOf(survivor, p), target, p)) { view.transferTo(target) }

            val visible = view.nodeIDs.count { view.getNodeProperty(it, "name") == StrVal("x") }
            assertEquals(if (reverse) 1 else 0, visible, "reverse=$reverse")
        }
    }

    @Test
    fun retirement_keepsChildPrefixAndParentOrder() {
        val a = view.openBuffer(references)
        val child = view.openBuffer()
        val x = view.addNode(named("x"))
        child.commit()
        a.hold()
        val p = view.openBuffer()
        view.addNode(named("y"))

        repeat(2) {
            view.retire(listOf(a), listOf(x))
            assertSame(p, probe.stack.top)
            assertSame(a, probe.stack.projections.first().owner)
            assertEquals(true, view.containsNode(x))
        }
        p.commit()

        assertEquals(listOf(0, 1), listOf(raw("x"), raw("y")))
        view.publish(listOf(a))
        assertEquals(listOf(1, 1), listOf(raw("x"), raw("y")))
    }

    @Test
    fun independentMetaAndPropertiesMakeNoReleaseNotice() {
        val a = held { view.addNode(named("x")) }
        notices.clear()
        val p = view.openBuffer()
        view.atomic { view.setNodeProperties(stored, mapOf("p" to StrVal("vP"))) }
        view.setMeta("independent", StrVal("mP"))

        p.commit()

        assertEquals(
            listOf<Any?>(StrVal("vP"), StrVal("mP"), 0, WriteBuffer.State.HELD),
            listOf(base.getNodeProperty(stored, "p"), base.getMeta("independent"), notices.size, a.state),
        )
    }
}
