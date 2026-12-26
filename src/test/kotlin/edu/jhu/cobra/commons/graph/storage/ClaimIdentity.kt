package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.AbcEdge
import edu.jhu.cobra.commons.graph.AbcMultipleGraph
import edu.jhu.cobra.commons.graph.AbcNode
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal fun checkClaimIdentity(storage: IStorage) {
    val graph = ClaimGraph(storage)
    val foreign = ClaimGraph(NativeStorageImpl()).addNode("same")
    val local = ClaimGraph(storage, "source").addNode(foreign.id)
    val before = storage.getNodeProperties(local.storageId)
    assertFailsWith<IllegalArgumentException> { storage.atomic { graph.claimNode(foreign) } }
    assertFailsWith<IllegalArgumentException> { graph.readNode(foreign) }
    assertEquals(emptySet(), graph.nodeIDs)
    assertEquals(before, storage.getNodeProperties(local.storageId))
    storage.atomic { graph.claimNode(local) }
    assertFailsWith<IllegalArgumentException> { storage.atomic { graph.claimNode(foreign) } }
    assertFailsWith<IllegalArgumentException> { graph.readNode(foreign) }
}

private class ClaimGraph(
    override val storage: IStorage,
    override val graphId: String = "target",
) : AbcMultipleGraph<ClaimNode, AbcEdge>() {
    override fun newNodeObj() = ClaimNode()

    override fun newEdgeObj(): AbcEdge = error("No edges")
}

private class ClaimNode : AbcNode() {
    override val type = object : Type { override val name = "node" }
}
