package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.value.intVal
import kotlin.test.Test
import kotlin.test.assertEquals

/*
 * The order of a storage's collections depends only on the calls made on it (design-storage.md IStorage). A salted
 * immutable collection gives another order in each process, so each test compares with the unsalted plain storage.
 *
 * - `equal calls list IDs and names in the order of the plain storage` -- node IDs, edge IDs and metadata names
 * - `equal calls list properties in the order of their first set` -- node and edge rows, also through StorageAccess
 */
internal class StorageEnumerationOrderTest {
    private val names = (1..COUNT).map { "name$it" }
    private val row = names.associateWith { it.length.intVal }

    private fun <S : IStorage> fill(storage: S): S {
        val nodes = List(COUNT) { storage.addNode() }
        for (node in nodes) storage.addEdge(node, nodes.first(), "rel")
        for (name in names) storage.setMeta(name, 1.intVal)
        return storage
    }

    private fun orders(storage: IStorage) =
        listOf(storage.nodeIDs.toList(), storage.edgeIDs.toList(), storage.metaNames.toList())

    @Test
    fun `equal calls list IDs and names in the order of the plain storage`() {
        val expected = orders(fill(NativeStorageImpl()))

        val layered = fill(LayeredStorageImpl())

        assertEquals(expected, orders(fill(NativeConcurStorageImpl())))
        assertEquals(expected, orders(layered))
        layered.freeze()
        assertEquals(expected, orders(layered))
    }

    @Test
    fun `equal calls list properties in the order of their first set`() {
        val storage = LayeredStorageImpl(StorageSchema(emptyList()))
        val node = storage.addNode(row)
        val edge = storage.addEdge(node, node, "rel", row)

        assertEquals(names, storage.getNodeProperties(node).keys.toList())
        assertEquals(names, storage.getEdgeProperties(edge).keys.toList())
        StorageAccess(storage).use { access ->
            assertEquals(names, access.getNodeContents(node).keys.toList())
            assertEquals(names, access.getNodeProperties(node).keys.toList())
            assertEquals(names, access.getEdgeProperties(edge).keys.toList())
        }
    }

    private companion object {
        const val COUNT = 40
    }
}
