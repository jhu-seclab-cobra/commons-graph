package edu.jhu.cobra.commons.graph.storage

import kotlin.test.Test

internal class ClaimIdentityTest {
    @Test
    fun `reject identities from another storage`() {
        checkClaimIdentity(NativeStorageImpl())
        checkClaimIdentity(NativeConcurStorageImpl())
        LayeredStorageImpl().use(::checkClaimIdentity)
        createGraphStorage().use(::checkClaimIdentity)
        createGraphStorage().use { base ->
            checkClaimIdentity(InterpretationStorage(base, ::graphWriteMerge))
        }
    }
}
