/**
 * Existing node identities are read without claiming their rows.
 * - `a copied identity from another storage cannot claim the matching local row` — requires a stable origin.
 * - `reading a foreign identity preserves graph membership and owners`: read only the persisted source row.
 * - `reading a registered identity requires its row`: reuse the wrapper only at the registered row.
 * - `reading an identity rejects a different persisted id`: a supplied row cannot name another node.
 * - `reading an identity rejects a missing row`: an absent identity fails at acquisition.
 */
package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.storage.NativeStorageImpl
import edu.jhu.cobra.commons.value.strVal
import kotlin.test.Ignore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

internal class NodeAcquisitionTest {
    private val storage = NativeStorageImpl()
    private val source = GraphFixtures.TestMultipleGraph(storage, "source")
    private val receiver = GraphFixtures.TestMultipleGraph(storage, "receiver")

    @Ignore("A copied NodeIdentity lacks a stable origin supplied by its storage")
    @Test
    fun `a copied identity from another storage cannot claim the matching local row`() {
        val local = source.addNode("same")
        val foreign = GraphFixtures.TestMultipleGraph(NativeStorageImpl()).addNode(local.id)
        assertEquals(local.storageId, foreign.storageId)
        val copy = identityOf(foreign)
        val before = storage.getNodeProperties(local.storageId)
        assertFailsWith<IllegalArgumentException> { storage.atomic { receiver.claimNode(copy) } }
        assertEquals(emptySet(), receiver.nodeIDs)
        assertEquals(before, storage.getNodeProperties(local.storageId))
    }

    @Test
    fun `reading a foreign identity preserves graph membership and owners`() {
        val node = source.addNode("node").also { source.storage.atomic { it["value"] = "selected".strVal } }
        val before = storage.getNodeProperties(node.storageId)
        val read = receiver.readNode(identityOf(node))
        assertEquals("selected".strVal, read["value"])
        assertEquals(node.id, read.id)
        assertEquals(node.storageId, read.storageId)
        assertEquals(emptySet(), receiver.nodeIDs)
        assertEquals(before, storage.getNodeProperties(node.storageId))
    }

    @Test
    fun `reading a registered identity requires its row`() {
        val node = receiver.addNode("node")
        assertSame(node, receiver.readNode(identityOf(node)))
        val other = source.addNode(node.id)
        val failure = assertFailsWith<IllegalArgumentException> { receiver.readNode(identityOf(other)) }
        assertEquals("Node node is not registered at row ${other.storageId}", failure.message)
        assertFailsWith<IllegalArgumentException> { storage.atomic { receiver.claimNode(identityOf(other)) } }
    }

    @Test
    fun `reading an identity rejects a different persisted id`() {
        val node = source.addNode("node")
        val identity = object : NodeIdentity {
            override val id = "other"
            override val storageId = node.storageId
        }
        val failure = assertFailsWith<IllegalArgumentException> { receiver.readNode(identity) }
        assertEquals("Node other does not exist at row ${identity.storageId}", failure.message)
        assertFailsWith<IllegalArgumentException> { storage.atomic { receiver.claimNode(identity) } }
        assertEquals(emptySet(), receiver.nodeIDs)
    }

    @Test
    fun `reading an identity rejects a missing row`() {
        val node = source.addNode("node")
        val identity = identityOf(node)
        source.storage.atomic { source.delNode(node.id) }
        val failure = assertFailsWith<IllegalArgumentException> { receiver.readNode(identity) }
        assertEquals("Node node does not exist at row ${identity.storageId}", failure.message)
    }

    private fun identityOf(node: AbcNode): NodeIdentity =
        object : NodeIdentity {
            override val id = node.id
            override val storageId = node.storageId
        }
}
