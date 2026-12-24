# Loopless Path Search Design

## Design Overview

- **Classes:** Public `RankedEdge<P>`, `PathSet<P>`, `PathSearchResult<P>` and `LooplessPathSearch<P>`; public
  typealias `RankedPath<P>`.
- **Relationships:** `LooplessPathSearch` reads two adjacency lists and returns one `PathSearchResult`, which holds
  `RankedPath` lists and `PathSet` values built from the same `RankedEdge` objects the caller passed in.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type.
- **Dependency roles:** Kotlin collections describe the graph; the payload type `P` is the caller's and is never read.

The declarations live in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, beside the
functions of [Graph algorithm design](design-algorithm.md). They need no Graph, Storage or `NodeID`: nodes are the
indices `0 until out.size`, and an edge carries a caller payload such as a call, a label or a weight. Algorithm steps
and bounds: [Loopless path search](spec-algorithm-loopless-paths.md).

## Class / Type Specifications

### `RankedEdge<P>(rank: Int, payload: P, target: Int)`

Code: `algorithm/RankedEdge.kt`

- **Visibility:** Public class; `P` is covariant and may be null.
- **Responsibility:** Hold one directed edge: where it leads, its place among its source's edges and a caller value.
- **State:** `rank` is the place of the edge among the edges leaving the same node in tie order; `payload` is the
  caller value; `target` is the index of the node the edge enters.
- **Invariants:** None are checked. Equality is identity, so two parallel edges between the same nodes are two edges
  and the search tells them apart.
- **Lifetime:** Immutable. The search returns the objects it was given.

### `RankedPath<P>`

- **Visibility:** Public typealias for `List<RankedEdge<P>>`.
- **Responsibility:** Name a path from the start node as its edges in order; the source of the first edge is the
  start node and the target of each edge is the source of the next.

### `PathSet<P>(prefix: RankedPath<P>, excluded: List<RankedEdge<P>>, shortest: RankedPath<P>)`

Code: `algorithm/PathSet.kt`

- **Visibility:** Public class; `P` is covariant.
- **Responsibility:** Describe a set of loopless paths to the target by its prefix, its excluded edges and its
  shortest member.
- **State:** `prefix` is the edges every member starts with, empty for a set with no common edge. `excluded` is the
  edges no member takes right after `prefix`. `shortest` is the shortest member that comes first in tie order and
  starts with `prefix`. A member is a loopless path that starts with `prefix`, takes no excluded edge right after it
  and does not visit a node of `prefix` again.
- **Invariants:** `shortest` starts with `prefix` and is longer than it; no excluded edge is the edge of `shortest`
  that follows `prefix`.
- **Lifetime:** Immutable.

### `PathSearchResult<P>(kept: List<RankedPath<P>>, dropped: List<PathSet<P>>)`

Code: `algorithm/PathSearchResult.kt`

- **Visibility:** Public class; `P` is covariant.
- **Responsibility:** Return what one search keeps and what it leaves open.
- **State:** `kept` lists the kept paths, shortest first and, among equal lengths, in tie order. `dropped` lists the
  sets of loopless paths that no kept path belongs to; every loopless path to the target is kept or is a member of
  exactly one dropped set.
- **Invariants:** `kept` is empty exactly when the target is unreachable, and then `dropped` is empty.
- **Lifetime:** Immutable.

### `LooplessPathSearch<P>(out, sources, start, onSpurSearch = {})`

Code: `algorithm/LooplessPathSearch.kt`

- **Visibility:** Public class.
- **Responsibility:** Find the shortest path from `start` to a target and up to a given number of further shortest
  loopless paths, and return the sets that remain.
- **State:** `out` holds the edges leaving each node in rank order. `sources` holds, for each node, the source of each
  edge entering it, one entry per edge. `start` is the index of the start node. `onSpurSearch` is called once per
  spur search. The class holds the lists it was given and changes none; one search keeps its working state in locals,
  so one instance serves any number of searches, one at a time or in parallel when the lists and callback allow it.
- **Invariants:** `out` and `sources` have one size, the node count; each edge of `out[n]` appears as `n` in
  `sources[edge.target]`; `start` is a valid index.
- **Methods:** `search(target, extraPaths)` returns a `PathSearchResult`; private methods partition a set, run one
  spur search and compute the distances to the target.

## Function Specifications

### `search(target: Int, extraPaths: Int): PathSearchResult<P>`

- **Visibility:** Public method.
- **Responsibility:** Return the kept paths and dropped sets for one target.
- **Behavior:** Start with the set of every loopless path, find its shortest member by a spur search, and repeatedly
  keep the open set whose shortest member is first in the order below, then partition that set. Stop after
  `extraPaths + 1` kept paths or when no set is open. Order: fewer edges first; among equal lengths, the path whose
  first differing edge has the lower rank.
- **Input:** A `target` index and `extraPaths` at least 0. The caller changes neither list during the call.
- **Output:** At most `extraPaths + 1` kept paths and the sets still open after them. A target no path reaches gives
  two empty lists. The target equal to `start` is not a documented input.
- **Errors:** None for the documented input; a node index out of range throws `IndexOutOfBoundsException`.
- **Verification:** `LooplessPathSearchTest` covers the tie broken by rank, extra paths in length then rank order,
  the dropped sets, a loop and an edge back to the start, parallel edges, an unreachable target and the callback
  count.

## Exception / Error Types

The declarations introduce no exception type and check no invariant of the input.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.LooplessPathSearch
import edu.jhu.cobra.commons.graph.algorithm.RankedEdge

// Nodes 0 (start), 1 and 2; 0 leads to 2 directly and through 1.
val out = listOf(
    listOf(RankedEdge(0, "a", 1), RankedEdge(1, "b", 2)),
    listOf(RankedEdge(0, "c", 2)),
    emptyList(),
)
val sources = listOf(emptyList(), listOf(0), listOf(0, 1))
val result = LooplessPathSearch(out, sources, start = 0).search(target = 2, extraPaths = 0)
check(result.kept.single().map { it.payload } == listOf("b"))
check(result.dropped.single().shortest.map { it.payload } == listOf("a", "c"))
```

The shortest path takes `b`. The one set left open holds the paths that do not start with `b`; its shortest path
takes `a` then `c`.
