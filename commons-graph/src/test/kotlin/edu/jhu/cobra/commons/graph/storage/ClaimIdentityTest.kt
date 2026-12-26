package edu.jhu.cobra.commons.graph.storage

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
}
