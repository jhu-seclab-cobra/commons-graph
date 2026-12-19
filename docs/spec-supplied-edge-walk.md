# Supplied Edge Walk Specification

Declarations: [Supplied edge walk design](design-supplied-edge-walk.md).

## Walk Supplied Edges

### Problem

Given a `SuppliedEdgeReads` receiver, an optional `nodeRow`, an `EdgeDirection`, a tag predicate `acceptTag`, an endpoint resolver `resolveEndpoint`, a record builder `build`, and an observer `observe`, lazily produce the built records of the incident edges accepted by `acceptTag` with both endpoints resolved, reporting structure suppliers only for kept edges and reading edge contents with their suppliers only when requested.

### Precondition

When `nodeRow` is non-null, it refers to an existing node in the storage.

### Steps

`walkSuppliedEdges(nodeRow, direction, observe, acceptTag, resolveEndpoint, build)`:

1. When `nodeRow` is null, return an empty sequence without reading the storage.
2. Read the incident edge ID set once: `getSuppliedOutgoingEdges(nodeRow).value` for `EdgeDirection.OUTGOING`, or `getSuppliedIncomingEdges(nodeRow).value` for `EdgeDirection.INCOMING`. Do not report the adjacency set's suppliers.
3. Return a lazy sequence over those edge IDs. For each pulled edge ID `id`:
   1. Read `structure = getSuppliedEdgeStructure(id)` and let `edge = structure.value`.
   2. Evaluate `acceptTag(edge.tag)`. If false, yield nothing and proceed to the next ID.
   3. Evaluate `src = resolveEndpoint(edge.src)`. If null, yield nothing and proceed to the next ID.
   4. Evaluate `dst = resolveEndpoint(edge.dst)`. If null, yield nothing and proceed to the next ID.
   5. Call `observe(structure.suppliers)`.
   6. Yield `build(src, dst, edge.tag) { getSuppliedEdgeContents(id).observed(observe) }`.

### Invariants

- An edge rejected by `acceptTag` never calls `resolveEndpoint` and never calls `observe`.
- An edge whose `edge.src` resolves to null never calls `resolveEndpoint(edge.dst)` and never calls `observe`.
- An edge whose `edge.dst` resolves to null never calls `observe`.
- Every kept edge calls `observe(structure.suppliers)` once before `build` returns, and never reads `getSuppliedEdgeContents(id)` until the `contents` lambda passed to `build` is invoked.
- Stopping consumption of the returned sequence early reads no `getSuppliedEdgeStructure` for unvisited edge IDs.
- Each invocation of the `contents` lambda reads `getSuppliedEdgeContents(id)` once and passes its suppliers to `observe` once.

### Termination

One adjacency read followed by a finite lazy pass over the returned `Set<Int>`; each edge ID runs a bounded sequence of storage reads and caller callbacks.

### Complexity

O(1) storage reads for a null `nodeRow`; otherwise one adjacency read plus O(k) structure reads, tag checks, and supplier observations for `k` pulled edge IDs, and O(1) contents read per forced `contents` invocation.

### Edge cases

- `nodeRow == null`: returns `emptySequence()` and calls neither `SuppliedEdgeReads` nor `observe`.
- Node with an empty incident edge set: reads the empty set once, yields zero records, and never calls `observe`.
- `acceptTag` returns false or `resolveEndpoint` returns null: edge is dropped with no call to `observe` and no `getSuppliedEdgeContents` read.
