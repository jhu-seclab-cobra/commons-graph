/*
 * Registered graph view tests.
 * - `reuse admitted text through graph reads and revert` checks node, edge, membership and snapshot reads.
 * - `detach mutable extensions at the graph boundary` checks nested aliases and stored NullVal.
 */
package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.storage.LayeredStorageImpl
import edu.jhu.cobra.commons.graph.storage.PropertyCodec
import edu.jhu.cobra.commons.graph.storage.PropertyKey
import edu.jhu.cobra.commons.graph.storage.StorageAccess
import edu.jhu.cobra.commons.graph.storage.StorageSchema
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.ListVal
import edu.jhu.cobra.commons.value.NullVal
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

internal class RegisteredGraphViewTest {
    @Test
    fun `reuse admitted text through graph reads and revert`() {
        val codec = GraphText()
        val key = PropertyKey("type", String::class, codec)
        StorageAccess(LayeredStorageImpl(StorageSchema(listOf(key)))).use { storage ->
            val graph = GraphFixtures.TestMultipleGraph(storage)
            val node = graph.addNode("a")
            val edge = graph.addEdge(node.id, node.id, "loop")
            storage.atomic { node[key.name] = StrVal("node") }
            storage.atomic { edge[key.name] = StrVal("edge") }
            storage.freeze()
            val before = codec.encodes
            val original = edge[key.name]
            assertEquals(StrVal("EDGE"), original)
            assertEquals(StrVal("NODE"), node[key.name])
            assertTrue(key.name in edge)
            assertTrue(key.name in node)
            assertSame(original, edge.asMap()[key.name])
            assertSame(node[key.name], node.asMap()[key.name])
            assertEquals(before, codec.encodes)
            storage.atomic { edge[key.name] = null }
            assertFalse(key.name in edge)
            storage.atomic { storage.clearActiveLayer() }
            assertSame(original, edge[key.name])
            assertEquals(before, codec.encodes)
        }
    }

    @Test
    fun `detach mutable extensions at the graph boundary`() {
        StorageAccess(LayeredStorageImpl(StorageSchema(emptyList()))).use { storage ->
            val graph = GraphFixtures.TestMultipleGraph(storage)
            val node = graph.addNode("a")
            val edge = graph.addEdge(node.id, node.id, "loop")
            for (entity in listOf(node, edge)) {
                val values = ListVal(listOf(ListVal(StrVal("a"))))
                storage.atomic { entity["values"] = values }
                storage.atomic { entity["null"] = NullVal }
                ((entity["values"] as ListVal).single() as ListVal).clear()
                (entity.asMap().getValue("values") as ListVal).clear()
                assertEquals(values, entity["values"])
                assertTrue("null" in entity)
                assertFalse("absent" in entity)
            }
        }
    }
}

private class GraphText : PropertyCodec<String> {
    var encodes = 0

    override fun capture(value: String): String = value

    override fun decode(value: IValue): String = (value as StrVal).core.uppercase()

    override fun encode(value: String): IValue {
        encodes++
        return StrVal(value)
    }
}
