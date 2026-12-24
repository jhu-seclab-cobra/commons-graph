# Positive-Length Search Design

## Design Overview

- **Classes:** None; the function keeps its state in locals of one call.
- **Relationships:** Independent of [Walk](design-algorithm-walk.md) and [Closures](design-closures.md); it differs from both in what it returns and in when it tests a node.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type.
- **Dependency roles:** Kotlin collections hold the queue and the marks; caller functions supply the neighbors of a node and the test.

The function lives in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, in the file `PositivePath.kt`. It names no Graph, Storage or Node ID type: the node type `N` is a type parameter and serves as its own key. Steps and bounds: [Positive-length search](spec-positive-search.md).

The backward search of [Closures](design-closures.md) (`memoizedBackwardSearch`) tests only predecessors that are not the start and keeps a cache and a parent map; this function tests a neighbor equal to the start, writes no cache and allocates one mark set and one queue. A caller whose answer is one Boolean over a search that may return to its start uses this function; a caller that shares answers among searches uses the backward search.

## Function Specifications

### `hasPositivePathTo(start: N, neighbors: (N) -> Iterable<N>, matches: (N) -> Boolean): Boolean`

Code: `algorithm/PositivePath.kt`

- **Visibility:** Public `inline`; it calls only Kotlin standard library declarations, so the explicit API mode accepts it. `neighbors` and `matches` are inlined into the caller.
- **Responsibility:** Answer whether a path of at least one step leads from `start` to a node that `matches` accepts, stopping at the first.
- **Behavior:** The search is breadth first. `neighbors` of a node is called once, when the node reaches the front of the queue; the start is the first node. Each neighbor is looked up in the mark set: a marked neighbor is skipped, any other is marked, tested with `matches` and, when the test fails and it is not the start, queued. The first neighbor that `matches` accepts ends the search with `true`; an empty queue ends it with `false`.
- **Input:** A finite structure; `N` has stable equality and hash code. `matches` returns the same answer for a node whenever it is asked, so a node tested once need not be tested again.
- **Output:** The Boolean. The start is a match only when a path of positive length returns to it.
- **Cost:** Call `neighbors` once per expansion and `matches` once per newly marked neighbor. Queue the start once and each distinct rejected neighbor other than the start once. A caller that moves a search of its own to this function keeps its order of tests only when that search was also breadth first and tested a neighbor before expanding the next node; a search that expands the newest node first can call `neighbors` or `matches` more often on an input with a match, and stays local.
- **Errors:** None for the documented input; an exception of a caller function reaches the caller unchanged.
- **Verification:** `PositivePathTest` covers the early stop with the neighbor and test calls counted, a neighbor reached twice, a cycle back to the start with a match and without one.

## Exception / Error Types

The function introduces no exception type.

## Caller Example

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.hasPositivePathTo

val next = mapOf(0 to listOf(1, 2), 1 to listOf(0), 2 to listOf(3))
check(hasPositivePathTo(0, { next[it].orEmpty() }) { it == 3 })
check(hasPositivePathTo(0, { next[it].orEmpty() }) { it == 0 })
check(!hasPositivePathTo(3, { next[it].orEmpty() }) { it == 3 })
```
