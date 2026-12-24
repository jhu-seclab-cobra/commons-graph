package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.value.IValue

// Design: docs/design-exact-attachment.md#istoragesupportsexactattachmentprojection

/**
 * Whether this storage is an [ExactAdjacencyStorage] whose [ExactAdjacencyStorage.attachmentProjection] equals
 * [projection], so that [attachExactOrNull] attaches under it. One type check and one comparison.
 */
public fun IStorage.supportsExactAttachment(projection: AdjacencyProjection): Boolean =
    (this as? ExactAdjacencyStorage)?.attachmentProjection == projection

/**
 * Attaches the Edge from [source] to [target] under [projection] and returns the row ID of the Edge, which is an
 * existing matching Edge when there is one ([ExactAdjacencyStorage.attachExact]); returns null, and calls none of the
 * lambdas, when the storage does not support attachment under [projection] ([supportsExactAttachment]), so that the
 * caller inserts the Edge by its own means. A null result is "unsupported", never "no row".
 *
 * The three lambdas run once each, in the order [source], [target], [properties], and only on a supported storage, so
 * an unsupported call looks up no row and builds no map. A matching key already attached to another target fails
 * before mutation with the `IllegalArgumentException` of [ExactAdjacencyStorage.attachExact].
 *
 * @param source The source row.
 * @param target The target row; the caller owns it, also on failure.
 * @param properties The properties of a newly created Edge; the default is none.
 */
public inline fun IStorage.attachExactOrNull(
    projection: AdjacencyProjection,
    source: () -> Int,
    target: () -> Int,
    properties: () -> Map<String, IValue> = { emptyMap() },
): Int? {
    if (!supportsExactAttachment(projection)) return null
    return (this as ExactAdjacencyStorage).attachExact(source(), target(), properties())
}
