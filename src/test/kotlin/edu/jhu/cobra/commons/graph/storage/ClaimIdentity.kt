package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.AbcEdge
import edu.jhu.cobra.commons.graph.AbcMultipleGraph
import edu.jhu.cobra.commons.graph.AbcNode
import edu.jhu.cobra.commons.graph.EntityNotExistException
import edu.jhu.cobra.commons.graph.GraphMergeLaws
import edu.jhu.cobra.commons.graph.GraphStructureException
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.NodeIdentity
import edu.jhu.cobra.commons.graph.TypeProperty
import edu.jhu.cobra.commons.graph.holdsRow
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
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
    fun `an image can be read and claimed on its original storage`() {
        val rows = createStorage()
        accept(rows, rows)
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
    fun `reject a native node before and after an untyped local claim`() {
        val storage = createStorage()
        val graph = ClaimGraph(storage, "target")
        val foreign = ClaimGraph(NativeStorageImpl(), "target").addNode("same")
        val local = ClaimGraph(storage, "source").addNode(foreign.id)
        graph.rejectForeign(foreign)
        assertEquals(emptySet(), graph.nodeIDs)
        val registered = storage.atomic { graph.claimNode(local) }
        graph.rejectForeign(foreign)
        assertSame(registered, graph.getNode(local.id))
        assertEquals(Kind.UNSET, registered.type)
    }

    @Test
    fun `both claims reject a removed row for a copy and a bound node`() {
        val storage = createStorage()
        val source = ClaimGraph(storage, "source")
        val node = source.addNode("removed")
        source.addNode("kept")
        storage.atomic { source.delNode(node.id) }
        checkRemovedRow(storage, node)
    }

    @Test
    fun `both claims reject a row holding another id`() {
        val storage = createStorage()
        val node = ClaimGraph(storage, "source").addNode("stored")
        ClaimGraph(storage, "target").rejectClaims<IllegalArgumentException>(
            Identity(node, id = "other"), "Node other does not exist at row ${node.storageId}",
        )
    }

    @Test
    fun `both claims reject an id registered at another row even with matching type`() {
        val storage = createStorage()
        val first = ClaimGraph(storage, "first").addNode("same")
        val second = ClaimGraph(storage, "second").addNode(first.id)
        val graph = ClaimGraph(storage, "target")
        val registered = storage.atomic { graph.claimTyped(first, Kind.NODE, type) }
        val message = "Node same is not registered at row ${second.storageId}"
        graph.rejectClaims<IllegalArgumentException>(second, message)
        graph.rejectClaims<IllegalArgumentException>(Identity(second), message)
        assertSame(registered, graph.getNode(first.id))
        val image = Identity(first)
        val before = storage.getNodeProperties(first.storageId).toMap()
        assertSame(registered, graph.readNode(image))
        assertSame(registered, storage.atomic { graph.claimNode(image) })
        assertFailsWith<GraphStructureException> { storage.atomic { graph.claimTyped(image, Kind.UNSET, type) } }
        assertEquals(before, storage.getNodeProperties(first.storageId).toMap())
        assertSame(registered, graph.getNode(first.id))
    }

    protected fun checkRemovedRow(storage: IStorage, node: AbcNode) {
        checkMissingRow(storage, Identity(node))
        checkMissingRow(storage, node)
    }

    protected fun checkMissingRow(storage: IStorage, identity: NodeIdentity) {
        ClaimGraph(storage, "target").rejectClaims<EntityNotExistException>(
            identity,
            "Entity ID ${identity.storageId} does not exist.",
            readMessage = "Node ${identity.id} does not exist at row ${identity.storageId}",
        )
    }

    private class Identity(node: AbcNode, override val id: String = node.id) : NodeIdentity {
        override val storageId = node.storageId
        override val origin = node.origin
    }

    private fun ClaimGraph.registry() = nodeIDs.associateWith { getNode(it)?.storageId }

    private fun ClaimGraph.rows() = storage.nodeIDs.associateWith { storage.getNodeProperties(it).toMap() }

    private inline fun <reified X : Exception> ClaimGraph.rejectClaims(
        from: NodeIdentity,
        message: String,
        readMessage: String = message,
    ) {
        val beforeRegistry = registry()
        val beforeRows = rows()
        assertEquals(readMessage, assertFailsWith<IllegalArgumentException> { readNode(from) }.message)
        assertEquals(beforeRegistry, registry())
        assertEquals(beforeRows, rows())
        val claims = listOf<() -> ClaimNode>(
            { storage.atomic { claimNode(from) } },
            { storage.atomic { claimTyped(from, Kind.NODE, type) } },
            { storage.atomic { claimTyped(from, Kind.UNSET, type) } },
        )
        for (claim in claims) {
            val failure = assertFailsWith<X> { claim() }
            assertEquals(message, failure.message)
            if (failure is EntityNotExistException) assertEquals(from.storageId.toString(), failure.entityId)
            assertEquals(beforeRegistry, registry())
            assertEquals(beforeRows, rows())
        }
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
        val copy = Identity(node)
        assertSame(source.origin, copy.origin)
        assertSame(copy.origin, target.origin)
        val registered = graph.registry()
        val before = target.getNodeProperties(node.storageId).toMap()
        assertEquals(node.storageId, graph.readNode(node).storageId)
        assertSame(copy.origin, graph.readNode(copy).origin)
        assertEquals(registered, graph.registry())
        assertEquals(before, target.getNodeProperties(node.storageId).toMap())
        assertTrue(graph.holdsRow(node, requireClaim = false))
        val claimed = target.atomic { graph.claimNode(copy) }
        assertEquals(node.storageId, claimed.storageId)
        assertTrue(graph.holdsRow(node, requireClaim = true))
        assertSame(claimed, graph.readNode(node))
        assertSame(claimed, graph.readNode(copy))
        assertSame(claimed, target.atomic { graph.claimNode(copy) })
        assertSame(claimed, target.atomic { graph.claimNode(node) })
        val typed = ClaimGraph(target, "typed")
        val result = target.atomic { typed.claimTyped(copy, Kind.NODE, type) }
        assertEquals(node.storageId, result.storageId)
        assertEquals(Kind.NODE, result.type)
        assertSame(result, target.atomic { typed.claimTyped(node, Kind.NODE, type) })
        assertSame(result, target.atomic { typed.claimTyped(copy, Kind.NODE, type) })
    }

    private fun reject(storage: IStorage, local: ClaimNode, foreign: ClaimNode) {
        assertEquals(local.id, foreign.id)
        assertEquals(local.storageId, foreign.storageId)
        assertNotSame(local.origin, foreign.origin)
        val graph = ClaimGraph(storage, "target")
        graph.rejectForeign(foreign)
        assertEquals(emptySet(), graph.nodeIDs)
        val registered = storage.atomic { graph.claimTyped(local, Kind.NODE, type) }
        graph.rejectForeign(foreign)
        assertSame(registered, graph.getNode(local.id))
    }

    private fun ClaimGraph.rejectForeign(foreign: ClaimNode) {
        val message = "Node ${foreign.id} belongs to another storage"
        rejectClaims<IllegalArgumentException>(foreign, message)
        rejectClaims<IllegalArgumentException>(Identity(foreign), message)
        assertFalse(holdsRow(foreign, requireClaim = false))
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
        storage: IStorage,
        graphId: String,
    ) : AbcMultipleGraph<ClaimNode, AbcEdge>(storage, graphId) {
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
