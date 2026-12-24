# Typed Edge Payloads Design

## Design Overview

- **Classes:** None. Two public extensions of `AbcMultipleGraph` in `edu.jhu.cobra.commons.graph`, in the file `TypedEdgeInsertion.kt` beside `TypedEdges.kt`: `getOrAddTypedEdge` and `addTypedEdgeWithPayload`.
- **Relationships:** Both read and write only through the public operations of `AbcMultipleGraph` and the property the caller names. `addTypedEdgeWithPayload` takes the `TypedEdgeKind` and the checks of `addTypedEdge` ([typed edges](design-typed-edges.md)) and tells an added [Edge](glossary/glossary-graph.md#edge) from an existing one, which `addTypedEdge` does not.
- **Abstract:** None.
- **Exceptions:** None of their own: `IllegalArgumentException` from the Node type checks, what the caller's lambdas throw, and `EntityNotExistException` when an end is no Node of the Graph.
- **Dependency roles:** Helpers over `AbcMultipleGraph.getEdge`, `AbcMultipleGraph.addEdge` and `criticalSection`.

The functions name no type of any application. Steps and bounds: [Typed edge payloads](spec-typed-edge-payloads.md).

Both insertion operations require [GraphWrite](design-graph.md#graphwrite) even on reuse. Pass the same [TypeProperty](design-edge-type-property.md#typeproperty) for a field during insertion and queries. Queries need no context.

## Function Specifications

### `getOrAddTypedEdge(from, to, type, typeProperty)`

Code: `TypedEdgeInsertion.kt`

- **Visibility:** Public extension of `AbcMultipleGraph<*, E>`.
- **Responsibility:** Return the Edge between two Nodes whose tag is the name of an edge type, added and typed when absent.
- **Behavior:** In one critical section of the Storage, get the Edge by `(from, to, type.name)` or add it and set `typeProperty` to `type`.
- **Input:** Any two Nodes; no Node type is checked. **Output:** The Edge. **Errors:** `EntityNotExistException` when an end is no Node of the Graph and the Edge is absent.
- **Verification:** `TypedEdgeInsertionTest` checks the addition, the type property and the repeat.

### `addTypedEdgeWithPayload(from, to, kind, validate, initialize, matches)`

- **Visibility:** Public extension of `AbcMultipleGraph<N, E>`.
- **Responsibility:** Add the Edge of a kind between two typed Nodes with a payload written once, or find it and require the same payload.
- **Behavior:** Check `from`, then `to`, then run `validate`; only then, in one critical section of the Storage, get the Edge by `(from, to, kind.edgeType.name)`. An absent Edge is added, gets `kind.edgeTypeProperty` set to `kind.edgeType`, and is passed to `initialize`. An existing Edge is passed to `matches`.
- **Input:** `initialize` writes the payload and runs only for an Edge this call added. `matches` reads the payload and throws for another one; it runs only for an existing Edge and writes nothing in the call. `validate` throws for an unacceptable payload and defaults to accepting any.
- **Output:** The Edge. **Errors:** `IllegalArgumentException` from a check; what `validate`, `initialize` and `matches` throw; `EntityNotExistException` when an end is no Node of the Graph.
- **Verification:** `TypedEdgeInsertionTest` checks the one call of `initialize` on insertion, the one call of `matches` on reuse, that a failing `matches` leaves the stored payload, and the failure before any write.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.TypeProperty
import edu.jhu.cobra.commons.graph.TypedEdgeKind
import edu.jhu.cobra.commons.graph.addTypedEdgeWithPayload
import edu.jhu.cobra.commons.graph.getOrAddTypedEdge
import edu.jhu.cobra.commons.value.strVal

// Nodes carry a Role and Edges carry a Link type; the graph class declares them.
val linkField = TypeProperty<MyEdge, Link>("link", Link.UNDEFINED)
graph.storage.atomic {
    val edge = graph.getOrAddTypedEdge(a, b, Link.NEXT, linkField)
    val kind = TypedEdgeKind(Role.CALLER, Role.TARGET, Link.CALLS, linkField) { (it as MyNode).role.name }
    graph.addTypedEdgeWithPayload(
        caller, target, kind,
        initialize = { it["note"] = text.strVal },
        matches = { require(it["note"] == text.strVal) { "Edge already has another note" } },
    )
}
```
