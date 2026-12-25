package edu.jhu.cobra.commons.graph.storage

import java.util.TreeMap

// Design: docs/design-storage-points.md#metadataeffects

// The metadata memberships of EntityPointIndex; the values stay in the segments.
internal class MetadataEffects {
    private val histories = HashMap<String, TreeMap<Long, Segment>>()

    val keyCount: Int get() = histories.size
    var membershipCount = 0
        private set
    var maintenanceRecords = 0L
        private set

    fun record(segment: Segment, name: String) {
        val history = histories.getOrPut(name, ::TreeMap)
        if (history.put(segment.pointOrder, segment) == null) membershipCount++
        maintenanceRecords++
    }

    fun recordSegment(segment: Segment) {
        if (segment.view == SegmentView.SUPPLIED) return
        for (name in segment.meta.keys) record(segment, name)
    }

    fun remove(segment: Segment) {
        if (segment.pointOrder < 0) return
        for (name in segment.meta.keys) removeKey(segment, name)
    }

    fun removeKey(segment: Segment, name: String) {
        if (segment.pointOrder < 0) return
        val history = histories[name] ?: return
        if (history.remove(segment.pointOrder) != null) {
            membershipCount--
            maintenanceRecords++
        }
        if (history.isEmpty()) histories.remove(name)
    }

    fun lookupSegment(name: String): Segment? = histories[name]?.lastEntry()?.value

    fun getSegments(name: String): Collection<Segment> = histories[name]?.values.orEmpty()

    fun getSegments(): List<Segment> =
        histories.values.flatMapTo(HashSet()) { it.values }.sortedBy { it.pointOrder }
}
