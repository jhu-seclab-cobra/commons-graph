package edu.jhu.cobra.commons.graph.storage


/** A storage decorator that preserves its delegate's row identities. */
public interface StorageDelegate : IStorage {
    public val delegate: ContentStorage
}
