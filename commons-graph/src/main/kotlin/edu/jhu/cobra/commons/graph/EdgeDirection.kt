package edu.jhu.cobra.commons.graph

// Design: docs/design-adjacency-reads.md#edgedirection

/** The side of a Node whose Edges a read takes: the Edges that leave it or the Edges that enter it. */
public enum class EdgeDirection {
    /** The Edges whose source is the Node; their far endpoint is the destination. */
    OUTGOING,

    /** The Edges whose destination is the Node; their far endpoint is the source. */
    INCOMING,
}
