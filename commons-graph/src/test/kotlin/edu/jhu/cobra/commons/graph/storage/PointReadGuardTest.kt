package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphFixtures.TestEdge
import edu.jhu.cobra.commons.graph.GraphFixtures.TestNode
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.IEntity
import edu.jhu.cobra.commons.graph.Kind
import edu.jhu.cobra.commons.graph.TypeProperty
import edu.jhu.cobra.commons.value.strVal
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.test.Test
import kotlin.test.assertEquals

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

    private fun countingAccess(lock: EntryCountingLock): StorageAccess {
        val storage = LayeredStorageImpl(StorageSchema(emptyList()))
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
