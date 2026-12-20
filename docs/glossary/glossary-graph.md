# Glossary — Graph

## Graph data

### Graph
- **Definition:** A directed property graph with application-supplied vertex identifiers and source–destination–tag connection identities, independent of its storage backend.
- **Example:** Vertices a and b joined by (a, b, calls) → a Graph containing two Nodes and one Edge.
- **Source:** `IGraph.kt` `IGraph`; `AbcMultipleGraph.kt` `AbcMultipleGraph`; `docs/model.md` Graph lifecycle

### Node
- **Definition:** A vertex registered in a Graph under an application-supplied identifier and carrying typed properties.
- **Example:** `graph.addNode("a")` → the Node identified by a.
- **Source:** `AbcNode.kt` `AbcNode`; `AbcMultipleGraph.kt` `addNode`

### Edge
- **Definition:** A directed connection added between two Nodes of one Graph and identified by its source identifier, destination identifier and tag.
- **Example:** `graph.addEdge("a", "b", "calls")` → the Edge (a, b, calls).
- **Source:** `AbcEdge.kt` `AbcEdge`; `AbcMultipleGraph.kt` `addEdge`

### Entity
- **Definition:** A Node or Edge whose typed properties are accessed through its bound storage.
- **Example:** A Node a and an Edge (a, b, calls) → two Entities with separate property sets.
- **Source:** `IEntity.kt` `IEntity`; `AbcEntity.kt` `AbcEntity`

### Storage
- **Definition:** A directed property graph engine that manages vertex records, connection records, adjacency and typed properties through storage-local integer identifiers.
- **Example:** A `NativeStorageImpl` containing two node rows and one edge row → the Storage behind a Graph.
- **Source:** `storage/IStorage.kt` `IStorage`; `docs/design-storage.md` IStorage

## Loop records

### Back-edge value
- **Definition:** The value of one binding on a return to a loop entry, paired with the source of the back edge and the label of that arrival.
- **Example:** A return from `s` under label `l` with value `v` → `BackEdgeValue(s, l, v)`.
- **Source:** `record/LoopRecord.kt` `BackEdgeValue`

### Loop binding
- **Definition:** A record that pairs a binding and its value node at loop entry with the ordered entry values and back-edge values of that binding.
- **Example:** Binding `x` at node `p` with entry value `a` and no return yet → `LoopBinding(x, p, listOf(a), emptyList())`.
- **Source:** `record/LoopRecord.kt` `LoopBinding`

### Loop record
- **Definition:** The ordered list of loop bindings for one loop entry.
- **Example:** A loop entry with bindings `x` then `y` → a record with the row for `x` followed by the row for `y`.
- **Source:** `record/LoopRecord.kt` `LoopRecord`; `record/LoopRecordCodec.kt` `LoopRecordCodec`
