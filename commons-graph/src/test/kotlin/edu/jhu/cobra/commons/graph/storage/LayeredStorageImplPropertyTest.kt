package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.EntityNotExistException
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.strVal
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/*
 * Black-box tests for LayeredStorageImpl: property access edge cases and null-delete cleanup.
 *
 * - `getNodeProperty returns null for absent property on active-only node` -- null return
 * - `getEdgeProperty returns null for absent property on active-only edge` -- null return
 * - `getNodeProperties returns empty map for node with no properties` -- empty props
 * - `getEdgeProperties returns empty map for edge with no properties` -- empty props
 * - `setNodeProperties throws EntityNotExistException for absent node` -- missing entity
 * - `setEdgeProperties throws EntityNotExistException for absent edge` -- missing entity
 * - `setNodeProperties with null value removes property from active` -- null delete
 * - `setEdgeProperties with null value removes property from active` -- null delete
 * - `getNodeProperties throws EntityNotExistException for absent node` -- missing entity
 * - `getEdgeProperties throws EntityNotExistException for absent edge` -- missing entity
 * - `getNodeProperty throws EntityNotExistException for absent node` -- missing entity
 * - `getEdgeProperty throws EntityNotExistException for absent edge` -- missing entity
 * - `getEdgeStructure throws EntityNotExistException for absent edge` -- missing entity
 * - `getIncomingEdges throws EntityNotExistException for absent node` -- missing entity
 * - `getOutgoingEdges throws EntityNotExistException for absent node` -- missing entity
 * - `setNodeProperties with null removes last property and empties the row` -- row cleanup
 * - `setEdgeProperties with null removes last property and empties the row` -- row cleanup
 * - `setEdgeProperties on frozen edge avoids full row` -- one-cell promotion does not copy unrelated properties
 * - `promoted edge point layers preserve inheritance` -- exact layers, deletion, revert and freeze agree
 * - `promoted edge transfer composes edits` -- a copied row includes inherited values and explicit deletion
 */
internal class LayeredStorageImplPropertyTest {
    private lateinit var storage: LayeredStorageImpl

    @BeforeTest
    fun setUp() {
        storage = LayeredStorageImpl()
    }

    // region Property access edge cases

    @Test
    fun `getNodeProperty returns null for absent property on active-only node`() {
        val node = storage.addNode()
        assertNull(storage.getNodeProperty(node, "nonexistent"))
    }

    @Test
    fun `getEdgeProperty returns null for absent property on active-only edge`() {
        val n1 = storage.addNode()
        val n2 = storage.addNode()
        val edge = storage.addEdge(n1, n2, "rel")
        assertNull(storage.getEdgeProperty(edge, "nonexistent"))
    }

    @Test
    fun `getNodeProperties returns empty map for node with no properties`() {
        val node = storage.addNode()
        val props = storage.getNodeProperties(node)
        assertTrue(props.isEmpty())
    }

    @Test
    fun `getEdgeProperties returns empty map for edge with no properties`() {
        val n1 = storage.addNode()
        val n2 = storage.addNode()
        val edge = storage.addEdge(n1, n2, "rel")
        val props = storage.getEdgeProperties(edge)
        assertTrue(props.isEmpty())
    }

    @Test
    fun `setNodeProperties throws EntityNotExistException for absent node`() {
        assertFailsWith<EntityNotExistException> {
            storage.atomic { storage.setNodeProperties(999, mapOf("k" to "v".strVal)) }
        }
    }

    @Test
    fun `setEdgeProperties throws EntityNotExistException for absent edge`() {
        assertFailsWith<EntityNotExistException> {
            storage.atomic { storage.setEdgeProperties(999, mapOf("k" to "v".strVal)) }
        }
    }

    @Test
    fun `setNodeProperties with null value removes property from active`() {
        val node = storage.addNode(mapOf("a" to "v1".strVal, "b" to "v2".strVal))
        storage.atomic { storage.setNodeProperties(node, mapOf("a" to null)) }
        assertNull(storage.getNodeProperty(node, "a"))
        assertEquals("v2", (storage.getNodeProperty(node, "b") as StrVal).core)
    }

    @Test
    fun `setEdgeProperties with null value removes property from active`() {
        val n1 = storage.addNode()
        val n2 = storage.addNode()
        val edge = storage.addEdge(n1, n2, "rel", mapOf("a" to "v1".strVal, "b" to "v2".strVal))
        storage.atomic { storage.setEdgeProperties(edge, mapOf("a" to null)) }
        assertNull(storage.getEdgeProperty(edge, "a"))
        assertEquals("v2", (storage.getEdgeProperty(edge, "b") as StrVal).core)
    }

    @Test
    fun `getNodeProperties throws EntityNotExistException for absent node`() {
        assertFailsWith<EntityNotExistException> { storage.getNodeProperties(999) }
    }

    @Test
    fun `getEdgeProperties throws EntityNotExistException for absent edge`() {
        assertFailsWith<EntityNotExistException> { storage.getEdgeProperties(999) }
    }

    @Test
    fun `getNodeProperty throws EntityNotExistException for absent node`() {
        assertFailsWith<EntityNotExistException> { storage.getNodeProperty(999, "k") }
    }

    @Test
    fun `getEdgeProperty throws EntityNotExistException for absent edge`() {
        assertFailsWith<EntityNotExistException> { storage.getEdgeProperty(999, "k") }
    }

    @Test
    fun `getEdgeStructure throws EntityNotExistException for absent edge`() {
        assertFailsWith<EntityNotExistException> { storage.getEdgeStructure(999) }
    }

    @Test
    fun `getIncomingEdges throws EntityNotExistException for absent node`() {
        assertFailsWith<EntityNotExistException> { storage.getIncomingEdges(999) }
    }

    @Test
    fun `getOutgoingEdges throws EntityNotExistException for absent node`() {
        assertFailsWith<EntityNotExistException> { storage.getOutgoingEdges(999) }
    }

    // endregion

    // region Property null-delete cleanup

    @Test
    fun `setNodeProperties with null removes last property and empties the row`() {
        val node = storage.addNode(mapOf("only" to "v".strVal))
        storage.atomic { storage.setNodeProperties(node, mapOf("only" to null)) }
        assertNull(storage.getNodeProperty(node, "only"))
        assertTrue(storage.getNodeProperties(node).isEmpty())
    }

    @Test
    fun `setEdgeProperties with null removes last property and empties the row`() {
        val n1 = storage.addNode()
        val n2 = storage.addNode()
        val edge = storage.addEdge(n1, n2, "rel", mapOf("only" to "v".strVal))
        storage.atomic { storage.setEdgeProperties(edge, mapOf("only" to null)) }
        assertNull(storage.getEdgeProperty(edge, "only"))
        assertTrue(storage.getEdgeProperties(edge).isEmpty())
    }

    @Test
    fun `setEdgeProperties on frozen edge avoids full row`() {
        val costs =
            listOf(0, 2, 4, 8).map { unrelated ->
                var rowReads = 0
                var rowEntries = 0
                val pointStorage =
                    LayeredStorageImpl {
                        val backing = NativeStorageImpl()
                        object : IStorage by backing {
                            override fun getEdgeProperties(id: Int): Map<String, edu.jhu.cobra.commons.value.IValue> {
                                val row = backing.getEdgeProperties(id)
                                rowReads++
                                rowEntries += row.size
                                return row
                            }
                        }
                    }
                val n1 = pointStorage.addNode()
                val n2 = pointStorage.addNode()
                val frozen = mutableMapOf("selected" to "old".strVal)
                repeat(unrelated) { frozen["unrelated-$it"] = "value".strVal }
                val edge = pointStorage.addEdge(n1, n2, "rel", frozen)
                pointStorage.freeze()
                rowReads = 0
                rowEntries = 0

                pointStorage.atomic { pointStorage.setEdgeProperties(edge, mapOf("selected" to "new".strVal)) }

                rowReads to rowEntries
            }

        assertEquals(List(4) { 0 to 0 }, costs)
    }

    @Test
    fun `promoted edge point layers preserve inheritance`() {
        val n1 = storage.addNode()
        val n2 = storage.addNode()
        val edge = storage.addEdge(n1, n2, "rel", mapOf("selected" to "old".strVal, "other" to "kept".strVal))
        storage.freeze()
        val before = StorageLayer.entries.map { storage.getEdgeProperty(edge, "selected", it) }
        storage.atomic { storage.setEdgeProperties(edge, mapOf("selected" to "new".strVal)) }
        val afterWrite = StorageLayer.entries.map { storage.getEdgeProperty(edge, "selected", it) }
        val inherited = storage.getEdgeProperty(edge, "other", StorageLayer.ACTIVE)
        val row = storage.getEdgeProperties(edge, StorageLayer.ACTIVE)
        storage.atomic { storage.setEdgeProperties(edge, mapOf("other" to null)) }
        val afterDelete = storage.getEdgeProperties(edge)
        storage.atomic { storage.clearActiveLayer() }
        val afterRevert = storage.getEdgeProperties(edge)
        storage.atomic { storage.setEdgeProperties(edge, mapOf("selected" to "new".strVal, "other" to null)) }
        storage.freeze()
        val afterFreeze = storage.getEdgeProperties(edge)

        assertEquals(
            listOf(
                listOf("old".strVal, null, "old".strVal),
                listOf("new".strVal, "new".strVal, "old".strVal),
                null,
                mapOf("selected" to "new".strVal, "other" to "kept".strVal),
                mapOf("selected" to "new".strVal),
                mapOf("selected" to "old".strVal, "other" to "kept".strVal),
                mapOf("selected" to "new".strVal),
            ),
            listOf(before, afterWrite, inherited, row, afterDelete, afterRevert, afterFreeze),
        )
    }

    @Test
    fun `promoted edge transfer composes edits`() {
        val n1 = storage.addNode()
        val n2 = storage.addNode()
        val edge =
            storage.addEdge(
                n1,
                n2,
                "rel",
                mapOf(
                    "selected" to "old".strVal,
                    "inherited" to "kept".strVal,
                    "deleted" to "gone".strVal,
                ),
            )
        storage.freeze()
        storage.atomic { storage.setEdgeProperties(edge, mapOf("selected" to "new".strVal, "deleted" to null)) }
        val copy = NativeStorageImpl()

        storage.transferTo(copy)

        assertEquals(
            mapOf("selected" to "new".strVal, "inherited" to "kept".strVal),
            copy.getEdgeProperties(copy.edgeIDs.single()),
        )
    }

    // endregion
}
