# Edge Removal Design

## Design Overview

- **Classes:** None. One public inline function in `edu.jhu.cobra.commons.graph`, in the file `EdgeRemoval.kt` beside
  `TypedEdges.kt`: `removeEdges`.
- **Relationships:** Calls neither a graph, a storage nor a critical section: the caller passes the
  [Edges](glossary/glossary-graph.md#edge) it has read and the lambdas that test and remove.
- **Abstract:** None.
- **Exceptions:** None of its own; whatever a lambda throws.
- **Dependency roles:** Helper.

The function names no type of any application. It exists because a caller that replaces the one target of a Node (it
drops the label of every Edge that carries it, then adds one Edge that carries it) must take its removals from a
snapshot, since each removal changes the adjacency that the Edges were read from. The test of an Edge stays with the
caller, because only the caller knows which labels, tags or endpoints an Edge counts under; the addition that follows
is the caller's next statement. Steps and bounds: [Edge removal](spec-edge-removal.md).

## Function Specifications

### `removeEdges(edges, matches, remove)`

Code: `EdgeRemoval.kt`

- **Visibility:** Public inline top-level function.
- **Responsibility:** Remove every Edge of a sequence that a test accepts, with the accepted Edges fixed before the
  first removal.
- **Behavior:** One pass over `edges` calls `matches` on each Edge and collects the accepted ones; then `remove` is
  called on each collected Edge in the order of the pass.
- **Input:** `edges`, the Edges of one Node; `matches`, the test; `remove`, the removal of one Edge. **Output:** None.
  **Errors:** None of its own.
- **Verification:** `EdgeRemovalTest` checks that a removal which shortens the list `edges` reads loses no accepted
  Edge, the call counts of the two lambdas and an empty sequence.

## Caller Example

```kotlin
import edu.jhu.cobra.commons.graph.removeEdges

// One Edge of tag "owns" per (node, label) after the block; `labels` is the caller's visible label set.
graph.atomic {
    removeEdges(graph.getOutgoingEdges(node.id, "owns"), { label in it.labels }) { graph.removeLabel(it, label) }
    graph.addOwns(node, target, label)
}
```
