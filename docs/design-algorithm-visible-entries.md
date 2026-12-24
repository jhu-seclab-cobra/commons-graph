# Visible entries

## Design Overview

The public function in `algorithm/VisibleEntries.kt` belongs to the core `commons-graph` module.
It uses [forEachClosure](design-closures.md) for queue order and first discovery.
The [entry walk](spec-algorithm-visible-entries.md) reads and emits entries when the queue reaches
their vertex, before reading that vertex's predecessors.

## Class / Type Specifications

Each call owns the seen vertices and queue. Each pair holds a vertex and its incoming blocked
entry keys. Only the vertex participates in the visit test. Entry keys have a separate type.

## Function Specifications

### `forEachVisibleEntry`

Code: `algorithm/VisibleEntries.kt`

```kotlin
public inline fun <V, E, K> forEachVisibleEntry(
    starts: Iterable<Pair<V, Set<K>>>,
    entries: (V) -> Iterable<E>,
    keyOf: (E) -> K,
    alwaysVisible: (E) -> Boolean,
    predecessors: (V) -> Sequence<V>,
    emit: (V, E) -> Unit,
): Unit
```

- **Responsibility** — Deliver visible entries with their owning vertices.
- **Input** — Finite starts, graph, entries and predecessors. Vertices and keys have stable equality
  and hash codes. Keep initial sets stable. A sequence lets the caller project predecessors on demand.
- **Behavior** — Visit vertices breadth first, including starts, in first discovery order.
  Pass each always-visible entry and each other entry whose key is unblocked to `emit` in entry order.
  Only entries outside the always-visible group contribute keys to predecessor visits.
- **Output** — The caller receives each occurrence through `emit`. The function returns `Unit`.
- **Errors** — Callback and iteration exceptions propagate unchanged.

## Exception / Error Types

The function declares no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.forEachVisibleEntry

val found = mutableListOf<String>()
forEachVisibleEntry(
    starts = listOf(1 to setOf("a")),
    entries = { if (it == 1) listOf("a", "b") else listOf("b", "c") },
    keyOf = { it },
    alwaysVisible = { false },
    predecessors = { if (it == 1) sequenceOf(2) else emptySequence() },
) { _, entry -> found += entry }
check(found == listOf("b", "c"))
```
