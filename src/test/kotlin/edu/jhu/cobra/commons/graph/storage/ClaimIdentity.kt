package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.AbcEdge
import edu.jhu.cobra.commons.graph.AbcMultipleGraph
import edu.jhu.cobra.commons.graph.AbcNode
import edu.jhu.cobra.commons.graph.GraphMergeLaws
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.TypeProperty
import edu.jhu.cobra.commons.graph.holdsRow
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Each implementation supplies fresh stores so equal row numbers cannot hide an ownership failure. */
internal abstract class ClaimIdentity {
    private val resources = ArrayDeque<AutoCloseable>()

    protected abstract fun createStorage(): IStorage

    protected fun <T : AutoCloseable> own(resource: T): T = resource.also { resources.addFirst(it) }

    @AfterTest
    fun closeStores() {
        for (resource in resources) resource.close()
    }

    @Test
    fun `reject identities from another storage with the same row and id`() {
        val left = createStorage()
        val right = createStorage()
        val first = ClaimGraph(left, "source").addNode("same")
        val second = ClaimGraph(right, "source").addNode("same")
        assertEquals(first.storageId, second.storageId)
        reject(left, first, second)
        reject(right, second, first)
    }

    @Test
    fun `a decorator accepts the original row`() {
        val original = contentStorage()
        accept(original, Decorator(original))
    }

    @Test
    fun `the original accepts a decorated row`() {
        val original = contentStorage()
        accept(Decorator(original), original)
    }

    @Test
    fun `two decorators share rows across nested delegates`() {
        val original = contentStorage()
        val left = Decorator(Decorator(original))
        val right = Decorator(original)
        accept(left, right, "left")
        accept(right, left, "right")
    }

    @Test
    fun `two interpretation views refuse equal logical rows in both directions`() {
        val base = contentStorage()
        val left = InterpretationStorage(base) { WriteMerge(object : GraphMergeLaws {}) }
        val right = InterpretationStorage(base) { WriteMerge(object : GraphMergeLaws {}) }
        val firstBuffer = left.openBuffer()
        val secondBuffer = right.openBuffer()
        try {
            val first = ClaimGraph(Decorator(left), "source").addNode("same")
            val second = ClaimGraph(Decorator(right), "source").addNode("same")
            assertEquals(first.storageId, second.storageId)
            reject(left, first, second)
            reject(right, second, first)
        } finally {
            secondBuffer.discard()
            firstBuffer.discard()
        }
    }

    private fun accept(source: IStorage, target: IStorage, id: String = "same") {
        val node = ClaimGraph(source, "source").addNode(id)
        val graph = ClaimGraph(target, "reader")
        assertEquals(node.storageId, graph.readNode(node).storageId)
        assertTrue(graph.holdsRow(node, requireClaim = false))
        val claimed = target.atomic { graph.claimNode(node) }
        assertEquals(node.storageId, claimed.storageId)
        assertTrue(graph.holdsRow(node, requireClaim = true))
        assertSame(claimed, graph.readNode(node))
        assertSame(claimed, target.atomic { graph.claimNode(node) })
        val typed = ClaimGraph(target, "typed")
        val result = target.atomic { typed.claimTyped(node, Kind.NODE, type) }
        assertEquals(node.storageId, result.storageId)
        assertEquals(Kind.NODE, result.type)
        assertSame(result, target.atomic { typed.claimTyped(node, Kind.NODE, type) })
    }

    private fun reject(storage: IStorage, local: ClaimNode, foreign: ClaimNode) {
        val graph = ClaimGraph(storage, "target")
        fun requireRejection() {
            val before = storage.getNodeProperties(local.storageId)
            assertFailsWith<IllegalArgumentException> { graph.readNode(foreign) }
            assertFailsWith<IllegalArgumentException> { storage.atomic { graph.claimNode(foreign) } }
            assertFailsWith<IllegalArgumentException> { storage.atomic { graph.claimTyped(foreign, Kind.NODE, type) } }
            assertFalse(graph.holdsRow(foreign, requireClaim = false))
            assertEquals(before, storage.getNodeProperties(local.storageId))
        }
        requireRejection()
        assertEquals(emptySet(), graph.nodeIDs)
        val registered = storage.atomic { graph.claimTyped(local, Kind.NODE, type) }
        requireRejection()
        assertSame(registered, graph.getNode(local.id))
    }

    // Plain backends supply the rows. Only the two private buffers need a schema to capture their own writes.
    private fun contentStorage(): RevertibleContentStorage {
        val rows = createStorage()
        if (rows is RevertibleContentStorage) return rows
        val schema = own(StorageAccess(LayeredStorageImpl(StorageSchema(emptyList()))))
        return object : RevertibleContentStorage, IStorage by rows {
            override val registered = schema.registered
            override val interpretation: InterpretationStorage? = null
            override fun addRevertListener(listener: RevertListener) =
                ((rows as? IRevertibleStorage) ?: schema).addRevertListener(listener)
        }
    }

    private class Decorator(override val delegate: ContentStorage) : ContentStorage by delegate, StorageDelegate {
        override val registered = object : ContentAccess by delegate.registered {}
    }

    private class ClaimGraph(
        override val storage: IStorage,
        override val graphId: String,
    ) : AbcMultipleGraph<ClaimNode, AbcEdge>() {
        override fun newNodeObj() = ClaimNode()

        override fun newEdgeObj(): AbcEdge = error("No edges")
    }

    private class ClaimNode : AbcNode() {
        override val type: Kind get() = ClaimIdentity.type.get(this)
    }

    private enum class Kind : AbcNode.Type { UNSET, NODE }

    private companion object {
        val type = TypeProperty<ClaimNode, Kind>("kind", Kind.UNSET)
    }
}
