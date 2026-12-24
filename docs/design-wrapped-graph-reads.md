# Wrapped Graph Reads Design

## Design Overview

- **Classes:** Public `WrappedGraphReads<N, E, WN, WE>` in `edu.jhu.cobra.commons.graph`, in the file
  `WrappedGraphReads.kt` beside `TypedEdges.kt`.
- **Relationships:** Calls the structural reads of [`IGraph`](design-graph.md#igraph) (`getNode`, `getAllNodes`,
  `getAllEdges`, `getOutgoingEdges`, `getIncomingEdges`, `getChildren`, `getParents`, `getDescendants`,
  `getAncestors`) and `nodeIDs`, and nothing else. It holds the graph and the two wrappers and owns no state.
- **Abstract:** None.
- **Exceptions:** None of its own; whatever the called read or a lambda raises.
- **Dependency roles:** Helper over an `IGraph`; its two lambdas are the wrappers.

A caller that exposes a graph to code that must not touch the graph's own [Nodes](glossary/glossary-graph.md#node) and
[Edges](glossary/glossary-graph.md#edge) (a read-only view that copies the properties it shows) wraps each entity
that a read returns and each entity that a predicate of the caller receives. The class does that wrapping once, for
the ten structural reads, and names no type of any application: the node wrapper and the edge wrapper are its
arguments. Steps and bounds: [Wrapped graph reads](spec-wrapped-graph-reads.md).

## Class / Type Specifications

### `WrappedGraphReads`

Code: `WrappedGraphReads.kt`

- **Responsibility:** Answer the ten structural reads of a graph with wrapped Nodes and Edges.
- **State:** `graph`, `wrapNode` and `wrapEdge`, all constructor arguments and immutable.
- **Methods:**
  - `nodeIDs`: the node IDs of the graph.
  - `node(whoseID)`: the wrapped Node, or null.
  - `nodes(doSatisfy)` and `edges(doSatisfy)`: every Node or Edge, wrapped, filtered by `doSatisfy` on the wrapper.
  - `outgoing(of)` and `incoming(of)`: the wrapped Edges of a Node in one direction.
  - `children(of, edgeCond)`, `parents(of, edgeCond)`, `descendants(of, edgeCond)` and `ancestors(of, edgeCond)`:
    the wrapped Nodes of the graph's traversal over the Edges that `edgeCond` accepts on their wrappers.
- **Threading:** The wrapper adds no lock or shared state. The underlying Graph determines when it reads and filters Edges. The wrapper maps results during iteration.
- **Verification:** `WrappedGraphReadsTest` checks each read, that an entity is wrapped once per return, and that a
  predicate sees the wrapper.

## Caller Example

```kotlin
import edu.jhu.cobra.commons.graph.WrappedGraphReads

// A read-only view over MyGraph; SnapshotNode and SnapshotEdge copy what they expose.
class ReadOnlyView(graph: MyGraph) {
    private val reads = WrappedGraphReads(graph, ::SnapshotNode, ::SnapshotEdge)

    fun callees(of: NodeID) = reads.children(of) { it.isCall }
    fun allNodes() = reads.nodes()
}
```
