package edu.jhu.cobra.commons.graph.storage

// Design: docs/design-storage.md#storageorigin

/**
 * Identifies the logical rows of one storage. Two storages share this reference exactly when a row number
 * denotes the same row in both. It holds no storage and grants no read or write access.
 *
 * @property keptTypes Ends the types that node objects of these rows keep; null when the objects keep none.
 */
public class StorageOrigin internal constructor(internal val keptTypes: KeptTypes?) {
    public companion object {
        /**
         * Returns a fresh origin for a storage implementation in another module.
         * Create one per independent storage or interpretation view. A row-preserving decorator forwards its
         * delegate's [IStorage.origin]. A node object over such an origin reads its type from the storage every time.
         */
        public fun create(): StorageOrigin = StorageOrigin(keptTypes = null)
    }
}
