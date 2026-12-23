package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.value.IntVal
import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.intVal
import edu.jhu.cobra.commons.value.strVal
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/*
 * White-box tests for MapDBStorageImpl: graph structure consistency, delta writes, lifecycle, and counter restore on reopen.
 *
 * - `graphStructure stores serialized edges for both src and dst nodes`
 * - `graphStructure accumulates multiple edges for same node`
 * - `deleteEdge removes from graphStructure for both endpoints`
 * - `deleteEdge preserves other edges in graphStructure`
 * - `deleteNode removes graphStructure entry and cascades edge deletion`
 * - `setNodeProperties merges and null removes via PropertyMap update`
 * - `setEdgeProperties merges and null removes via PropertyMap update`
 * - `node properties persist across reads via EntityPropertyMap`
 * - `self loop edge stored under single node in graphStructure`
 * - `deleteNode removes self loop edge`
 * - `clear succeeds on fresh storage`
 * - `clear succeeds after adding and clearing data`
 * - `double close does not throw`
 * - `memoryDB config creates working storage`
 * - `addNode after reopen from file does not reuse persisted node IDs` -- node counter restore
 * - `addEdge after reopen from file does not reuse persisted edge IDs` -- edge counter restore
 * - `edge structure and adjacency survive reopen from file` -- structure persistence
 * - `metadata survives reopen from file` -- metadata persistence
 * - `criticalSectionLock is null for the single-threaded storage`
 */
internal class MapDBStorageImplTest {
    private lateinit var storage: MapDBStorageImpl

    @BeforeTest
    fun setUp() {
        storage = MapDBStorageImpl { memoryDB() }
    }

    @AfterTest
    fun tearDown() {
        storage.close()
    }

    // -- graphStructure consistency after addEdge --

    @Test
    fun `graphStructure stores serialized edges for both src and dst nodes`() {
        val n1 = storage.addNode()
        val n2 = storage.addNode()
        val e = storage.addEdge(n1, n2, "e12")
        assertEquals(setOf(e), storage.getOutgoingEdges(n1))
        assertEquals(setOf(e), storage.getIncomingEdges(n2))
    }

    @Test
    fun `graphStructure accumulates multiple edges for same node`() {
        val n1 = storage.addNode()
        val n2 = storage.addNode()
        val n3 = storage.addNode()
        val e12 = storage.addEdge(n1, n2, "e12")
        val e13 = storage.addEdge(n1, n3, "e13")
        val outgoing = storage.getOutgoingEdges(n1)
        assertEquals(2, outgoing.size)
        assertTrue(outgoing.contains(e12))
        assertTrue(outgoing.contains(e13))
    }

    // -- graphStructure cleanup after deleteEdge --

    @Test
    fun `deleteEdge removes from graphStructure for both endpoints`() {
        val n1 = storage.addNode()
        val n2 = storage.addNode()
        val e = storage.addEdge(n1, n2, "e12")
        storage.atomic { storage.deleteEdge(e) }
        assertTrue(storage.getOutgoingEdges(n1).isEmpty())
        assertTrue(storage.getIncomingEdges(n2).isEmpty())
    }

    @Test
    fun `deleteEdge preserves other edges in graphStructure`() {
        val n1 = storage.addNode()
        val n2 = storage.addNode()
        val n3 = storage.addNode()
        val e12 = storage.addEdge(n1, n2, "e12")
        val e13 = storage.addEdge(n1, n3, "e13")
        storage.atomic { storage.deleteEdge(e12) }
        assertEquals(setOf(e13), storage.getOutgoingEdges(n1))
    }

    // -- graphStructure cleanup after deleteNode --

    @Test
    fun `deleteNode removes graphStructure entry and cascades edge deletion`() {
        val n1 = storage.addNode()
        val n2 = storage.addNode()
        val n3 = storage.addNode()
        val e12 = storage.addEdge(n1, n2, "e12")
        val e13 = storage.addEdge(n1, n3, "e13")
        val e23 = storage.addEdge(n2, n3, "e23")

        storage.atomic { storage.deleteNode(n1) }

        assertFalse(storage.containsEdge(e12))
        assertFalse(storage.containsEdge(e13))
        assertTrue(storage.containsEdge(e23))
        assertTrue(storage.getIncomingEdges(n2).isEmpty())
        assertEquals(setOf(e23), storage.getOutgoingEdges(n2))
    }

    // -- setProperties incremental delta pattern --

    @Test
    fun `setNodeProperties merges and null removes via PropertyMap update`() {
        val n = storage.addNode(mapOf("a" to 1.intVal, "b" to 2.intVal))
        storage.atomic { storage.setNodeProperties(n, mapOf("a" to null, "c" to 3.intVal)) }
        val props = storage.getNodeProperties(n)
        assertNull(props["a"])
        assertEquals(2, (props["b"] as IntVal).core)
        assertEquals(3, (props["c"] as IntVal).core)
    }

    @Test
    fun `setEdgeProperties merges and null removes via PropertyMap update`() {
        val n1 = storage.addNode()
        val n2 = storage.addNode()
        val e = storage.addEdge(n1, n2, "e", mapOf("x" to "old".strVal, "y" to "keep".strVal))
        storage.atomic { storage.setEdgeProperties(e, mapOf("x" to null, "z" to "new".strVal)) }
        val props = storage.getEdgeProperties(e)
        assertNull(props["x"])
        assertEquals("keep", (props["y"] as StrVal).core)
        assertEquals("new", (props["z"] as StrVal).core)
    }

    // -- EntityPropertyMap backed by MapDB --

    @Test
    fun `node properties persist across reads via EntityPropertyMap`() {
        val n = storage.addNode(mapOf("key" to "value".strVal))
        val props1 = storage.getNodeProperties(n)
        val props2 = storage.getNodeProperties(n)
        assertEquals(props1, props2)
    }

    // -- Self-loop edge --

    @Test
    fun `self loop edge stored under single node in graphStructure`() {
        val n = storage.addNode()
        val selfEdge = storage.addEdge(n, n, "self")
        assertTrue(selfEdge in storage.getOutgoingEdges(n))
        assertTrue(selfEdge in storage.getIncomingEdges(n))
    }

    @Test
    fun `deleteNode removes self loop edge`() {
        val n = storage.addNode()
        val selfEdge = storage.addEdge(n, n, "self")
        storage.atomic { storage.deleteNode(n) }
        assertFalse(storage.containsNode(n))
        assertFalse(storage.containsEdge(selfEdge))
    }

    // -- clear --

    @Test
    fun `clear succeeds on fresh storage`() {
        storage.clear()
    }

    @Test
    fun `clear succeeds after adding and clearing data`() {
        val n1 = storage.addNode()
        val n2 = storage.addNode()
        storage.addEdge(n1, n2, "e12")
        storage.setMeta("key", "val".strVal)
        storage.clear()
        assertEquals(0, storage.nodeIDs.size)
        assertEquals(0, storage.edgeIDs.size)
        assertTrue(storage.metaNames.isEmpty())
    }

    // -- close --

    @Test
    fun `double close does not throw`() {
        storage.close()
        storage.close()
    }

    // -- Config --

    @Test
    fun `memoryDB config creates working storage`() {
        val memStorage = MapDBStorageImpl { memoryDB() }
        memStorage.addNode()
        assertEquals(1, memStorage.nodeIDs.size)
    }

    // -- Counter restore on reopen --

    @Test
    fun `addNode after reopen from file does not reuse persisted node IDs`() {
        val dbFile = createTempDirectory("mapdb-reopen").resolve("nodes.db").toFile()
        val first = MapDBStorageImpl { fileDB(dbFile) }
        val persisted = first.addNode(mapOf("name" to "original".strVal))
        first.close()
        val reopened = MapDBStorageImpl { fileDB(dbFile) }
        try {
            val fresh = reopened.addNode(mapOf("name" to "new".strVal))
            assertNotEquals(persisted, fresh)
            assertEquals("original", (reopened.getNodeProperties(persisted)["name"] as StrVal).core)
        } finally {
            reopened.close()
        }
    }

    @Test
    fun `addEdge after reopen from file does not reuse persisted edge IDs`() {
        val dbFile = createTempDirectory("mapdb-reopen").resolve("edges.db").toFile()
        val first = MapDBStorageImpl { fileDB(dbFile) }
        val src = first.addNode()
        val dst = first.addNode()
        val persisted = first.addEdge(src, dst, "rel", mapOf("w" to "original".strVal))
        first.close()
        val reopened = MapDBStorageImpl { fileDB(dbFile) }
        try {
            val newSrc = reopened.addNode()
            val newDst = reopened.addNode()
            val fresh = reopened.addEdge(newSrc, newDst, "rel", mapOf("w" to "new".strVal))
            assertNotEquals(persisted, fresh)
            assertEquals("original", (reopened.getEdgeProperties(persisted)["w"] as StrVal).core)
        } finally {
            reopened.close()
        }
    }

    @Test
    fun `edge structure and adjacency survive reopen from file`() {
        val dbFile = createTempDirectory("mapdb-reopen").resolve("structure.db").toFile()
        val first = MapDBStorageImpl { fileDB(dbFile) }
        val src = first.addNode()
        val dst = first.addNode()
        val edge = first.addEdge(src, dst, "rel")
        first.close()
        val reopened = MapDBStorageImpl { fileDB(dbFile) }
        try {
            val structure = reopened.getEdgeStructure(edge)
            assertEquals(src, structure.src)
            assertEquals(dst, structure.dst)
            assertEquals("rel", structure.tag)
            assertEquals(setOf(edge), reopened.getOutgoingEdges(src))
            assertEquals(setOf(edge), reopened.getIncomingEdges(dst))
        } finally {
            reopened.close()
        }
    }

    @Test
    fun `metadata survives reopen from file`() {
        val dbFile = createTempDirectory("mapdb-reopen").resolve("meta.db").toFile()
        val first = MapDBStorageImpl { fileDB(dbFile) }
        first.setMeta("key", "value".strVal)
        first.close()
        val reopened = MapDBStorageImpl { fileDB(dbFile) }
        try {
            assertEquals("value", (reopened.getMeta("key") as StrVal).core)
            assertEquals(setOf("key"), reopened.metaNames)
        } finally {
            reopened.close()
        }
    }

    @Test
    fun `criticalSectionLock is null for the single-threaded storage`() {
        assertNull(storage.criticalSectionLock)
    }
}
