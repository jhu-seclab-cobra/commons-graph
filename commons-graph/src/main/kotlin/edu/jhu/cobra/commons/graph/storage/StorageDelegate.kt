package edu.jhu.cobra.commons.graph.storage

// Design: docs/design-row-ownership.md#design-overview

/**
 * A storage decorator that preserves logical rows. Forward [IStorage.origin] from [delegate] even when
 * replacing [ContentStorage.registered]. Kotlin delegation to [delegate] forwards the property directly.
 */
public interface StorageDelegate : IStorage {
    public val delegate: ContentStorage
}
