# Terminal vertices

## Design Overview

The public function in `algorithm/TerminalVertices.kt` belongs to the core `commons-graph` module.
Its [search](spec-algorithm-terminal-vertices.md) marks keys on push and exhausts one start at a time.
The keyed [depth-first sequence](design-algorithm-depth-first-walk.md) takes all starts together
and marks on pop, which can select a different vertex with the same key.

## Class / Type Specifications

Each iteration owns its stack and seen keys. A second iteration requires repeatable starts.

## Function Specifications

### `terminalVertices`

Code: `algorithm/TerminalVertices.kt`

```kotlin
public fun <V, K> terminalVertices(
    starts: Sequence<V>,
    keyOf: (V) -> K,
    stop: (V) -> Boolean,
    predecessors: (V) -> Iterable<V>,
): Sequence<V>
```

- **Responsibility** — Find matching vertices without reading beyond a requested match.
- **Input** — Ordered starts and finite predecessor iterables with stable key equality and hash codes.
  Use finite starts and a finite reachable graph for complete enumeration.
- **Behavior** — Test each popped vertex once. A match ends its path. Push unseen predecessors
  of other vertices in iteration order, taking the last pushed first.
- **Output** — A lazy sequence of matches including matching starts, once per key across all starts.
- **Errors** — Callback and iteration exceptions propagate when the consumer requests an element.

## Exception / Error Types

The function declares no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.terminalVertices

val matches = terminalVertices(sequenceOf(0, 1), keyOf = { it }, stop = { it > 0 }) { listOf(1, 2) }
check(matches.toList() == listOf(2, 1))
```
