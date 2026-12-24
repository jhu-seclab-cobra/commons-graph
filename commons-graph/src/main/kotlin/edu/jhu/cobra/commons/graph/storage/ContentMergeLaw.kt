package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.WriterChange

// Design: docs/design-storage-publication.md#publication-planning

public typealias ContentMap = Map<String, PropertyValue>
public typealias ContentUpdates = Map<String, PropertyValue?>
public typealias ContentChange = WriterChange<PropertyValue?>

/** Publication of admitted properties according to the owning graph's law. */
public interface ContentMergeLaw {
    public fun mergeContent(
        current: PropertyValue?,
        changes: Collection<ContentChange>,
    ): PropertyValue?
}
