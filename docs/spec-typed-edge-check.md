# Typed edge check

Function: [design](design-typed-edge-check.md). It complements the typed edge insertion and queries of [Typed edges](spec-typed-edges.md) by checking an existing Edge against a `TypedEdgeKind`.

## Checking an existing typed Edge

### Problem

Given a Graph, an Edge and a `TypedEdgeKind`, verify that the Edge carries the kind's edge type and connects two existing Nodes of the Graph carrying the kind's source and destination types, failing on the first mismatch without writing.

### Steps

1. Read `kind.edgeTypeProperty.get(edge)` and compare it with `kind.edgeType`; on a mismatch throw `IllegalArgumentException` with `"$edge must be ${kind.edgeType.name}"`.
2. Call `getNode(whoseID = edge.srcNid)`; if absent or `kind.nodeTypeName(node) != kind.fromType.name`, throw `IllegalArgumentException` with `"Source of $edge must be ${kind.fromType.name}"`.
3. Call `getNode(whoseID = edge.dstNid)`; if absent or `kind.nodeTypeName(node) != kind.toType.name`, throw `IllegalArgumentException` with `"Target of $edge must be ${kind.toType.name}"`.

### Invariants

- Nothing is written in any outcome.
- Step 1 runs before any `getNode` call; step 2 runs before step 3.
- An absent endpoint fails with `IllegalArgumentException`. The check skips `kind.nodeTypeName` for the missing endpoint. A missing destination follows a successful source check.

### Termination

At most one edge-type property read, two `getNode` lookups and two calls of `kind.nodeTypeName`.

### Complexity

Constant besides one edge-type property read, at most two `getNode` lookups and at most two `kind.nodeTypeName` calls for each end reached.
