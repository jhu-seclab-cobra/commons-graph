package edu.jhu.cobra.commons.graph.storage

// Design: docs/design-row-ownership.md#design-overview

/** A storage decorator that preserves its delegate's row identities. */
public interface StorageDelegate : IStorage {
    public val delegate: ContentStorage
}
