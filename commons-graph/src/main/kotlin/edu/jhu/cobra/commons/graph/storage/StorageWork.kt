package edu.jhu.cobra.commons.graph.storage

// Design: docs/design-storage-interpretation.md#work-counters

/** Cumulative work of one view at the time of the snapshot. */
public class StorageWork internal constructor(work: StorageCounters) {
    public val retirements: Long = work.retirements
    public val retainedSegmentsVisited: Long = work.retainedSegmentsVisited
    public val retirementSegmentRemovalVisits: Long = work.retirementSegmentRemovalVisits
    public val retirementPayloadReferenceDecodes: Long = work.retirementPayloadReferenceDecodes
    public val payloadReferenceDecodes: Long = work.payloadReferenceDecodes
    public val heldRefreshVisits: Long = work.heldRefreshVisits
    public val heldDropVisits: Long = work.heldDropVisits
    public val pinMovedVisits: Long = work.pinMovedVisits
    public val retirementIndexWrites: Long = work.retirementIndexWrites
    public val retirementIndexMaintenance: Long = work.retirementIndexMaintenance
}

// Only the serial writer updates the live counters.
internal class StorageCounters {
    var flushSegmentVisits = 0L
    var discardSegments = 0L
    var committedChildVisits = 0L
    var admissionFamilies = 0L
    var admissionSegments = 0L
    var retirements: Long = 0
    var retainedSegmentsVisited: Long = 0
    var retirementSegmentRemovalVisits: Long = 0
    var retirementPayloadReferenceDecodes: Long = 0
    var payloadReferenceDecodes: Long = 0
    var heldRefreshVisits: Long = 0
    var heldDropVisits: Long = 0
    var pinMovedVisits: Long = 0
    var retirementIndexWrites: Long = 0
    var retirementIndexMaintenance: Long = 0
}

/** Counts of distinct writing roots, original additions and edited rows, held buffers and visible segments. */
public class BufferedCounts internal constructor(
    public val roots: Int,
    public val nodes: Int,
    public val edges: Int,
    public val edits: Int,
    public val held: Int,
    public val segments: Int,
)
