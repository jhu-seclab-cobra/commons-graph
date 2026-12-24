package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.value.StrVal

// Design: docs/design-graph.md#design-overview

/** The canonical text of node ID [id]; text that is already canonical is returned as the same instance. */
internal fun canonicalId(id: NodeID): NodeID = StrVal(id).core
