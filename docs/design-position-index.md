# Position Index Design

## Design Overview

- **Classes:** Public `PositionIndex` in `edu.jhu.cobra.commons.graph` (file `PositionIndex.kt`).
- **Functions:** Public `inline` top-level `labelsByLayer` in the same file.
- **Relationships:** Uses [`NodeID`](design-entity.md#nodeid), [`Label`](design-label.md) and `StorageLayer`; depends on no Graph or Storage state. The edge read, the position of an edge, the selection of the edges of one position and the label sets of a layer are caller lambdas.
- **Abstract:** None.
- **Exceptions:** None of its own; whatever the supplied lambdas raise.
- **Dependency roles:** Single-owner cache of one outgoing read per node and one selection per node and position. The caller owns what an edge, a position and a selection are and any lock; the class owns the grouping and the cache. `labelsByLayer` reads the [Active layer and Frozen layer](glossary/glossary-storage.md#active-layer) label sets of one edge and names the layer of each label.

Steps and bounds: [Position index](spec-position-index.md).

## Class / Type Specifications

### `PositionIndex<P, E, R>`

Code: `PositionIndex.kt`

- **Visibility:** Public class.
- **Constructor:** `PositionIndex(outgoing: (NodeID) -> Sequence<E>, positionOf: (E) -> P, select: (P, List<E>) -> List<R>)`.
- **State:** One map from a node to its edges grouped by position, and one map from a node and a position to the selection. Not thread-safe: one owner calls every operation.

## Function Specifications

### `PositionIndex.at(node: NodeID, position: P, within: (() -> List<R>) -> List<R> = { it() }): List<R>`

- **Responsibility:** Return the cached selection of `node` at `position`. On a miss, run inside `within` the read of the outgoing edges of `node` (only when `node` has no group yet), group them by `positionOf` in encounter order, and call `select(position, group)` with the group of `position` or an empty list.
- **Parameters:** `within` receives the miss computation and returns its result; it is not called for a cached selection. The default calls it directly. A caller that needs a lock passes it here; the class takes none.
- **Verification:** `PositionIndexTest` checks one read per node, one `select` per node and position with only the group of that position, that `within` wraps misses only, and the empty group.

### `labelsByLayer(labels: Iterable<Label>, labelsIn: (StorageLayer) -> Set<Label>?, emit: (Label, StorageLayer) -> R): List<R>`

- **Visibility:** Public `inline`.
- **Responsibility:** For each label in order, call `emit(label, ACTIVE)` when `labelsIn(ACTIVE)` holds it, else `emit(label, FROZEN)` when `labelsIn(FROZEN)` holds it, else give no result. A null set holds no label. `labelsIn` is called twice, once per layer, before the first label.
- **Verification:** `PositionIndexTest` checks that the active layer wins when both hold a label, the frozen layer, and that a label in neither layer and a null layer are omitted.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.PositionIndex

val index = PositionIndex<String, String, String>(
    outgoing = { _ -> sequenceOf("a1", "b1", "a2") },
    positionOf = { it.substring(0, 1) },
    select = { position, edges -> edges.map { "$position:$it" } },
)
check(index.at("n", "a") == listOf("a:a1", "a:a2")) // one read of "n"; "b" reads no edge
```
