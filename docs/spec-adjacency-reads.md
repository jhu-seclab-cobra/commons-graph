# Adjacency reads

Types and functions: [design](design-adjacency-reads.md). The functions read the Edges of one Node in one direction and
the Nodes at their far ends. A tag group is the grouping the storage applies to Edge tags
([glossary](glossary/glossary-storage.md#tag-group)); an endpoint is the Node at the far end of an Edge from the Node
read.

## Directional Edge read

### Problem

Given a node ID, a direction and an optional set of tag groups, return the Edges of the Node in that direction: all of
them for no set, and those of any group in the set otherwise, as the matching query of the graph returns them.

### Steps

1. When `groups` is null, call `getOutgoingEdges(of)` for `OUTGOING` and `getIncomingEdges(of)` for `INCOMING`.
2. Otherwise call `getOutgoingEdges(of, groups)` or `getIncomingEdges(of, groups)` and return its result.

### Invariants

- The result equals the result of the query of step 1 or 2 on the same graph state, Edge for Edge and in order.
- Exactly one query call is made.

### Termination

One query call; the sequence is the query's own.

### Complexity

The cost of the one query. The function allocates nothing.

## Endpoint snapshot

### Problem

Given the Edges of one Node in one direction, a predicate on an Edge and a choice of one Node per ID, return the Nodes
at the far ends of the accepted Edges as a snapshot taken inside one critical section, so that iterating the answer
needs no further adjacency read.

### Steps

`collectEndpoints(edges, endpoint, resolve, onePerNode, accept)`, for each Edge `e` of `edges` in order:

1. Skip `e` when `accept(e)` is false.
2. Let `id = endpoint(e)`. With `onePerNode`, skip `e` when `id` was taken before; otherwise record `id` as taken.
3. Let `n = resolve(id)`; append `n` to the result unless it is null.

`getEndpoints(of, direction, groups, onePerNode, accept)`: enter one critical section of `storage`; read
`getIncidentEdges(of, direction, groups)`; run `collectEndpoints` with `endpoint` the destination for `OUTGOING` and
the source for `INCOMING` and `resolve` the lookup `getNode`; leave the section and return the list as a sequence.

### Invariants

- The result lists the resolved endpoints of the accepted Edges in the order of `edges`.
- Without `onePerNode` an ID repeats once per accepted Edge to it; with it, once, at the position of the first
  accepted Edge. An ID that `resolve` maps to null is dropped.
- `edges` is consumed once; `accept` is called once per Edge and `endpoint` at most once per accepted Edge. `resolve`
  is called once per accepted Edge, or once per ID with `onePerNode`.
- The result is a list that nothing else holds, so a later change to the graph leaves it unchanged. The adjacency
  read, every call of `accept` and every call of `getNode` of `getEndpoints` share one critical section.

### Termination

One pass over `edges`; each lambda runs a fixed number of times per Edge. A lambda that does not return is the
caller's.

### Complexity

Linear in the Edges, plus the cost of the lambdas. One adjacency read, one predicate call per Edge, at most one
resolution per taken endpoint and one list; `onePerNode` adds one hash set of the taken IDs.

## Exact outgoing read

### Problem

Given a Graph, a projection, a source row, destination kinds and a key, return the registered destination IDs
of matching Edges or report that the storage lacks the projection.

### Steps

1. When the storage is not `ExactAdjacencyReads`, or its `adjacencyProjection` differs from `projection`, return null.
2. Call `kinds()` once to get the kind values.
3. Select the edge IDs from `supplied(kinds)` or, if null, from `getExactOutgoingEdges(source, kinds, key)`.
4. Keep these IDs for observers. On iteration, read each edge structure and yield the result of
   `resolveNodeId` for the destination when registered.

### Invariants

- A null result means the storage has no such projection; an empty set of edge IDs means it has one and no row matches.
- Run steps 2 and 3 only when the receiver supports the requested projection.

### Termination

One projection check, one call of `kinds`, at most one call of `supplied`, at most one exact read.

### Complexity

One projection comparison and the exact read. Iteration adds one structure read and one registry lookup per
selected Edge. Accessing the edge IDs alone performs neither operation.
