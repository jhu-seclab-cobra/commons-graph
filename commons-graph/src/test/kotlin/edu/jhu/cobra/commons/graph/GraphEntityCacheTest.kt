package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.GraphFixtures.EDGE_TAG_1
import edu.jhu.cobra.commons.graph.GraphFixtures.NODE_ID_1
import edu.jhu.cobra.commons.graph.GraphFixtures.NODE_ID_2
import edu.jhu.cobra.commons.graph.GraphFixtures.TestEdge
import edu.jhu.cobra.commons.graph.GraphFixtures.TestNode
import edu.jhu.cobra.commons.graph.storage.IStorage
import edu.jhu.cobra.commons.graph.storage.NativeStorageImpl
import edu.jhu.cobra.commons.graph.storage.RevertNotice
import edu.jhu.cobra.commons.graph.storage.StorageEntityIds
import edu.jhu.cobra.commons.value.strVal
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/*
 * Tests for GraphEntityCache: the NodeID-to-storage-ID index and soft-referenced entity wrappers.
 *
 * - `register indexes the node by both NodeID and storage ID` -- bidirectional index
 * - `entryOf returns null for an unregistered NodeID` -- absent node
 * - `node binds a wrapper to the entry and reuses it on later calls` -- wrapper caching
 * - `node by storage ID resolves through the index` -- storage ID lookup
 * - `node by unknown storage ID throws NoSuchElementException` -- unknown storage ID
 * - `edge binds endpoints and tag from the storage structure and caches the wrapper` -- edge binding
 * - `registeredEdge reads the structure once and answers the cached wrapper without a read` -- structure read count
 * - `registeredEdge is null while an endpoint is unregistered, with and without a cached wrapper` -- registry check
 * - `evictEdge drops the cached wrapper so the next call rebinds` -- edge eviction
 * - `removeNode drops both index entries` -- node removal
 * - `clear empties indexes and edge cache` -- reset
 * - `onRevert drops removed nodes and ignores storage IDs of other graphs` -- revert eviction
 * - `onRevert drops removed edge wrappers so the next call rebinds` -- revert edge eviction
 * - `onRevert drops a restored node whose row lost the owner mark` -- registry follows a dropped mark
 * - `onRevert registers an owned restored row that has no entry` -- registry follows a restored mark
 * - `onRevert returns only the storage IDs it newly registered` -- kept entries are not reported
 * - `onRevert keeps the entry of an owned restored row` -- no re-registration
 */
internal class GraphEntityCacheTest {
    private lateinit var storage: NativeStorageImpl
    private lateinit var cache: GraphEntityCache<TestNode, TestEdge>
    private val ownedRows = mutableSetOf<Int>()

    @BeforeTest
    fun setUp() {
        storage = NativeStorageImpl()
        cache = GraphEntityCache(storage, { TestNode() }, { TestEdge() }) { it in ownedRows }
    }

    @Test
    fun `register indexes the node by both NodeID and storage ID`() {
        val sid = storage.addNode()

        val entry = cache.register(NODE_ID_1, sid)

        assertEquals(NODE_ID_1, entry.nodeId)
        assertEquals(sid, entry.storageId)
        assertNull(entry.ref)
        assertTrue(cache.containsNode(NODE_ID_1))
        assertTrue(cache.containsStorageId(sid))
        assertSame(entry, cache.entryOf(NODE_ID_1))
        assertEquals(setOf(NODE_ID_1), cache.nodeIds)
        assertEquals(listOf(entry), cache.entries.toList())
    }

    @Test
    fun `entryOf returns null for an unregistered NodeID`() {
        assertNull(cache.entryOf(NODE_ID_1))
        assertFalse(cache.containsNode(NODE_ID_1))
        assertFalse(cache.containsStorageId(0))
    }

    @Test
    fun `node binds a wrapper to the entry and reuses it on later calls`() {
        val sid = storage.addNode()
        val entry = cache.register(NODE_ID_1, sid)

        val first = cache.node(entry)
        val second = cache.node(entry)

        assertEquals(NODE_ID_1, first.id)
        assertEquals(sid, first.storageId)
        assertSame(first, second)
        assertSame(first, entry.ref?.get())
    }

    @Test
    fun `node by storage ID resolves through the index`() {
        val sid = storage.addNode()
        cache.register(NODE_ID_1, sid)

        assertEquals(NODE_ID_1, cache.node(sid).id)
    }

    @Test
    fun `node by unknown storage ID throws NoSuchElementException`() {
        assertFailsWith<NoSuchElementException> { cache.node(42) }
    }

    @Test
    fun `edge binds endpoints and tag from the storage structure and caches the wrapper`() {
        val src = storage.addNode()
        val dst = storage.addNode()
        cache.register(NODE_ID_1, src)
        cache.register(NODE_ID_2, dst)
        val eid = storage.addEdge(src, dst, EDGE_TAG_1)

        val edge = cache.edge(eid)

        assertEquals(NODE_ID_1, edge.srcNid)
        assertEquals(NODE_ID_2, edge.dstNid)
        assertEquals(EDGE_TAG_1, edge.eTag)
        assertEquals(eid, edge.storageId)
        assertSame(edge, cache.edge(eid))
    }

    @Test
    fun `registeredEdge reads the structure once and answers the cached wrapper without a read`() {
        var structureReads = 0
        val counted =
            object : IStorage by storage {
                override fun getEdgeStructure(id: Int) = storage.getEdgeStructure(id).also { structureReads++ }
            }
        val counting = GraphEntityCache(counted, { TestNode() }, { TestEdge() }) { it in ownedRows }
        val src = storage.addNode()
        val dst = storage.addNode()
        counting.register(NODE_ID_1, src)
        counting.register(NODE_ID_2, dst)
        val eid = storage.addEdge(src, dst, EDGE_TAG_1)

        val edge = checkNotNull(counting.registeredEdge(eid))

        assertEquals(1, structureReads)
        assertEquals(NODE_ID_1, edge.srcNid)
        assertEquals(NODE_ID_2, edge.dstNid)
        assertSame(edge, counting.registeredEdge(eid))
        assertSame(edge, counting.edge(eid))
        assertEquals(1, structureReads)
    }

    @Test
    fun `registeredEdge is null while an endpoint is unregistered, with and without a cached wrapper`() {
        val src = storage.addNode()
        val dst = storage.addNode()
        cache.register(NODE_ID_1, src)
        val eid = storage.addEdge(src, dst, EDGE_TAG_1)
        assertNull(cache.registeredEdge(eid))

        val target = cache.register(NODE_ID_2, dst)
        val edge = checkNotNull(cache.registeredEdge(eid))
        cache.removeNode(target)

        assertNull(cache.registeredEdge(eid))
        cache.register(NODE_ID_2, dst)
        assertSame(edge, cache.registeredEdge(eid))
    }

    @Test
    fun `evictEdge drops the cached wrapper so the next call rebinds`() {
        val src = storage.addNode()
        val dst = storage.addNode()
        cache.register(NODE_ID_1, src)
        cache.register(NODE_ID_2, dst)
        val eid = storage.addEdge(src, dst, EDGE_TAG_1)
        val before = cache.edge(eid)

        cache.evictEdge(eid)

        assertNotSame(before, cache.edge(eid))
    }

    @Test
    fun `removeNode drops both index entries`() {
        val sid = storage.addNode()
        val entry = cache.register(NODE_ID_1, sid)

        cache.removeNode(entry)

        assertFalse(cache.containsNode(NODE_ID_1))
        assertFalse(cache.containsStorageId(sid))
        assertTrue(cache.entries.isEmpty())
    }

    @Test
    fun `clear empties indexes and edge cache`() {
        val src = storage.addNode()
        val dst = storage.addNode()
        cache.register(NODE_ID_1, src)
        cache.register(NODE_ID_2, dst)
        val eid = storage.addEdge(src, dst, EDGE_TAG_1)
        val before = cache.edge(eid)

        cache.clear()

        assertTrue(cache.nodeIds.isEmpty())
        assertFalse(cache.containsStorageId(src))
        cache.register(NODE_ID_1, src)
        cache.register(NODE_ID_2, dst)
        assertNotSame(before, cache.edge(eid))
    }

    @Test
    fun `onRevert drops removed nodes and ignores storage IDs of other graphs`() {
        val kept = storage.addNode()
        val removed = storage.addNode()
        val foreign = storage.addNode()
        cache.register(NODE_ID_1, kept)
        cache.register(NODE_ID_2, removed)

        cache.onRevert(notice(removedNodes = setOf(removed, foreign)))

        assertEquals(setOf(NODE_ID_1), cache.nodeIds)
    }

    @Test
    fun `onRevert drops removed edge wrappers so the next call rebinds`() {
        val src = storage.addNode()
        val dst = storage.addNode()
        cache.register(NODE_ID_1, src)
        cache.register(NODE_ID_2, dst)
        val eid = storage.addEdge(src, dst, EDGE_TAG_1)
        val before = cache.edge(eid)

        cache.onRevert(notice(removedEdges = setOf(eid)))

        assertNotSame(before, cache.edge(eid))
    }

    @Test
    fun `onRevert drops a restored node whose row lost the owner mark`() {
        val marked = storage.addNode()
        val unmarked = storage.addNode()
        val foreign = storage.addNode()
        cache.register(NODE_ID_1, marked)
        cache.register(NODE_ID_2, unmarked)
        ownedRows += marked

        cache.onRevert(notice(restoredNodes = setOf(marked, unmarked, foreign)))

        assertEquals(setOf(NODE_ID_1), cache.nodeIds)
        assertFalse(cache.containsStorageId(unmarked))
    }

    @Test
    fun `onRevert registers an owned restored row that has no entry`() {
        val row = storage.addNode(mapOf(AbcMultipleGraph.PROP_NODE_ID to NODE_ID_1.strVal))
        ownedRows += row

        cache.onRevert(notice(restoredNodes = setOf(row)))

        assertEquals(row, cache.entryOf(NODE_ID_1)?.storageId)
        assertTrue(cache.containsStorageId(row))
    }

    @Test
    fun `onRevert returns only the storage IDs it newly registered`() {
        val kept = storage.addNode(mapOf(AbcMultipleGraph.PROP_NODE_ID to NODE_ID_1.strVal))
        val added = storage.addNode(mapOf(AbcMultipleGraph.PROP_NODE_ID to NODE_ID_2.strVal))
        cache.register(NODE_ID_1, kept)
        ownedRows += listOf(kept, added)

        val registered = cache.onRevert(notice(restoredNodes = setOf(kept, added)))

        assertEquals(setOf(added), registered)
    }

    @Test
    fun `onRevert keeps the entry of an owned restored row`() {
        val row = storage.addNode(mapOf(AbcMultipleGraph.PROP_NODE_ID to NODE_ID_1.strVal))
        val entry = cache.register(NODE_ID_1, row)
        ownedRows += row

        cache.onRevert(notice(restoredNodes = setOf(row)))

        assertSame(entry, cache.entryOf(NODE_ID_1))
    }

    private fun notice(
        removedNodes: Set<Int> = emptySet(),
        removedEdges: Set<Int> = emptySet(),
        restoredNodes: Set<Int> = emptySet(),
    ) = RevertNotice(
        removed = StorageEntityIds(removedNodes, removedEdges),
        restored = StorageEntityIds(restoredNodes, emptySet()),
        edgeStructuresBefore = emptyMap(),
    )
}
