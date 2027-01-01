package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.AbcMultipleGraph.Companion.PROP_NODE_ID
import edu.jhu.cobra.commons.graph.GraphFixtures.TestEdge
import edu.jhu.cobra.commons.graph.GraphFixtures.TestNode
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.IEntity
import edu.jhu.cobra.commons.graph.Kind
import edu.jhu.cobra.commons.graph.TypeProperty
import edu.jhu.cobra.commons.graph.getEdgeRowKind
import edu.jhu.cobra.commons.graph.getNodeRowKind
import edu.jhu.cobra.commons.value.strVal
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class PointReadGuardTest {
    @Test
    fun `should select inherited and buffered family members once under the same guard`() {
        val lock = EntryCountingLock()
        countingAccess(lock).use { access ->
            val view = InterpretationStorage(access, ::graphWriteMerge)
            val graph = PointReadGraph(view, size = 2, width = 1)
            val id = graph.edges.first().storageId
            view.atomic { view.setEdgeProperties(id, mapOf("input:a" to "old".strVal)) }
            access.freeze()
            val buffer = view.openBuffer()
            view.atomic { view.setEdgeProperties(id, mapOf("members" to "b".strVal)) }
            assertEquals(1, lock.count { assertEquals(null, view.getEdgeProperty(id, "input:a")) })
            access.reader.read {
                assertEquals(0, lock.count { assertEquals(null, view.getEdgeProperty(id, "input:a")) })
                assertEquals(0, lock.count { view.getEdgeContent(id, "input:a", StorageLayer.VISIBLE) })
                assertEquals(0, lock.count { view.getNodeContent(graph.nodes.first().storageId, "kind") })
                assertEquals(0, lock.count { view.getEdgeStructure(id) })
            }
            view.atomic { view.setEdgeProperties(id, mapOf("input:a" to null)) }
            assertEquals(0, lock.count { assertEquals(null, view.getEdgeProperty(id, "input:a")) })
            buffer.discard()
            assertEquals("old".strVal, view.getEdgeProperty(id, "input:a"))
        }
    }

    private fun countingAccess(lock: EntryCountingLock, projection: AdjacencyProjection? = null): StorageAccess {
        val storage = LayeredStorageImpl(StorageSchema(emptyList()), projection)
        // Install the counter before the adapter obtains its write lock. The registered backend stays intact.
        val field = LayeredStorageImpl::class.java.getDeclaredField("lock")
        field.isAccessible = true
        field.set(storage, lock)
        return StorageAccess(storage)
    }

    @Test
    fun `should acquire once for stored points and reuse every outer hold and buffered answer`() {
        val lock = EntryCountingLock()
        countingAccess(lock).use { access ->
            val view = InterpretationStorage(access, ::graphWriteMerge)
            val graph = PointReadGraph(view, size = 2, width = 3)
            access.freeze()
            val counts = linkedMapOf("stored" to graph.entries(lock))
            counts["section"] = view.criticalSection { graph.entries(lock) }
            counts["scope"] = access.reader.read { graph.entries(lock) }
            val buffer = view.openBuffer()
            view.atomic {
                view.setNodeProperties(graph.nodes.first().storageId, graph.row)
                view.setEdgeProperties(graph.edges.first().storageId, graph.row)
            }
            counts["buffer"] = graph.entries(lock)
            buffer.discard()
            val none = listOf(0, 0, 0, 0)
            val expected = mapOf("stored" to listOf(1, 1, 1, 1), "section" to none, "scope" to none, "buffer" to none)
            assertEquals(expected, counts, "Node type, Node property, Edge type, Edge property")
        }
    }

    private fun PointReadGraph.entries(lock: EntryCountingLock): List<Int> = listOf(
        lock.count { type.get(nodes.first()) },
        lock.count { nodes.first()[key] },
        lock.count { type.get(edges.first()) },
        lock.count { edges.first()[key] },
    )

    @Test
    fun `should acquire once for every row and relation read and reuse an outer hold`() {
        val lock = EntryCountingLock()
        countingAccess(lock, AdjacencyProjection("link", "kind", "p1")).use { access ->
            val view = InterpretationStorage(access, ::graphWriteMerge)
            val graph = PointReadGraph(view, size = 3, width = 2)
            val (source, target, last) = graph.nodes.map { it.storageId }
            val edge = graph.edges.first().storageId
            val named = List(2) { view.addNode(mapOf(PROP_NODE_ID to "n$it".strVal)) }
            val namedEdge = view.addEdge(named.first(), named.last(), "named")
            val supplied = view.supplied
            access.freeze()
            val buffer = view.openBuffer()
            view.addEdge(source, last, "other")
            view.atomic {
                view.setNodeProperties(source, mapOf("edited" to "node".strVal))
                view.setEdgeProperties(edge, mapOf("edited" to "edge".strVal))
            }
            val kind = graph.row.getValue("kind")
            val key = graph.row.getValue("p1")
            val others = mapOf<String, () -> Any?>(
                "incoming" to { view.getIncomingEdges(target) },
                "outgoing" to { view.getOutgoingEdges(source) },
                "exact kind" to { view.getExactOutgoingEdges(source, kind, key) },
                "exact kinds" to { view.getExactOutgoingEdges(source, setOf(kind), key) },
                "supplied pair" to { supplied.edgesBetween(source, target) },
                "node kind" to { view.getNodeRowKind(named.first()) },
                "edge kind" to { view.getEdgeRowKind(namedEdge) },
                "work" to { view.workSnapshot().retirementIndexWrites },
                "buffered counts" to { view.bufferedCounts().run { listOf(nodes, edges, edits, segments) } },
            )
            assertEntries(lock, access, rowReads(view, source, edge) + relationReads(view, source, target) + others)
            buffer.discard()
        }
    }

    @Test
    fun `should acquire once for every default relation read and reuse an outer hold`() {
        val lock = EntryCountingLock()
        countingAccess(lock).use { access ->
            val graph = PointReadGraph(InterpretationStorage(access, ::graphWriteMerge), size = 2, width = 1)
            val (source, target) = graph.nodes.map { it.storageId }
            assertEntries(lock, access, relationReads(DefaultRelationReads(access), source, target))
        }
    }

    private fun rowReads(view: InterpretationStorage, node: Int, edge: Int): Map<String, () -> Any?> {
        val layers = StorageLayer.entries.associate { layer ->
            "edge row $layer" to { view.getEdgeContents(edge, layer)?.mapValues { it.value.snapshot() } }
        }
        return layers + mapOf(
            "node row" to { view.getNodeContents(node).mapValues { it.value.snapshot() } },
            "edge row" to { view.getEdgeContents(edge).mapValues { it.value.snapshot() } },
            "edge properties" to { view.getEdgeProperties(edge, StorageLayer.ACTIVE) },
        )
    }

    private fun relationReads(storage: IStorage, source: Int, target: Int): Map<String, () -> Any?> = mapOf(
        "incoming group" to { storage.getIncomingEdges(target, "link") },
        "outgoing group" to { storage.getOutgoingEdges(source, "link") },
        "incoming groups" to { storage.getIncomingEdges(target, setOf("link", "other")) },
        "outgoing groups" to { storage.getOutgoingEdges(source, setOf("link", "other")) },
        "pair" to { storage.getEdges(source, target) },
        "first of pair" to { storage.findEdge(source, target) },
        "first of triple" to { storage.findEdge(source, target, "link") },
    )

    /**
     * Each of [reads] has an answer, takes [lock] once outside every hold, and gives the same answer without taking it
     * inside a critical section and inside a read scope, which still rejects a critical section.
     */
    private fun assertEntries(lock: EntryCountingLock, access: StorageAccess, reads: Map<String, () -> Any?>) {
        val outside = reads.mapValues { (name, read) -> lock.measure { checkNotNull(read()) { name } } }
        assertEquals(outside.mapValues { (_, measured) -> 1 to measured.second }, outside, "outside")
        val reused = outside.mapValues { (_, measured) -> 0 to measured.second }
        val section = access.criticalSection { reads.mapValues { (_, read) -> lock.measure(read) } }
        assertEquals(reused, section, "critical section")
        access.reader.read {
            assertEquals(reused, reads.mapValues { (_, read) -> lock.measure(read) }, "read scope")
            val failure = assertFailsWith<IllegalStateException> { access.criticalSection { } }
            assertEquals("Mutation inside a read scope", failure.message)
        }
    }

    private fun EntryCountingLock.measure(read: () -> Any?): Pair<Int, Any?> {
        var answer: Any? = null
        val entries = count { answer = read() }
        return entries to answer
    }
}

/** The relation reads [IStorage] declares for a storage without its own, over the other reads of [base]. */
private class DefaultRelationReads(base: IStorage) : IStorage by base {
    override fun getIncomingEdges(id: Int, group: String): Set<Int> = super.getIncomingEdges(id, group)

    override fun getOutgoingEdges(id: Int, group: String): Set<Int> = super.getOutgoingEdges(id, group)

    override fun getIncomingEdges(id: Int, groups: Set<String>): Set<Int> = super.getIncomingEdges(id, groups)

    override fun getOutgoingEdges(id: Int, groups: Set<String>): Set<Int> = super.getOutgoingEdges(id, groups)

    override fun getEdges(src: Int, dst: Int, tag: String?): Set<Int> = super.getEdges(src, dst, tag)

    override fun findEdge(src: Int, dst: Int): Int? = super.findEdge(src, dst)

    override fun findEdge(src: Int, dst: Int, tag: String): Int? = super.findEdge(src, dst, tag)
}

private class EntryCountingLock : ReentrantReadWriteLock() {
    private var entries = 0
    private val writer = object : WriteLock(this) {
        override fun lock() {
            super.lock()
            entries++
        }
    }

    override fun writeLock(): WriteLock = writer

    fun count(read: () -> Unit): Int {
        val before = entries
        read()
        return entries - before
    }
}

internal class PointReadGraph(view: InterpretationStorage, size: Int, width: Int) {
    val type = TypeProperty<IEntity, Kind>("kind", Kind.SOURCE)
    val row = (0 until width).associate { (if (it == 0) "kind" else "p$it") to Kind.SINK.name.strVal }
    val key = row.keys.lastOrNull() ?: "missing"

    init {
        view.bindPropertyFamilies(EdgePropertyFamilies("link", "input:", "members"))
    }

    val nodes = Array(size) { index -> TestNode().apply { bind(view, view.addNode(row), index.toString()) } }
    val edges = Array(size - 1) { index ->
        val from = nodes[index]
        val to = nodes[index + 1]
        val id = view.addEdge(from.storageId, to.storageId, "link", row)
        TestEdge().apply { bind(view, id, from.id, to.id, "link") }
    }
}
