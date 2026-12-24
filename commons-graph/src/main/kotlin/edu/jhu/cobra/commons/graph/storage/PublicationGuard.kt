package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.MergeConflictException

// Design: docs/design-buffer-ownership.md#publicationguard

/**
 * Tells a caller whether it may discard the buffers it publishes. Discarding is forbidden while a publication runs and
 * after any failure that may follow the application of its writes; it is allowed again only after a
 * [MergeConflictException] the caller reports as raised before the application.
 *
 * Calls obey the single-writer thread discipline of the storage whose buffers are published.
 */
public open class PublicationGuard {
    /**
     * Whether the caller may discard the buffers it published or is publishing. True at the start; [publish] sets it
     * false, and the caller sets it true when it knows the whole commit finished or read it before a discard.
     */
    public var canDiscard: Boolean = true

    /**
     * Runs [publish] with [canDiscard] false. When [publish] throws a [MergeConflictException], [canDiscard] becomes
     * the result of [isUnapplied], which is evaluated once, and the conflict propagates; when it throws any other
     * exception, [canDiscard] stays false and that exception propagates.
     *
     * @param isUnapplied Whether the conflict was raised before any write of the publication applied.
     * @param publish The publication.
     */
    public inline fun publish(
        isUnapplied: () -> Boolean,
        publish: () -> Unit,
    ) {
        canDiscard = false
        try {
            publish()
        } catch (conflict: MergeConflictException) {
            canDiscard = isUnapplied()
            throw conflict
        }
    }
}
