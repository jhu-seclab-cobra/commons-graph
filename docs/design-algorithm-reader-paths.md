# Trail Search Design

## Design Overview

- **Classes:** None; the function keeps its state in locals of one call.
- **Relationships:** Independent of the other algorithm functions; it reads no Graph, Storage or Node ID type.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type.
- **Dependency roles:** Kotlin collections hold the chain, the set of edges on it and the edge iterators; caller
  functions supply the end test, the incoming edges of a node and the node an edge comes from.

The function lives in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, beside the
functions of [Graph algorithm design](design-algorithm.md). The node type `N` and the edge type `E` are type
parameters, so a caller whose edges are records of a summary table, a typed edge query or a plain map uses the
function unchanged. Steps and bounds: [Trail search](spec-algorithm-reader-paths.md).

## Function Specifications

### `forEachTrail(starts: Iterable<N>, isEnd: (N) -> Boolean, incoming: (N) -> Iterable<E>, sourceOf: (E) -> N, finishTrail: (List<E>, N) -> Unit)` <a id="foreachtrail"></a>

Code: `algorithm/TrailSearch.kt`

- **Visibility:** Public; not `inline`, since its local functions and the four caller functions are held for the
  whole search.
- **Responsibility:** Give each trail, a chain of incoming edges that repeats no edge, from a start to an end node to
  `finishTrail`.
- **Behavior:** The search is depth first with its own stacks, so the chain length does not use the call stack. A node
  that is not an end gets one iterator over its incoming edges. The first edge of the iterator that is not on the
  chain is taken: it joins the chain and the search moves to `sourceOf(edge)`. An edge on the chain is skipped for
  good by that iterator. A node whose iterator is used up is left, and the edge that led to it leaves the chain. An
  end node hands the chain and itself to `finishTrail` and is left at once. Each start is tried in the order
  given; a start that is an end gives the empty chain.
- **Input:** A finite structure. `E` has stable equality and hash code; two equal edges count as one edge. A node
  may appear several times on one chain. `incoming` may return the same list each time it is asked.
- **Output:** None; `finishTrail` is called once per trail. The chain is the search's own list: the caller reads it
  inside the call and copies it to keep it. A trail is built only as that chain, never as a separate collection.
- **Errors:** None for the documented input; an exception of a caller function reaches the caller unchanged and
  leaves no state behind.
- **Verification:** `TrailSearchTest` covers two chains to one end with the end and incoming calls counted against
  a hand count, an edge reused on another chain, a repeated edge skipped, a start that is an end and no start.

## Exception / Error Types

The function introduces no exception type.

## Caller Example

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.forEachTrail

class Edge(val name: String, val source: Int)

val incoming = mapOf(0 to listOf(Edge("a", 1), Edge("b", 2)), 1 to listOf(Edge("c", 3)), 2 to listOf(Edge("d", 3)))
val trails = mutableListOf<List<String>>()
forEachTrail(
    starts = listOf(0),
    isEnd = { it == 3 },
    incoming = { incoming[it].orEmpty() },
    sourceOf = { it.source },
    finishTrail = { chain, _ -> trails += chain.map { it.name } },
)
check(trails == listOf(listOf("a", "c"), listOf("b", "d")))
```
