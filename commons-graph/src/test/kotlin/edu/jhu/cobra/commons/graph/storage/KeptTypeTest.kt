package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.EntityNotExistException
import edu.jhu.cobra.commons.graph.GraphFixtures.NODE_ID_1
import edu.jhu.cobra.commons.graph.GraphFixtures.NODE_ID_2
import edu.jhu.cobra.commons.graph.GraphFixtures.TestMultipleGraph
import edu.jhu.cobra.commons.graph.GraphFixtures.TestNode
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.Kind
import edu.jhu.cobra.commons.graph.TypeProperty
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.strVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class KeptTypeTest {
    private val field = TypeProperty<TestNode, Kind>("kind", Kind.SOURCE)

    private val storages: Map<String, () -> IStorage> = mapOf(
        "native" to { NativeStorageImpl() },
        "concurrent" to { NativeConcurStorageImpl() },
        "layered" to { LayeredStorageImpl() },
        "access" to { createGraphStorage() },
        "view" to { InterpretationStorage(createGraphStorage(), ::graphWriteMerge) },
        "buffer" to { InterpretationStorage(createGraphStorage(), ::graphWriteMerge).also { it.openBuffer() } },
    )

    private class CountedReads(private val storage: IStorage) : IStorage by storage {
        var reads = 0

        override fun getNodeProperty(id: Int, name: String): IValue? {
            if (name == "kind") reads++
            return storage.getNodeProperty(id, name)
        }
    }

    private fun typedNode(storage: IStorage): TestNode =
        TestMultipleGraph(storage).addNode(NODE_ID_1).also { storage.atomic { field.set(it, Kind.SINK) } }

    private fun IStorage.write(node: TestNode, value: IValue?): Unit =
        atomic { setNodeProperties(node.storageId, mapOf("kind" to value)) }

    @Test
    fun `only the first read of a present type reaches the storage`() {
        for ((name, create) in storages) {
            val storage = CountedReads(create())
            val node = typedNode(storage)
            storage.reads = 0
            repeat(3) { assertEquals(Kind.SINK, field.get(node), name) }
            assertEquals(1, storage.reads, name)
            storage.write(node, null)
            storage.reads = 0
            repeat(3) { assertEquals(Kind.SOURCE, field.get(node), name) }
            assertEquals(3, storage.reads, "$name: an absent type is read every time")
        }
    }

    @Test
    fun `a write past the node object and a deletion end its type`() {
        for ((name, create) in storages) {
            val storage = create()
            val node = typedNode(storage)
            for (value in listOf("SOURCE", null, "SINK", "unknown", "SINK").map { it?.strVal }) {
                storage.write(node, value)
                val expected = if (value == "SINK".strVal) Kind.SINK else Kind.SOURCE
                repeat(2) { assertEquals(expected, field.get(node), "$name $value") }
            }
            storage.atomic { storage.deleteNode(node.storageId) }
            assertFailsWith<EntityNotExistException>(name) { field.get(node) }
        }
    }

    @Test
    fun `a clear ends the types of a storage that sends no revert notice`() {
        for (storage in listOf(NativeStorageImpl(), NativeConcurStorageImpl())) {
            val node = typedNode(storage)
            assertEquals(Kind.SINK, field.get(node))
            storage.clear()
            assertFailsWith<EntityNotExistException> { field.get(node) }
        }
    }

    @Test
    fun `kept types end only when a present type changes or a node is deleted`() {
        for ((name, create) in storages) {
            val storage = create()
            val types = checkNotNull(storage.origin.keptTypes)
            val graph = TestMultipleGraph(storage)
            val node = graph.addNode(NODE_ID_1)
            assertEquals(Kind.SOURCE, field.get(node))
            fun ends(action: () -> Unit): Int = types.ended.let { before -> action().let { types.ended - before } }
            assertEquals(0, ends { storage.write(node, "SINK".strVal) }, "$name: a first type")
            assertEquals(0, ends { storage.write(node, "SINK".strVal) }, "$name: an equal type")
            assertEquals(0, ends { storage.atomic { node["other"] = "x".strVal } }, "$name: another property")
            assertEquals(0, ends { graph.addNode(NODE_ID_2) }, "$name: a new node")
            assertEquals(1, ends { storage.write(node, "SOURCE".strVal) }, "$name: another type")
            assertEquals(1, ends { storage.write(node, null) }, "$name: a removed type")
            assertEquals(1, ends { storage.atomic { graph.delNode(NODE_ID_2) } }, "$name: a deletion")
        }
    }

    @Test
    fun `a read inside a critical section keeps no type`() {
        val storage = createGraphStorage()
        val node = typedNode(storage)
        storage.criticalSection { assertEquals(Kind.SINK, field.get(node)) }
        assertEquals(null, node.keptType(field))
        field.get(node)
        assertEquals(Kind.SINK, node.keptType(field))
        storage.criticalSection { assertEquals(Kind.SINK, field.get(node)) }
    }

    @Test
    fun `a node object keeps no type without an origin or a graph that can end it`() {
        val foreign = object : IStorage by NativeStorageImpl() {
            override val origin = StorageOrigin.create()
        }
        val storage = NativeStorageImpl()
        val unregistered = TestMultipleGraph(storage, "other").readNode(typedNode(storage))
        val reads = mapOf("foreign" to typedNode(foreign), "unregistered" to unregistered)
        for ((name, read) in reads) {
            repeat(2) { assertEquals(Kind.SINK, field.get(read), name) }
            assertEquals(null, read.keptType(field), name)
        }
    }
}
