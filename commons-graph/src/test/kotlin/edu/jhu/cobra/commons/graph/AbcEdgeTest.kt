package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.GraphFixtures.TestEdge
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.poset.Label
import edu.jhu.cobra.commons.graph.storage.NativeStorageImpl
import edu.jhu.cobra.commons.value.FloatVal
import edu.jhu.cobra.commons.value.IntVal
import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.floatVal
import edu.jhu.cobra.commons.value.intVal
import edu.jhu.cobra.commons.value.strVal
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Black-box tests for AbcEdge: bind, id computation, labels property, property access,
 * equals/hashCode, toString.
 *
 * - `id returns src-tag-dst format` — verifies derived edge ID
 * - `id differs when tag differs` — verifies tag contribution to ID
 * - `srcNid returns source node ID` — verifies bind injection
 * - `dstNid returns destination node ID` — verifies bind injection
 * - `eTag returns edge tag` — verifies bind injection
 * - `type returns subclass-defined type` — verifies abstract type override
 * - `labels returns empty set when no labels assigned` — verifies default labels
 * - `labels set and get round-trips` — verifies labels write-read
 * - `get returns value for existing property` — verifies property read
 * - `get returns null for absent property` — verifies absent returns null
 * - `set stores property` — verifies property write
 * - `set null removes property` — verifies null removes
 * - `contains returns true for existing property` — verifies present key
 * - `contains returns false for absent property` — verifies missing key
 * - `asMap returns empty map when no properties` — verifies empty initial state
 * - `asMap returns all properties` — verifies complete map
 * - `asMap returns snapshot unaffected by later writes` — verifies snapshot semantics
 * - `update sets multiple properties` — verifies bulk update
 * - `update null values remove properties` — verifies null entries remove keys
 * - `equals returns true for same id` — verifies equality by derived edge ID
 * - `equals returns false for different id` — verifies inequality
 * - `equals returns true for same id across storages` — identity is domain-level, not storage-level
 * - `equals returns false for non-edge object` — verifies type guard
 * - `equals returns false for distinct triples with colliding id strings` — delimiter collision guard
 * - `toString includes src-tag-dst and type` — verifies string format
 */
internal class AbcEdgeTest {
    private lateinit var storage: NativeStorageImpl
    private lateinit var edge: TestEdge
    private var srcSid: Int = -1
    private var dstSid: Int = -1

    @BeforeTest
    fun setUp() {
        storage = NativeStorageImpl()
        srcSid = storage.addNode()
        dstSid = storage.addNode()
        val eid = storage.addEdge(srcSid, dstSid, "calls")
        edge = TestEdge()
        edge.bind(storage, eid, "srcNode", "dstNode", "calls")
    }

    // region Identity

    @Test
    fun `id returns src-tag-dst format`() {
        assertEquals("srcNode-calls-dstNode", edge.id)
    }

    @Test
    fun `id differs when tag differs`() {
        val eid2 = storage.addEdge(srcSid, dstSid, "reads")
        val edge2 = TestEdge()
        edge2.bind(storage, eid2, "srcNode", "dstNode", "reads")

        assertNotEquals(edge.id, edge2.id)
    }

    @Test
    fun `srcNid returns source node ID`() {
        assertEquals("srcNode", edge.srcNid)
    }

    @Test
    fun `dstNid returns destination node ID`() {
        assertEquals("dstNode", edge.dstNid)
    }

    @Test
    fun `eTag returns edge tag`() {
        assertEquals("calls", edge.eTag)
    }

    @Test
    fun `type returns subclass-defined type`() {
        assertEquals("TestEdge", edge.type.name)
    }

    // endregion

    // region Labels

    @Test
    fun `labels returns empty set when no labels assigned`() {
        assertTrue(edge.labels.isEmpty())
    }

    @Test
    fun `labels set and get round-trips`() {
        val labels = setOf(Label("v1"), Label("v2"))

        storage.atomic { edge.recordStoredLabels(labels) }

        assertEquals(labels, edge.labels)
    }

    // endregion

    // region Property access

    @Test
    fun `get returns value for existing property`() {
        storage.atomic { edge["weight"] = 3.14.floatVal }

        assertEquals(3.14, (edge["weight"] as FloatVal).core)
    }

    @Test
    fun `get returns null for absent property`() {
        assertNull(edge["missing"])
    }

    @Test
    fun `set stores property`() {
        storage.atomic { edge["tag"] = "important".strVal }

        assertEquals("important", (edge["tag"] as StrVal).core)
    }

    @Test
    fun `set null removes property`() {
        storage.atomic { edge["tag"] = "important".strVal }

        storage.atomic { edge["tag"] = null }

        assertNull(edge["tag"])
        assertFalse("tag" in edge)
    }

    @Test
    fun `contains returns true for existing property`() {
        storage.atomic { edge["weight"] = 1.0.floatVal }

        assertTrue("weight" in edge)
    }

    @Test
    fun `contains returns false for absent property`() {
        assertFalse("missing" in edge)
    }

    @Test
    fun `asMap returns empty map when no properties`() {
        assertTrue(edge.asMap().isEmpty())
    }

    @Test
    fun `asMap returns all properties`() {
        storage.atomic { edge["a"] = "x".strVal }
        storage.atomic { edge["b"] = 2.intVal }

        val map = edge.asMap()

        assertEquals(2, map.size)
    }

    @Test
    fun `asMap returns snapshot unaffected by later writes`() {
        storage.atomic { edge["a"] = "x".strVal }

        val map = edge.asMap()
        storage.atomic { edge["b"] = "y".strVal }

        assertEquals(1, map.size)
    }

    @Test
    fun `update sets multiple properties`() {
        storage.atomic { edge.update(mapOf("a" to "x".strVal, "b" to 1.intVal)) }

        assertEquals("x", (edge["a"] as StrVal).core)
        assertEquals(1L, (edge["b"] as IntVal).core)
    }

    @Test
    fun `update null values remove properties`() {
        storage.atomic { edge["a"] = "x".strVal }
        storage.atomic { edge["b"] = 1.intVal }

        storage.atomic { edge.update(mapOf("a" to null, "b" to 2.intVal)) }

        assertNull(edge["a"])
        assertEquals(2L, (edge["b"] as IntVal).core)
    }

    // endregion

    // region Equals / hashCode / toString

    @Test
    fun `equals returns true for same id`() {
        val other = TestEdge()
        other.bind(storage, edge.storageId, "srcNode", "dstNode", "calls")

        assertEquals(edge, other)
    }

    @Test
    fun `equals returns false for different id`() {
        val eid2 = storage.addEdge(srcSid, dstSid, "other")
        val other = TestEdge()
        other.bind(storage, eid2, "srcNode", "dstNode", "other")

        assertNotEquals(edge, other)
    }

    @Test
    fun `equals returns true for same id across storages`() {
        val otherStorage = NativeStorageImpl()
        val s = otherStorage.addNode()
        val d = otherStorage.addNode()
        // Spacer edge shifts the counter so the two storages assign different storage IDs.
        otherStorage.addEdge(s, d, "spacer")
        val eid = otherStorage.addEdge(s, d, "calls")
        val other = TestEdge()
        other.bind(otherStorage, eid, "srcNode", "dstNode", "calls")

        assertEquals(edge, other)
        assertEquals(edge.hashCode(), other.hashCode())
    }

    @Test
    fun `equals returns false for distinct triples with colliding id strings`() {
        // Both triples join to the string "a-b-c-d": ("a-b", "d", tag "c") vs ("a", "d", tag "b-c").
        val eid1 = storage.addEdge(srcSid, dstSid, "c")
        val first = TestEdge()
        first.bind(storage, eid1, "a-b", "d", "c")
        val eid2 = storage.addEdge(srcSid, dstSid, "b-c")
        val second = TestEdge()
        second.bind(storage, eid2, "a", "d", "b-c")

        assertNotEquals(first, second)
    }

    @Test
    fun `equals returns false for non-edge object`() {
        assertNotEquals<Any>(edge, "not an edge")
    }

    @Test
    fun `toString includes src-tag-dst and type`() {
        val str = edge.toString()

        assertTrue(str.contains("calls"))
        assertTrue(str.contains("TestEdge"))
    }

    // endregion
}
