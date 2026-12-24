# Ordered Children Design

## Design Overview

- **Classes:** None; the functions hold their state in locals of one call.
- **Functions:** Public inline `orderedChildren` and `orderedIndexedChildren`; internal `@PublishedApi` helper
  `selectOrderedEdges`.
- **Relationships:** Both public functions call `selectOrderedEdges` to filter and stably sort the caller-supplied
  Edges, then resolve each selected Edge once. Neither calls `IGraph`, `IStorage` or any critical section.
- **Abstract:** None.
- **Exceptions:** None of its own; whatever a caller lambda throws reaches the caller.
- **Dependency roles:** Helpers: the two top-level functions; Kotlin collections hold the selected Edges and the result
  list.

The file `OrderedChildren.kt` lives in `edu.jhu.cobra.commons.graph` in the core `commons-graph` module, beside
`CollectEndpoints.kt`, `GraphEndpoints.kt` and `TypedEdges.kt`. The functions name no Graph, Storage, Node or Edge
subclass: the edge type `E` and endpoint type `N` are type parameters, so both a concrete graph and a read-only access
facade use them unchanged. The caller supplies the edge read (all outgoing Edges or a
[tag group](glossary/glossary-storage.md#tag-group) read), the predicate, the ordinal rule and the endpoint lookup, and
enters its own critical section when it needs a snapshot. Steps and bounds: [Ordered children](spec-ordered-children.md).

### Separation from unordered endpoint collection

`collectEndpoints` ([adjacency reads](design-adjacency-reads.md#collectendpointsedges-endpoint-resolve-onepernode-accept))
preserves storage adjacency order and separates node-ID extraction from resolution to support `onePerNode`
deduplication. Ordered child reads sort by a caller ordinal before resolving, do not deduplicate by node ID, and
include a form that pairs each resolved endpoint with its Edge's ordinal. Keeping `orderedChildren` and
`orderedIndexedChildren` in their own file avoids adding unused parameters to `collectEndpoints` and avoids extra
sequence wrappers.

## Function Specifications

### `orderedChildren(edges: Sequence<E>, ordinal: (E) -> Int, resolve: (E) -> N?, accept: (E) -> Boolean = { true }): List<N>`

Code: `OrderedChildren.kt`

- **Visibility:** Public `inline`. `ordinal` is `crossinline` because it runs inside `List.sortWith`.
- **Responsibility:** Select accepted Edges from `edges`, sort them stably by ascending `ordinal`, resolve each selected
  Edge once, drop null endpoints and return the endpoints in order.
- **Parameters:** `edges`, the Edges to read; `ordinal`, the integer ordinal of an Edge; `resolve`, the endpoint of a
  selected Edge or null; `accept`, whether an Edge is kept before sorting (default accepts all, last so callers pass it
  as a trailing lambda).
- **Input:** A finite sequence `edges`; `ordinal` gives a consistent integer per Edge during the call.
- **Output:** A `List<N>` of the resolved endpoints in ascending `ordinal` order, keeping arrival order for equal
  ordinals. Empty when no Edge is accepted or every accepted Edge resolves to null.
- **Cost:** One pass over `edges` calling `accept` once per Edge; when more than one Edge is accepted, one stable sort
  with one `Int` comparison per compared pair; one call of `resolve` per accepted Edge in sorted order. Zero copies
  beyond the selected Edge list and result list; empty selection returns `emptyList()` without allocating a result list.
- **Errors:** None; exceptions thrown by caller lambdas propagate unchanged.
- **Verification:** `OrderedChildrenTest` covers arbitrary adjacency order, equal-ordinal stability, predicate
  filtering, skipped null endpoints and resolver call counts.

### `orderedIndexedChildren(edges: Sequence<E>, ordinal: (E) -> Int, resolve: (E) -> N?, accept: (E) -> Boolean = { true }): List<Pair<Int, N>>`

- **Visibility:** Public `inline`. `ordinal` is `crossinline`.
- **Responsibility:** Same selection, stable sort and resolution as `orderedChildren`, returning each kept endpoint
  paired with its own Edge's `ordinal` so skipped endpoints do not renumber later entries.
- **Parameters, input, cost, errors:** As `orderedChildren`, plus one `ordinal` read per non-null resolved endpoint.
- **Output:** A `List<Pair<Int, N>>` of `(ordinal, endpoint)` pairs in ascending `ordinal` order.
- **Verification:** `OrderedChildrenTest` covers arbitrary adjacency order, equal-ordinal stability, skipped null
  endpoints retaining original ordinals and resolver call counts.

## Exception / Error Types

The functions introduce no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.orderedChildren
import edu.jhu.cobra.commons.graph.orderedIndexedChildren

// Snapshot ordered children inside the graph's storage lock.
fun childrenInOrder(of: NodeID, predicate: (Edge) -> Boolean): Sequence<Node> =
    storage.criticalSection {
        orderedChildren(
            edges = getOutgoingEdges(of),
            ordinal = { it.position },
            resolve = { getNode(it.dstNid) },
            accept = predicate,
        ).asSequence()
    }

// Keep each entry's original ordinal even when an earlier edge resolves to null.
fun positionalEntries(of: NodeID): List<Pair<Int, Node>> =
    orderedIndexedChildren(
        edges = outgoing(of),
        ordinal = { it.position },
        resolve = { node(it.dstNid) },
    ) { it.kind == "items" }
```
