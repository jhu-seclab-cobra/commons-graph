package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.EntityNotExistException
import edu.jhu.cobra.commons.graph.GraphFixtures.TestMultipleGraph
import edu.jhu.cobra.commons.graph.GraphFixtures.TestMultipleGraphWithPoset
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.nodeOwnersKey
import edu.jhu.cobra.commons.graph.poset.Label
import edu.jhu.cobra.commons.value.SetVal
import edu.jhu.cobra.commons.value.StrVal
import java.util.concurrent.FutureTask
import kotlin.concurrent.thread
import kotlin.test.Ignore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

internal class RetirementReferenceLifetimeTest {
    private val original = Label("original")
    private val later = Label("later")

    @Test
    fun `an outside label edit keeps both claimed endpoints but no unrelated changes`() {
        createGraphStorage().use { base ->
            val view = InterpretationStorage(base, ::graphWriteMerge)
            val owner = TestMultipleGraph(view)
            val graph = TestMultipleGraphWithPoset(view)
            val source = owner.addNode("source")
            val parent = view.openBuffer(ReferenceEnumerationFixture())
            val target = owner.addNode("target")
            val other = owner.addNode("other")
            val child = view.openBuffer()
            view.atomic {
                graph.claimNode(source)
                graph.claimNode(target)
                graph.claimNode(other)
                source["temporary"] = StrVal("discard")
                graph.addEdge(source.id, target.id, "link", original)
            }
            child.commit()
            val sibling = view.openBuffer()
            view.atomic {
                graph.addEdge(source.id, target.id, "link", later)
                graph.delEdge(source.id, target.id, "link", original)
            }
            sibling.commit()

            view.retire(listOf(child), view.retirementRoots(listOf(child), emptySet()))

            assertEquals(setOf(source.id, target.id), graph.nodeIDs)
            assertEquals(target.id, graph.getLabeledEdges(later).single().dstNid)
            assertNull(source["temporary"])
            parent.commit()
            assertEquals(source.id, graph.getLabeledEdges(later).single().srcNid)
        }
    }

    @Test
    fun `dropping a child edge withdraws its claim on a parent node`() {
        createGraphStorage().use { base ->
            val view = InterpretationStorage(base, ::graphWriteMerge)
            val owner = TestMultipleGraph(view)
            val graph = TestMultipleGraphWithPoset(view)
            val parent = view.openBuffer(ReferenceEnumerationFixture())
            val source = owner.addNode("source")
            val target = graph.addNode("target")
            val child = view.openBuffer()
            view.atomic {
                graph.claimNode(source)
                graph.addEdge(source.id, target.id, "link", original)
            }
            child.commit()

            assertEquals(listOf(child), view.retire(listOf(child), listOf(source.storageId)))
            assertNull(graph.getNode(source.id))
            assertEquals(setOf(target.id), graph.nodeIDs)
            assertEquals(emptySet(), view.edgeIDs)
            parent.discard()
        }
    }

    @Test
    fun `retaining only the owner change exposes the earlier reference to the next retirement`() {
        createGraphStorage().use { base ->
            val view = InterpretationStorage(base, ::graphWriteMerge)
            val parent = view.openBuffer(ReferenceEnumerationFixture())
            val payload = view.addNode()
            val ref = ReferenceEnumerationFixture.REFERENCE
            val source = view.addNode(mapOf(ref to ReferenceEnumerationFixture.refs(payload)))
            val target = view.addNode()
            val child = view.openBuffer()
            val owners = SetVal(StrVal("claimant"))
            view.atomic {
                view.setNodeProperties(source, mapOf(nodeOwnersKey.name to owners, ref to null))
            }
            val edge = view.addEdge(source, target, ReferenceEnumerationFixture.FIXED)
            child.commit()
            val roots = view.retirementRoots(listOf(child), emptySet(), setOf(edge))
            view.retire(listOf(child), roots)
            assertEquals(owners, view.getNodeProperty(source, nodeOwnersKey.name))
            parent.hold()
            view.retire(listOf(parent), listOf(source))
            view.publish(listOf(parent))

            assertEquals(setOf(source, target, payload), view.nodeIDs)
            assertEquals(ReferenceEnumerationFixture.refs(payload), view.getNodeProperty(source, ref))
        }
    }

    @Test
    fun `publishing a selected creation edge restores its claim on a stored node`() {
        createGraphStorage().use { base ->
            val view = InterpretationStorage(base, ::graphWriteMerge)
            val owner = TestMultipleGraph(view)
            val graph = TestMultipleGraphWithPoset(view)
            val target = owner.addNode("target")
            val buffer = view.openBuffer(ReferenceEnumerationFixture())
            val source = graph.addNode("source")
            view.atomic {
                graph.claimNode(target)
                graph.addEdge(source.id, target.id, ReferenceEnumerationFixture.FIXED, original)
            }
            buffer.hold()
            view.retire(listOf(buffer), listOf(source.storageId))
            assertNull(graph.getNode(target.id))
            view.publish(listOf(buffer))

            assertEquals(target.id, graph.getLabeledEdges(original).single().dstNid)
        }
    }

    @Ignore("The writer combines both labels before the whole creation record is selected")
    @Test
    fun `retiring a second binding on the creation edge keeps only the creation label`() {
        createGraphStorage().use { base ->
            val view = InterpretationStorage(base, ::graphWriteMerge)
            val graph = TestMultipleGraphWithPoset(view)
            val parent = view.openBuffer(ReferenceEnumerationFixture { record, retained ->
                record is EdgeRecord && record.tag == "binding" && record.dst in retained
            })
            graph.addNode("name")
            val child = view.openBuffer()
            val standIn = graph.addNode("stand-in")
            view.atomic {
                graph.addEdge("name", standIn.id, "binding", original)
                graph.addEdge("name", standIn.id, "binding", later)
            }
            child.commit()

            view.retire(listOf(child), listOf(standIn.storageId))

            assertEquals(setOf(original), graph.getLabeledEdges(original).single().storedLabels)
            parent.discard()
        }
    }

    @Test
    fun `a failed direct or nested operation releases the lock for another thread`() {
        LayeredStorageImpl().use(::checkRelease)
        createGraphStorage().use(::checkRelease)
        checkRelease(NativeConcurStorageImpl())
    }

    private fun checkRelease(storage: IStorage) {
        val missing = 1
        val read = { storage.getNodeProperties(missing) }
        val write = { storage.addEdge(missing, missing, "link") }
        for (operation in listOf(read, write)) {
            assertFailsWith<EntityNotExistException> { operation() }
            assertCanEnter(storage)
            assertFailsWith<EntityNotExistException> { storage.criticalSection { operation() } }
            assertCanEnter(storage)
            storage.criticalSection {
                assertFailsWith<EntityNotExistException> { operation() }
                assertEquals(1, checkNotNull(storage.criticalSectionLock).holdsOfCurrentThread())
            }
            assertCanEnter(storage)
        }
    }

    private fun assertCanEnter(storage: IStorage) {
        val lock = checkNotNull(storage.criticalSectionLock)
        val entry = FutureTask {
            if (!lock.tryLock()) return@FutureTask false
            try {
                storage.criticalSection { true }
            } finally {
                lock.unlock()
            }
        }
        thread { entry.run() }
        assertEquals(true, entry.get())
    }

    @Test
    fun `retirement visits each kept edge endpoint once regardless of unrelated additions`() {
        for (size in listOf(10, 20, 40, 80)) {
            assertEquals(2 * size, countVisits(edges = size, unrelated = 10))
            assertEquals(20, countVisits(edges = 10, unrelated = size))
        }
    }

    private fun countVisits(edges: Int, unrelated: Int): Int = createGraphStorage().use { base ->
        val view = InterpretationStorage(base, ::graphWriteMerge)
        val references = ReferenceEnumerationFixture()
        val parent = view.openBuffer(references)
        val endpoints = List(edges) { view.addNode() to view.addNode() }
        val child = view.openBuffer()
        val claim = mapOf(nodeOwnersKey.name to SetVal(StrVal("claimant")))
        val kept = endpoints.map { (source, target) ->
            view.atomic {
                view.setNodeProperties(source, claim)
                view.setNodeProperties(target, claim)
            }
            view.addEdge(source, target, "link")
        }
        repeat(unrelated) { view.addNode() }
        child.commit()
        val roots = view.retirementRoots(listOf(child), emptySet(), kept)
        // Each distinct parent endpoint has one property. The flush above has already captured its original write.
        val before = references.propertyCalls
        view.retire(listOf(child), roots)
        val visits = references.propertyCalls - before
        parent.discard()
        visits
    }
}
