package edu.jhu.cobra.commons.graph.storage

// Design: docs/design-storage-buffer-scope.md#suppliedtobservedobserve

/**
 * Passes [Supplied.suppliers] to [observe] and returns [Supplied.value].
 *
 * Reads or writes nothing in any buffer and changes no buffer state.
 *
 * @param observe Receives the set of [WriteBuffer] suppliers that contributed to [Supplied.value].
 */
public inline fun <T> Supplied<T>.observed(observe: (Set<WriteBuffer>) -> Unit): T {
    observe(suppliers)
    return value
}
