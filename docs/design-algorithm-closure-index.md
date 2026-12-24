# Reverse closure with records by predecessor

## Design Overview

The public function in `algorithm/ClosureIndex.kt` in the core `commons-graph` module builds
an [index](spec-algorithm-closure-index.md) while supplying neighbors to
[the closure](design-closures.md). A record can lead to several predecessors. The caller
can use the index to follow those records in the opposite direction without reading them again.

## Class / Type Specifications

The caller supplies vertices of type `V` and records of type `R`. The set used for discovery
is the first result. The second result maps vertices to lists of the original records.

## Function Specifications

### `closureIndex`

Code: `algorithm/ClosureIndex.kt`

```kotlin
public fun <V, R> closureIndex(
    starts: Collection<V>,
    incoming: (V) -> Sequence<R>,
    predecessors: (R) -> Iterable<V>,
): Pair<Set<V>, Map<V, List<R>>>
```

- **Responsibility** — Collect the reverse closure and group incoming records by predecessor.
- **Input** — Finite starts, reachable vertices, record sequences and predecessor iterations.
  Vertices have stable equality and hashes. Each input iteration may be single-use.
- **Behavior** — Read each reached vertex once in breadth-first order. Index each record
  for every predecessor occurrence, including already reached vertices.
- **Output** — Vertices in discovery order and nonempty lists in encounter order.
  Map key order is unspecified.
- **Errors** — Callback and iteration exceptions propagate.

## Exception / Error Types

The function defines no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.closureIndex

val records = mapOf("end" to listOf("left", "right"))
val (vertices, index) = closureIndex(
    starts = listOf("end"),
    incoming = { records[it].orEmpty().asSequence() },
    predecessors = { listOf("start") },
)
check(vertices.toList() == listOf("end", "start"))
check(index["start"] == listOf("left", "right"))
```
