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
- **Source:** `record/LoopRecord.kt` `LoopRecord`; `record/LoopRecordCodec.kt` `LoopRecordCodec`; `record/LoopRecordOperations.kt` `references`, `withBackEdges`

## Edges and positions

### Node interning
- **Definition:** An operation that returns a validated Node for a stable key or creates the Node when the key is absent.
- **Example:** A lookup of `k` returns `n` and validation succeeds → the operation returns `n` without creating a Node.
- **Source:** `NodeInterning.kt` `internNode`

### Typed Edge kind
- **Definition:** A declaration of the expected source, destination and Edge types together with the readers used to check them.
- **Example:** Kind `(A, B, T)` → an Edge of type `T` from a Node of type `A` to one of type `B` matches.
- **Source:** `TypedEdgeKind.kt` `TypedEdgeKind`

### Pending annotation
- **Definition:** An annotation reserved for the next Edge write from a particular source key.
- **Example:** An annotation for `a` followed by writes from `b` then `a` → the write from `a` consumes it.
- **Source:** `PendingAnnotation.kt` `PendingAnnotation`

### Qualifier
- **Definition:** A fixed-width suffix separated from the base of a qualified tag by a designated character.
- **Example:** Tag `read@02` with separator `@` and width `2` → qualifier `02`.
- **Source:** `QualifiedTags.kt` `qualifierOf`

### Position index
- **Definition:** A grouping of outgoing Edges by source Node and position that retains the caller’s selection for each pair.
- **Example:** Edges `e, f` at position `1` of `a` → the selector for `(a, 1)` receives `[e, f]`.
- **Source:** `PositionIndex.kt` `PositionIndex`

### Role lookup
- **Definition:** A search for the owner of a position and the first role naming that position for the owner.
- **Example:** Roles `left, right` both name `p` for `a` → the lookup of `p` selects `a` and `left`.
- **Source:** `algorithm/RoleLookup.kt` `RoleLookup`

## Dependencies and partitions

### Dependent
- **Definition:** A key whose last recorded read determines which changes mark it for another read.
- **Example:** `d` reads `k` → `d` is a dependent of `k`.
- **Source:** `index/ReverseIncidenceIndex.kt` `record`

### Dependency
- **Definition:** A key read by a dependent and recorded so that a change to it can mark the dependent.
- **Example:** `d` reads `k` → `k` is a dependency of `d`.
- **Source:** `index/ReverseIncidenceIndex.kt` `mark`

### Reverse incidence index
- **Definition:** A relation from each dependency to the dependents whose latest records include it.
- **Example:** `d` replaces its read of `k` with a read of `j` → the index lists `d` under `j` alone.
- **Source:** `index/ReverseIncidenceIndex.kt` `ReverseIncidenceIndex`

### Partition
- **Definition:** A group of elements that a request can reach together by a common key.
- **Example:** `a` and `b` both belong to `p` → a request reaching `p` holds both.
- **Source:** `partition/PartitionMembership.kt` `PartitionMembership`

### Partition key
- **Definition:** A value identifying one partition to which an element belongs.
- **Example:** An entry belongs to `{p, q}` → either key suffices to select it by membership.
- **Source:** `partition/PartitionOrder.kt` `orderByPartition`

### Global key
- **Definition:** The partition key that makes an element available to every request.
- **Example:** Global key `g` and entry keys `{g}` → a request restricted to `{p}` holds the entry.
- **Source:** `partition/PartitionMembership.kt` `PartitionMembership`

### Ambiguous group
- **Definition:** A group of at least two eligible items with the same non-null key that all pass the caller’s test.
- **Example:** Accepted eligible items `x, y` with key `k` → the group at `k` is ambiguous.
- **Source:** `algorithm/AmbiguousGroups.kt` `ambiguousGroupMembers`

## Stored values and order

### Keyed index
- **Definition:** An association that reuses the decoded value of a key while it still represents the stored value.
- **Example:** A second read of `k` with a matching stored value → the previous decoded value is reused.
- **Source:** `index/KeyedIndex.kt` `KeyedIndex`

### Slot cache
- **Definition:** An association of a key and slot with the ordered set derived from the last stored list for that pair.
- **Example:** `[a, b, a]` with identity mapping at `(k, 0)` → the cached set iterates over `a, b`.
- **Source:** `index/SlotCache.kt` `SlotCache`

### Followed steps
- **Definition:** A log of changes that uses the reference identity of an earlier stored value to undo the steps that replaced it.
- **Example:** Changes `a → b → c` followed by the original `b` → the log undoes `b → c`.
- **Source:** `index/FollowedSteps.kt` `FollowedSteps`

### Framed digest
- **Definition:** A hexadecimal prefix of a SHA-256 digest computed over parts each preceded by its four-byte length.
- **Example:** Parts `ab, c` → the digest input frames lengths `2, 1` in that order.
- **Source:** `FramedDigest.kt` `framedDigestHex`

### Thread-scoped value
- **Definition:** A value bound to the calling thread for the duration of a synchronous action.
- **Example:** An action on thread `t` binds `x` → a read on `t` inside the action sees `x`.
- **Source:** `ThreadScopedValue.kt` `ThreadScopedValue`

### Numeric ID order
- **Definition:** An ordering of identifiers by prefix, numeric value of the suffix and text to break ties.
- **Example:** `n_10, n_9` → `n_9` precedes `n_10`.
- **Source:** `NumericIdOrder.kt` `numericIdOrder`

## Datalog

### tuple
- **Definition:** An ordered sequence of values with one value of the declared type for each column.
- **Example:** `edge(1, 2).` → the tuple `(1, 2)` in `edge`.
- **Source:** `commons-graph-datalog/src/main/kotlin/edu/jhu/cobra/commons/graph/datalog/Relation.kt` `Relation` property `tuples`

### Relation
- **Definition:** A named set of distinct tuples with an ordered list of uniquely named columns, each holding text or signed 64-bit integers.
- **Example:** `r(1). r(1).` with one numeric column → the Relation named `r` has one tuple, `(1)`.
- **Source:** `commons-graph-datalog/src/main/kotlin/edu/jhu/cobra/commons/graph/datalog/Relation.kt` `Relation`, `Column`, `ColumnType`

### Datalog program
- **Definition:** Text that declares derived Relations and uses facts and rules to derive tuples from supplied and derived Relations.
- **Example:** `.decl p(x: number) p(1).` → a Datalog program deriving one tuple of `p`.
- **Source:** `commons-graph-datalog/src/main/kotlin/edu/jhu/cobra/commons/graph/datalog/Program.kt` `Program`, `Rule`
