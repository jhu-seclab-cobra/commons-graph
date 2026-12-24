# Keeping the first marker for each key

## Design Overview

The public function in `commons-graph`, package `edu.jhu.cobra.commons.graph.algorithm`,
uses [insertion propagation](design-algorithm-insertion-propagation.md) on pairs.
Its ordered map keeps the result and decides which vertices to expand.
The caller supplies the key, incoming pairs and acceptance test.

## Function Specifications

### `firstMarkedWalk(start: V, startMarker: M, keyOf: (V) -> K, incoming: (V) -> Sequence<Pair<V, M>>, accept: (V, V) -> Boolean): List<Pair<V, M>>` <a id="firstmarkedwalk"></a>

Code: `algorithm/FirstMarkedWalk.kt`

- **Responsibility** — Return each reached vertex with the marker of the first pair removed for its key.
- **Behavior** — The start pair comes first. Each incoming pair passes through `accept` in sequence order,
  with the expanded vertex first. Equal keys compete only when their pairs leave the queue.
  See [steps and bounds](spec-algorithm-first-marked-walk.md).
- **Input** — Finitely many reachable keys with stable equality and hash codes.
  Each `incoming` sequence is finite. Markers may be null.
- **Output** — One pair per key in order of first removal, including the supplied start marker.
- **Verification** — `FirstMarkedWalkTest` checks order, competing pairs, rejection, cycles and callback order.

## Exception / Error Types

Callback and iteration exceptions reach the caller.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.firstMarkedWalk

val edges = mapOf("a" to listOf("b" to 1, "b" to 2))
val pairs = firstMarkedWalk(
    start = "a",
    startMarker = 0,
    keyOf = { it },
    incoming = { edges[it].orEmpty().asSequence() },
    accept = { from, next -> from != next },
)
check(pairs == listOf("a" to 0, "b" to 1))
```
