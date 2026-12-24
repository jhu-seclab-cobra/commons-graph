package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.storage.IStorage.EdgeStructure
import edu.jhu.cobra.commons.value.IValue

// Design: docs/design-observed-images.md#observedreads

/**
 * The reads of one storage that report the buffers each value came from. With an observer a read is the supplied read
 * of [SuppliedReads] and gives each supplied value's suppliers to the observer; without one it is the plain read of the
 * storage and reports nothing.
 */
public interface ObservedReads {
    /** Reports the buffer that allocated node [id], if one did, before the caller reads a fixed image of it. */
    public fun identity(id: Int)

    /** The admitted properties of node [id]. */
    public fun nodeContents(id: Int): ContentMap

    /** The admitted properties of edge [id]. */
    public fun edgeContents(id: Int): ContentMap

    /** The structure of edge [id]. */
    public fun edgeStructure(id: Int): EdgeStructure

    /** The edges into node [id], of the tag groups [groups] or of every group when null. */
    public fun incoming(
        id: Int,
        groups: Set<String>? = null,
    ): Set<Int>

    /** The edges out of node [id], of the tag groups [groups] or of every group when null. */
    public fun outgoing(
        id: Int,
        groups: Set<String>? = null,
    ): Set<Int>

    /**
     * The supplied exact outgoing read of [source] for [kinds] and [key], with its suppliers reported; null when these
     * reads are plain, so the caller reads the storage's exact adjacency itself.
     */
    public fun exactOutgoing(
        source: Int,
        kinds: Set<IValue>,
        key: IValue,
    ): Set<Int>? = null
}

/**
 * The reads of [storage]: supplied reads reporting to [observe] when [observe] is not null and [storage] has an
 * interpretation view, plain reads of [storage] otherwise.
 *
 * @param storage The storage to read.
 * @param observe Receives the suppliers of each supplied value and of each node identity; null for plain reads.
 */
public fun observedReads(
    storage: ContentStorage,
    observe: ((Set<WriteBuffer>) -> Unit)?,
): ObservedReads {
    val view = storage.interpretation
    return if (observe == null || view == null) PlainReads(storage) else SuppliedStorageReads(view, observe)
}
