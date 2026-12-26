# Adjacency Reads Design

## Design Overview

- **Classes:** Public `EdgeDirection` and `ExactOutgoingRead`.
- **Functions:** Public `getIncidentEdges`, an extension of `IGraph<*, E>`; `collectEndpoints`, a top-level inline
  function; `getEndpoints`, an extension of `AbcMultipleGraph<N, E>`; and, in `storage`, `readExactOutgoing`, an
  extension of `AbcMultipleGraph`.
- **Relationships:** `getIncidentEdges` calls the directional queries `getOutgoingEdges` and `getIncomingEdges` of
  [`IGraph`](design-graph.md#igraph) and no other operation. `getEndpoints` calls `getIncidentEdges`, `getNode` and one
  critical section of `storage`, around `collectEndpoints`. `readExactOutgoing` calls only the one read of
  [`ExactAdjacencyReads`](design-exact-adjacency.md) that matches. `ExactOutgoingRead` resolves the destination of each selected Edge on iteration.
- **Abstract:** None.
- **Exceptions:** None of its own; whatever the called query raises.
- **Dependency roles:** Data holders: `EdgeDirection`, `ExactOutgoingRead`. Helpers: the four functions.

The files live in `edu.jhu.cobra.commons.graph` (and `.storage` for `readExactOutgoing`) in the core `commons-graph`
module, beside `TypedEdges.kt` and `ExactAdjacencyStorage.kt`. The reads name no type of any application: the caller
supplies the node ID, the direction, the [tag groups](glossary/glossary-storage.md#tag-group), the predicate on an Edge
and the node lookup. Steps and bounds: [Adjacency reads](spec-adjacency-reads.md).

### Sharing between a graph and an acquired access

A caller that reads through a graph calls `getEndpoints`. A caller whose access is no `IGraph` (it reads edges through
its own `outgoing` and `incoming`, and enters the critical section through its own `atomic`) calls `collectEndpoints`
inside that `atomic`. Both run the one collection in `collectEndpoints`; the section is the one thing each receiver
owns, so the library holds no read interface and no lambda for the section. A caller whose edges need an order or a
filter before the Nodes are taken builds that sequence and passes it to `collectEndpoints`.

## Class / Type Specifications

### `EdgeDirection`

Code: `EdgeDirection.kt`

- **Responsibility:** Name the side of a Node whose Edges a read takes, so that one declaration serves both sides.
- **State:** Two entries. `OUTGOING` takes the Edges whose source is the Node, and their far endpoint is the
  destination. `INCOMING` takes the Edges whose destination is the Node, and their far endpoint is the source.
- **Methods:** None.
- **Threading:** Immutable.

### `ExactOutgoingRead`

- **Responsibility:** Expose the registered destination IDs of one exact read as a `Sequence<NodeID>`.
- **State:** The Graph and the selected `edgeIds`. An observer uses the latter to capture each Edge itself.
- **Methods:** `iterator()` reads one structure per Edge and skips unregistered destinations.
- **Threading:** Consume the sequence within the caller's critical section for a consistent view.

## Function Specifications

### `IGraph<*, E>.getIncidentEdges(of, direction, groups)`

Code: `IncidentEdges.kt`

- **Responsibility:** Read the Edges of one Node in one direction, either all of them or those of a set of tag groups.
- **Parameters:** `of`, the node ID; `direction`; `groups`, a set of tag groups or null (default null).
- **Returns:** The `Sequence<E>` of the query that matches the arguments: `getOutgoingEdges(of)` or
  `getIncomingEdges(of)` for null `groups`, and `getOutgoingEdges(of, groups)` or `getIncomingEdges(of, groups)` for a
  set. The Edges, their order and their visibility rules are those of that query; the function adds no copy.
- **Notes:** A caller whose kinds map to a tag group passes that group set, and null for a kind that no tag group
  selects. The mapping from a kind to its groups stays with the caller, because it names the caller's types.

### `collectEndpoints(edges, endpoint, resolve, onePerNode, accept)`

Code: `CollectEndpoints.kt`

- **Responsibility:** Turn a sequence of Edges into the list of Nodes at their far ends.
- **Parameters:** `edges`, the Edges in the order to take them; `endpoint`, the node ID at the far end of an Edge;
  `resolve`, the Node of an ID or null; `onePerNode` (default false); `accept`, the predicate on an Edge (default
  accepts all). The function is `inline`, so the three lambdas add no call object.
- **Returns:** A `List<N>` in the order of `edges`. An ID that `resolve` maps to null is dropped. With `onePerNode`, a
  later Edge to an ID already taken is skipped and not resolved again.
- **Notes:** It enters no critical section and reads no adjacency, so a caller that needs a snapshot calls it inside
  the section that also reads `edges`. A caller states its own cardinality (`single`, `singleOrNull`, `first`) on the
  result; the function takes no cardinality parameter.

### `AbcMultipleGraph<N, E>.getEndpoints(of, direction, groups, onePerNode, accept)`

Code: `GraphEndpoints.kt`

- **Responsibility:** The Nodes at the far ends of the Edges of one Node, as one snapshot.
- **Parameters:** As `getIncidentEdges` and `collectEndpoints`; `accept` is the last parameter, so a caller passes it as
  a trailing lambda.
- **Returns:** A `Sequence<N>` over a list built inside one critical section of `storage`; iterating it reads no
  adjacency.
- **Notes:** The far end is the destination for `OUTGOING` and the source for `INCOMING`.

### `AbcMultipleGraph.readExactOutgoing(projection, source, kinds, key, supplied)`

- **Responsibility:** Read the registered destination IDs of one source, or report that the storage does not support the
  projection.
- **Parameters:** `projection`, the projection the caller expects; `source`, the source row; `kinds`, a lambda that
  gives the destination kind values; `key`, the complete typed key; `supplied`, an optional read that takes precedence
  (default none). `kinds` is a lambda so that an unsupported storage encodes nothing.
- **Returns:** An `ExactOutgoingRead` when the storage is `ExactAdjacencyReads` and its `adjacencyProjection` equals
  `projection`; null otherwise. A null result is "unsupported"; an empty `edgeIds` means no row matched. A caller
  that gets null reads the adjacency by its own scan, which names its own edge tag and fields and stays with it.
- **Notes:** `supplied` receives the encoded kinds once; a null from it falls through to
  `getExactOutgoingEdges(source, kinds, key)`.

Code: `storage/ExactOutgoingRead.kt`
