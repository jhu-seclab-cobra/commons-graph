package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphFixtures.TestMultipleGraph
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.NodeIdentity
import kotlin.test.Test
import kotlin.test.assertEquals

internal class ClaimIdentityTest : ClaimIdentity() {
    override fun createStorage() = NativeStorageImpl()
}

internal class NativeConcurClaimIdentityTest : ClaimIdentity() {
    override fun createStorage() = NativeConcurStorageImpl()
}

internal class LayeredClaimIdentityTest : ClaimIdentity() {
    override fun createStorage() = own(LayeredStorageImpl())
}

internal class StorageAccessClaimIdentityTest : ClaimIdentity() {
    override fun createStorage() = own(createGraphStorage())
}

internal class InterpretationClaimIdentityTest : ClaimIdentity() {
    override fun createStorage() = InterpretationStorage(own(createGraphStorage()), ::graphWriteMerge)

    @Test
    fun `both claims report the logical row after commit and deletion`() {
        val view = createStorage()
        val source = TestMultipleGraph(view, "source")
        val buffer = view.openBuffer()
        val node = source.addNode("x")
        buffer.commit()
        assertEquals(-1, node.storageId)
        view.atomic { source.delNode(node.id) }
        checkRemovedRow(view, node)
    }

    @Test
    fun `both claims reject a missing row without registered fields`() {
        val view = InterpretationStorage(own(StorageAccess(LayeredStorageImpl())), ::graphWriteMerge)
        val missing = object : NodeIdentity {
            override val id = "missing"
            override val storageId = 0
            override val origin = view.origin
        }
        checkMissingRow(view, missing)
    }
}
