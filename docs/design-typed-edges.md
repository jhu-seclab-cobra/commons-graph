# Typed Edges Design

## Design Overview

Code: `TypedEdges.kt`

- **Classes:** Public `TypedEdgeKind<E, T>`.
- **Functions:** Public `requireNodeType`, `addTypedEdge`, `raiseProperty`, `getTypedChildren`, `getSelectedTargets`
  and `getSelectedSources`; `addTypedEdge`, `getTypedChildren`, `getSelectedTargets` and `getSelectedSources` are
  extensions of `AbcMultipleGraph<N, E>`, and the other two are top-level functions.
- **Relationships:** The functions read and write only through the public operations of `AbcMultipleGraph` and the
  properties the caller names; `TypedEdgeKind` holds the caller's types and readers and no state of a Graph.
- **Abstract:** None.
- **Exceptions:** No exception type; the functions raise `IllegalArgumentException`, `IllegalStateException` and
  `EntityNotExistException`.
- **Dependency roles:** Data holder: `TypedEdgeKind`. Helpers: the functions, each a short sequence of Graph
  operations with the checks of a typed Edge in a fixed order.

The file lives in `edu.jhu.cobra.commons.graph` in the core `commons-graph` module, beside `AbcMultipleGraph`. A typed
Node carries a type that the caller reads from it; a typed Edge carries an edge type in a property and in its
[tag](glossary/glossary-graph.md#edge). The library names no type of any application: the caller supplies the expected
types, the readers, the payload steps and the selection of Edges by [`Label`](glossary/glossary-labels.md#label). See [typed Edge operations](spec-typed-edges.md) for steps and bounds.
To validate an existing Edge and its endpoints against a `TypedEdgeKind` without writing, call [`requireTypedEdge`](design-typed-edge-check.md).

## Class / Type Specifications

### `TypedEdgeKind<E, T>`

Code: `TypedEdgeKind.kt`

- **Responsibility:** Group the type contract of one kind of Edge so that a call states it once: `fromType` and
  `toType` (the types the two end Nodes must carry), `edgeType` (an `IEntity.Type` whose name is the tag of every Edge
  of the kind), `edgeTypeProperty` (the property of `E` that holds the edge type) and `nodeTypeName` (reads the name of
  the type a Node carries, or null).
- **State:** The five values, read-only.
- **Methods:** None.
- **Lifetime:** The caller creates it once per kind and reuses it for every call.
- **Threading:** Immutable; `nodeTypeName` is called by the thread of each call.

Both `addTypedEdge` and `raiseProperty` require [GraphWrite](design-graph.md#graphwrite) even on reuse. Pass the same [TypeProperty](design-edge-type-property.md#typeproperty) for a field during insertion and queries. Queries need no context.

## Function Specifications

### `requireNodeType(node, expected, typeNameOf)`

- **Responsibility:** Check that a Node carries an expected type.
- **Behavior:** Compare `typeNameOf(node)` with `expected.name`.
- **Input:** Any Node; a reader that does not write.
- **Output:** None. **Errors:** `IllegalArgumentException` "Node <id> must be <expected name>" on a difference,
  including a null name.

### `addTypedEdge(from, to, kind, validate, record)`

- **Responsibility:** Add an Edge of a kind between two typed Nodes, or find it, with an optional payload, in one
  critical section.
- **Behavior:** Check `from`, then `to`, then run `validate`; only then, in one critical section of the Storage, get the
  Edge by `(from, to, kind.edgeType.name)` or add it and set `kind.edgeTypeProperty` to `kind.edgeType`, call `record`
  on it and return it. With the defaults the call is the typed get-or-add of one Edge.
- **Input:** `validate` throws for an unacceptable payload and writes nothing; `record` writes the payload onto the Edge
  and runs for an existing Edge too, so a repeated call records again.
- **Output:** The Edge. **Errors:** `IllegalArgumentException` from a check; what `validate` throws; `EntityNotExistException`
  when an end is no Node of the Graph.

### `raiseProperty(entity, property, value, order)`

- **Responsibility:** Keep a stored value that only rises under a caller's order, such as a certainty.
- **Behavior:** Read the stored value; when `order` ranks it below `value`, write `value`. An equal or higher stored
  value stays.
- **Input:** An enum implementing `IEntity.Type` and its order.
- **Output:** True only when the order allowed the write and the previous value differs. **Errors:** None of its own. Inside `record` of `addTypedEdge` the read and
  the write belong to the critical section of that call.

### `getTypedChildren(of, ofType, nodeTypeName, edgeType, edgeTypeProperty)`

- **Responsibility:** List the children of a typed Node over one edge type.
- **Behavior:** Check `of`, then return `getChildren` over the Edges whose `edgeTypeProperty` equals `edgeType`.
- **Output:** The children as a materialized sequence, in the order of the outgoing Edges.
- **Errors:** `IllegalArgumentException` from the check.

### `getSelectedTargets(of, ofType, nodeTypeName, label, select)`

- **Responsibility:** Return the destinations of the Edges that a caller's selection by label picks.
- **Behavior:** Check `of`, call `select(of.id, label)` once and read the destination of each returned Edge.
- **Output:** The destination Nodes in selection order, each once.
- **Errors:** `IllegalArgumentException` from the check; `IllegalStateException` "Dangling edge to <id>" for a
  destination that is no Node of the Graph.

### `getSelectedSources(of, ofType, nodeTypeName, edgeType, edgeTypeProperty, label, select)`

- **Responsibility:** Return the sources of the incoming Edges of one type that a label selects.
- **Behavior:** Check `of`; in one critical section take the incoming Edges whose type is `edgeType`; under
  `Label.SUPREMUM` keep all of them, under another label keep an Edge when `select(source, label)` returns an Edge with
  its storage ID; read the sources.
- **Output:** The source Nodes as a materialized sequence, in the order of the incoming Edges.
- **Errors:** `IllegalArgumentException` from the check.

## Exception / Error Types

No exception type is introduced. A caller that needs another failure type wraps the call.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.TypeProperty
import edu.jhu.cobra.commons.graph.TypedEdgeKind
import edu.jhu.cobra.commons.graph.addTypedEdge
import edu.jhu.cobra.commons.graph.getSelectedSources
import edu.jhu.cobra.commons.graph.getTypedChildren
import edu.jhu.cobra.commons.graph.poset.Label
import edu.jhu.cobra.commons.graph.raiseProperty
import edu.jhu.cobra.commons.value.strVal

// Nodes carry a Role and Edges carry a Link type and a Level; the graph class declares them.
val linkField = TypeProperty<MyEdge, Link>("link", Link.UNDEFINED)
val kind = TypedEdgeKind(Role.CALLER, Role.TARGET, Link.CALLS, linkField) { (it as MyNode).role.name }
val levelField = TypeProperty<MyEdge, Level>("level", Level.LOW)
val edge = graph.storage.atomic {
    graph.addTypedEdge(caller, target, kind, validate = { check(payload.isValid()) }) {
        it["note"] = payload.text().strVal
        raiseProperty(it, levelField, Level.HIGH, compareBy { level -> level.ordinal })
    }
}
val reached = graph.getTypedChildren(caller, Role.CALLER, kind.nodeTypeName, Link.CALLS, linkField).toList()
val callers = graph.getSelectedSources(
    target, Role.TARGET, kind.nodeTypeName, Link.CALLS, linkField, Label.SUPREMUM,
) { id, label -> selectOutgoing(id, label) }.toList()
```
