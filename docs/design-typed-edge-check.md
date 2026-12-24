# Typed Edge Check Design

## Design Overview

- **Classes:** None. One public extension of `AbcMultipleGraph<N, E>` in `edu.jhu.cobra.commons.graph`, `requireTypedEdge`, in the file `TypedEdgeCheck.kt` beside `TypedEdges.kt`.
- **Relationships:** `requireTypedEdge` takes an existing [Edge](glossary/glossary-graph.md#edge) and a `TypedEdgeKind` ([typed edges](design-typed-edges.md)) and checks the edge type and both end [Nodes](glossary/glossary-graph.md#node) through `AbcMultipleGraph.getNode` and the readers in the kind.
- **Abstract:** None.
- **Exceptions:** None of its own: `IllegalArgumentException` when the edge type differs, an end Node is absent from the Graph or an end Node carries another type.
- **Dependency roles:** Read-only check helper over `AbcMultipleGraph.getNode`, `TypedEdgeKind.edgeTypeProperty` and `TypedEdgeKind.nodeTypeName`.

The function names no type of any application. Steps and bounds: [Typed edge check](spec-typed-edge-check.md).

## Function Specifications

### `requireTypedEdge(edge, kind)`

Code: `TypedEdgeCheck.kt`

- **Visibility:** Public extension of `AbcMultipleGraph<N, E>`.
- **Responsibility:** Check that an existing Edge satisfies the edge type and end-Node type contract of `kind` without writing anything.
- **Behavior:** Check in order that `kind.edgeTypeProperty.get(edge) == kind.edgeType`, that `getNode(whoseID = edge.srcNid)` exists with `kind.nodeTypeName` equal to `kind.fromType.name`, and that `getNode(whoseID = edge.dstNid)` exists with `kind.nodeTypeName` equal to `kind.toType.name`. The first failing check ends the call.
- **Input:** Any `E` and `TypedEdgeKind<E, T>` whose `nodeTypeName` writes nothing. **Output:** None.
- **Errors:** `IllegalArgumentException` `"<edge> must be <edgeType name>"` on an edge type mismatch, `"Source of <edge> must be <fromType name>"` on a missing or mismatched source Node, and `"Target of <edge> must be <toType name>"` on a missing or mismatched destination Node.
- **Verification:** `TypedEdgeCheckTest` checks a valid Edge with no writes, each single-check failure, both missing-end failures, and the check order when multiple checks fail.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.TypedEdgeKind
import edu.jhu.cobra.commons.graph.requireTypedEdge

// Nodes carry a Role and Edges carry a Link type; the graph class declares them.
val kind = TypedEdgeKind(Role.CALLER, Role.TARGET, Link.CALLS, MyEdge::link) { (it as MyNode).role.name }
graph.requireTypedEdge(edge, kind)
```
