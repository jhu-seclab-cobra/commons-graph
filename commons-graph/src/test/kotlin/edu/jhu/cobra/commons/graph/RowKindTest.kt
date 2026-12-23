/*
 * Stored rows and schema.
 * - Classify Nodes and Edges beside Labels, including a Node carrying a label.
 * - Reject unknown rows and mixed endpoints without inventing a Node ID.
 * - Share schema keys across Graphs and reject malformed field values.
 * - Keep owner names immutable across capture and compatibility reads.
 */
package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.AbcMultipleGraph.Companion.RESERVED_NODE_PROPS
import edu.jhu.cobra.commons.graph.AbcMultipleGraph.Companion.nodeIdKey
import edu.jhu.cobra.commons.graph.GraphFixtures.TestMultipleGraph
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.poset.Label
import edu.jhu.cobra.commons.graph.poset.PosetDftImpl
import edu.jhu.cobra.commons.graph.storage.LayeredStorageImpl
import edu.jhu.cobra.commons.graph.storage.NativeStorageImpl
import edu.jhu.cobra.commons.graph.storage.PropertyValue
import edu.jhu.cobra.commons.graph.storage.StorageAccess
import edu.jhu.cobra.commons.graph.storage.StorageSchema
import edu.jhu.cobra.commons.graph.storage.textPropertyKey
import edu.jhu.cobra.commons.value.IntVal
import edu.jhu.cobra.commons.value.SetVal
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

internal class RowKindTest {
    @Test
    fun `distinguish graph rows from labels and parent links`() {
        val storage = NativeStorageImpl()
        val graph = TestMultipleGraph(storage)
        val node = graph.addNode("a")
        storage.atomic { node["label"] = StrVal("text") }
        val edge = graph.addEdge(node.id, node.id, "self")
        val poset = PosetDftImpl(storage)
        poset.setParents(Label("child"), mapOf("parent" to Label("root")))
        val label = checkNotNull(poset.resolveLabelId(Label("child")))
        assertEquals(RowKind.GRAPH_NODE, storage.getNodeRowKind(node.storageId))
        assertEquals("a", storage.getNodeId(node.storageId))
        assertEquals(RowKind.GRAPH_EDGE, storage.getEdgeRowKind(edge.storageId))
        assertEquals(RowKind.OTHER, storage.getNodeRowKind(label))
        assertEquals(RowKind.OTHER, storage.getEdgeRowKind(storage.getOutgoingEdges(label).single()))
        assertNull(storage.lookupNodeId(label))
        assertFailsWith<IllegalStateException> { storage.getNodeId(label) }
    }

    @Test
    fun `reject unknown rows and mixed endpoints`() {
        val storage = NativeStorageImpl()
        val unknown = storage.addNode(mapOf(nodeIdKey.name to IntVal(1)))
        assertNull(storage.lookupNodeId(unknown))
        assertFailsWith<IllegalStateException> { storage.getNodeRowKind(unknown) }
        val node = TestMultipleGraph(storage).addNode("a")
        val poset = PosetDftImpl(storage)
        poset.setParents(Label("root"), emptyMap())
        val label = checkNotNull(poset.resolveLabelId(Label("root")))
        val edge = storage.addEdge(node.storageId, label, "mixed")
        assertFailsWith<IllegalStateException> { storage.getEdgeRowKind(edge) }
        storage.atomic { storage.deleteNode(unknown) }
        assertFailsWith<EntityNotExistException> { storage.getNodeId(unknown) }
    }

    @Test
    fun `read shared graph fields and reject malformed values`() {
        val key = textPropertyKey("type")
        val schema = StorageSchema(listOf(nodeIdKey, nodeOwnersKey, key, textPropertyKey("type")))
        StorageAccess(LayeredStorageImpl(schema)).use { storage ->
            val node = TestMultipleGraph(storage, "one").addNode("a")
            storage.atomic { TestMultipleGraph(storage, "two").claimNode(node) }
            val row = node.storageId
            assertEquals(RESERVED_NODE_PROPS, storage.getNodeProperties(row).keys)
            assertEquals("a", storage.getNodeId(row))
            val owners = checkNotNull(storage.registered.getNodeContent(row, nodeOwnersKey.name))
            assertEquals(setOf("one", "two"), owners.get(nodeOwnersKey).names)
            storage.atomic { node[key.name] = StrVal("type") }
            assertEquals("type", storage.registered.getNodeContent(row, key.name)?.get(key))
            assertFailsWith<IllegalArgumentException> { storage.atomic { node[key.name] = IntVal(1) } }
            for (invalid in listOf(StrVal("one"), SetVal(IntVal(1)))) {
                assertFailsWith<IllegalArgumentException> {
                    storage.atomic { storage.setNodeProperties(row, mapOf(nodeOwnersKey.name to invalid)) }
                }
            }
            assertEquals(owners.snapshot(), storage.getNodeProperty(row, nodeOwnersKey.name))
        }
    }

    @Test
    fun `isolate captured owners from mutable inputs and snapshots`() {
        val names = linkedSetOf("one")
        val owners = OwnerNames.capture(names)
        val value = PropertyValue.capture(nodeOwnersKey, owners)
        names.clear()
        (value.snapshot() as SetVal).clear()
        assertEquals(OwnerNames.capture(setOf("one")), value.get(nodeOwnersKey))
        assertEquals(SetVal(StrVal("one")), value.snapshot())
    }
}
