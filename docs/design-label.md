# Label System Design

## Design Overview

- **Classes**: `Label`, `LabelID`, `IPoset`, `PosetDftImpl`, `LabelEdgeIndex`, `PosetTrait`
- **Relationships**: `IPoset` defines the pure Label hierarchy contract; `PosetDftImpl` implements `IPoset` with private caches; `PosetTrait` extends `IGraph` and provides label-filtered graph operations as default methods via a pluggable `IPoset`; `LabelEdgeIndex` is the per-graph label → edges index `PosetTrait` maintains; `AbcEdge.storedLabels` stores label assignments and `AbcEdge.labels` returns the visibility labels (see `design-entity.md`)
- **Abstract**: `IPoset` (implemented by `PosetDftImpl`); `PosetTrait` (mixed in by concrete graph classes)
- **Exceptions**: `EntityNotExistException` raised by `addEdge` on missing src/dst node and `MergeConflictException` raised by `mergeLabels` for opposing changes to one label
- **Dependency roles**: Data holders: `Label`. Orchestrator: `PosetTrait` (bridges poset to graph). Helpers: `IStorage` (poset store for label DAG persistence), `PosetDftImpl` (default `IPoset` implementation), `LabelEdgeIndex` (label carrier index).

The label system provides label-based edge visibility as an optional trait. Concrete graph classes opt in by mixing in `PosetTrait` and providing `override val poset: IPoset`. `AbcMultipleGraph` supplies `storage` and creates `labelIndex` on first use.

See `model.md` for label ordering semantics, edge visibility rules, and invariants. See `spec-graph.md` for the visibility filtering algorithm and `spec-poset-label-index.md` for the label carrier index.

## Class / Type Specifications

### Label

**Responsibility:** Inline value object representing a label in the partial-order structure. Code: `poset/Label.kt`

**State / Fields:**

```kotlin
typealias LabelID = String

@JvmInline
value class Label(private val strVal: StrVal) {
    constructor(core: LabelID) : this(StrVal(core))
    val core: LabelID      // strVal.core
    companion object {
        val INFIMUM: Label   // Greatest Lower Bound -- below all labels
        val SUPREMUM: Label  // Least Upper Bound -- above all labels
    }
}
```

A label is its canonical text: `Label(core)` keeps the `core` of `StrVal(core)` (commons-value `StrVal`), so two texts that stand for the same bytes, such as `"é"` and `"\uDCC3\uDCA9"`, are one label in the poset caches and in the stored label property. Canonical text keeps an unpaired surrogate outside U+DC80..U+DCFF as itself, so a label holding one, such as `"a\uD800"`, is distinct from every other label. `Label(strVal)` keeps the given `StrVal`, so a label read from a stored `StrVal` allocates no text.

See `model.md` for label ordering and structural-bound semantics.

---

### IPoset

**Responsibility:** Contract for a pure label partial-order set (poset). No graph awareness. Code: `poset/IPoset.kt`

**Methods:**

```kotlin
interface IPoset {
    val allLabels: Set<Label>
    fun resolveLabelId(label: Label): Int?
    fun getParents(label: Label): Map<String, Label>
    fun setParents(label: Label, parents: Map<String, Label>)
    fun getAncestors(label: Label): Sequence<Label>
    fun compare(a: Label, b: Label): Int?
}
```

| Method | Behavior | Input | Output | Errors |
|--------|----------|-------|--------|--------|
| `allLabels` | All labels registered in the poset, including `INFIMUM` and `SUPREMUM` | -- | `Set<Label>` | -- |
| `resolveLabelId(label)` | Looks up the existing stored row without creating one; structural bounds have no ID until stored | `label` | Stored `Int` ID, or null when absent | -- |
| `getParents(label)` | Named parent relationships for a label | `label` | `Map<String, Label>` | -- |
| `setParents(label, parents)` | Replaces all parent relationships for a label | `label`; `parents` | -- | -- |
| `getAncestors(label)` | All ancestor labels traversing upwards through parent hierarchy via BFS | `label` | `Sequence<Label>` | -- |
| `compare(a, b)` | Compares two labels in the poset | `a`; `b` | `Int?` -- 0 if equal, positive if a > b, negative if a < b, null if incomparable | -- |

---

### PosetDftImpl

**Responsibility:** Default `IPoset` implementation backed by an `IStorage` for label DAG persistence. All caching state is private. Every public operation runs inside `storage.criticalSection` (`design-storage.md`), so cache reads/writes and closure rebuilds never interleave with a concurrent mutation. Code: `poset/PosetDftImpl.kt`

**Constructor:** `PosetDftImpl(storage: IStorage)`

When `storage` is an `IRevertibleStorage`, the constructor subscribes a `RevertListener`: a revert evicts the removed label nodes from the label↔`Int` caches and drops their closure rows; the other rows stay unless the notice shows a parent edge of a surviving label removed or exposed again, which discards the closure (`spec-poset.md` Maintain closure, `spec-storage.md` Revert). `getParents` and `getAncestors` read the parent edges of a label from storage once and then from a memo keyed by label node, which holds one entry per label (its parent map and parent node IDs) and no ancestor list; `setParents` that changes the parents of a label removes the entry of that label, and a revert removes every entry (`spec-poset.md` Parent and Ancestor Reads).

The poset store uses auto-generated `Int` IDs:

| Poset concept | IStorage mapping |
|---------------|-------------------|
| Label `L` | Node with property `"label"` = `L.core` as `StrVal` |
| `setParents(L, mapOf("sub" to P))` | Edge from `L`'s node to `P`'s node, tag = `"sub"` |

---

### AbcEdge.labels, AbcEdge.storedLabels and AbcEdge.indexedLabels

**Responsibility:** `storedLabels` stores the set of labels assigned to an edge; `labels` returns the visibility labels `PosetTrait` filters by; `indexedLabels` returns the labels `LabelEdgeIndex` lists the edge under and checks a carrier by.

```kotlin
open val labels: Set<Label>      // default: storedLabels
open val indexedLabels: Set<Label> // default: storedLabels
val storedLabels: Set<Label>
```

`storedLabels` is backed by a `ListVal` storage property. Only the internal `recordStoredLabels` writes this property for `PosetTrait` (`addEdge`/`delEdge` with a label, `relabel`, `copyLabel`, `visitLabeledEdgesSince`, `setLabels`), which keeps `LabelEdgeIndex` complete. `labels` returns `storedLabels` unless an edge type overrides it to add the labels its graph implies from its own records; the visibility filter reads `labels`, the label assignments read `storedLabels`, and `LabelEdgeIndex`, `getLabeledEdges`, `visitLabeledEdgesSince` and `copyLabel` list an edge under and verify a carrier by `indexedLabels`, so a label an edge only implies has no carrier in the index and a write never stores it. `indexedLabels` is `storedLabels` unless an edge type overrides it to add labels its storage keeps for the edge beyond the ones `storedLabels` reads, such as those of a lower storage layer; the index records them when it is built or restored, and a carrier that holds one of them only in `indexedLabels` is listed and returned.

---

### LabelEdgeIndex

**Responsibility:** Per-graph inverted index from a label to the edges that may carry it, keyed by edge storage ID. The base graph owns the index. `PosetTrait` records label assignments. After a revert the base graph reindexes visible restored edges and edges incident to newly registered nodes if the index is built. Algorithm, invariants, and preconditions: `spec-poset-label-index.md`. Code: `poset/LabelEdgeIndex.kt`

**Constructor:** `LabelEdgeIndex<E : AbcEdge>()` — internal to the core module.

| Member | Behavior |
|--------|----------|
| `ensureBuilt(allEdges)` | Scans `allEdges()` once and records each edge under each label it carries; later calls return immediately |
| `recordCount` | The number of records taken so far; the latest record has this number |
| `record(label, edge)` | Places `edge` last among the candidates of `label` under `edge.storageId` with the next record number; an entry under the same storage ID is replaced |
| `candidates(label)` | Snapshot of the candidates of `label` (a superset of its carriers) |
| `candidatesSince(label, since)` | Snapshot of the candidates of `label` whose latest record is numbered above `since`, latest first; reads only those entries |
| `drop(label, edge)` | Removes the candidate under `edge.storageId`; only for an edge that no longer exists |

Not synchronized: every member is called inside the owning graph's `storage.criticalSection` (`PosetTrait`), so the index holds no lock of its own and never orders a lock against the storage lock.

---

### PosetTrait (label-filtered graph operations)

**Responsibility:** Optional trait providing label-filtered graph operations. Mixed in by concrete graph classes alongside `AbcMultipleGraph` or `AbcSimpleGraph`. Combines `IGraph` with a pluggable `IPoset`. Code: `poset/PosetTrait.kt`

**State / Fields:**

| Field | Type | Content |
|-------|------|---------|
| `poset` | `IPoset` | Pluggable poset module for Label hierarchy operations |
| `labelIndex` | `LabelEdgeIndex<E>` | Label carrier index of this graph instance |
| `storage` | `IStorage` | Its critical section guards Label assignments and direct carrier selection on thread-safe Storage |

**Label-filtered methods (default implementations):** All six assignments require [GraphWrite](design-graph.md#graphwrite) even for no change. `setParents` obtains its own context, and index restoration needs none. The labeled `addEdge` and `delEdge`, `getLabeledEdges`, `relabel`, `copyLabel` and `setLabels` run inside `storage.criticalSection`. Traversals from `getOutgoingEdges` through `getAncestors` filter lazily. Thread-safe Storage makes individual calls atomic. For consistent iteration, create and consume the sequence in one critical section and keep the Label hierarchy stable.

`visitLabeledEdgesSince(label, since, visit): Long` visits only the current carriers whose latest record is after the cursor, latest first, under one critical section. It shares the label index's candidate snapshot and storage verification with `copyLabel`, including the initial build when needed.

It visits a repeated record even when its labels are unchanged and returns the cursor after callbacks finish, including their new records.

A callback returns the label whose contribution it added, or null when it added none. The visitor adds that label when absent and records only its contribution, including metadata added under a label the carrier already held. Existing labels are not replayed. A caller can synchronize labeled content without accessing the index.

| Method | Behavior | Input | Output | Errors |
|--------|----------|-------|--------|--------|
| `addEdge(src, dst, tag, label)` | Creates or reuses edge, assigns label, records it in `labelIndex` | `src`, `dst`: NodeID; `tag`; `label` | `E` | `EntityNotExistException` if src/dst missing |
| `delEdge(src, dst, tag, label)` | Removes label; if the edge carried the label and none remain, deletes edge | `src`, `dst`: NodeID; `tag`; `label` | -- | -- |
| `getLabeledEdges(label)` | Edges carrying `label` directly (no covering), with [post-build query cost](spec-poset-label-index.md#complexity); materialized inside the critical section | `label` | `Sequence<E>` | -- |
| `relabel(from, to, cond)` | On every edge carrying `from` with `cond`, replaces `from` by `to`; `from == to` is a no-op | `from`; `to`; `cond` | -- | -- |
| `copyLabel(from, to, since, cond)` | Adds `to` beside `from` on every edge carrying `from` with `cond` that was recorded under `from` after record `since`; removes no label; `from == to` changes nothing. Returns the record count, the `since` of the caller's next copy of `from`; see [initial build and post-build copy costs](spec-poset-label-index.md#complexity) | `from`; `to`; `since`: Long (default 0, every carrier); `cond` | `Long` | -- |
| `setLabels(edge, labels)` | Replaces the edge's whole label set and records the edge under each new label; an empty set keeps the edge with no label | `edge`: E; `labels`: Set<Label> | -- | -- |
| `getOutgoingEdges(of, label, cond)` | Label-filtered outgoing edges | `of`; `label`; `cond` | `Sequence<E>` | -- |
| `getIncomingEdges(of, label, cond)` | Label-filtered incoming edges | `of`; `label`; `cond` | `Sequence<E>` | -- |
| `getChildren(of, label, cond)` | Nodes via label-filtered outgoing edges | `of`; `label`; `cond` | `Sequence<N>` | -- |
| `getParents(of, label, cond)` | Nodes via label-filtered incoming edges | `of`; `label`; `cond` | `Sequence<N>` | -- |
| `getDescendants(of, label, cond)` | BFS via label-filtered edges; never yields the start node | `of`; `label`; `cond` | `Sequence<N>` | -- |
| `getAncestors(of, label, cond)` | BFS via label-filtered edges; never yields the start node | `of`; `label`; `cond` | `Sequence<N>` | -- |

See `model.md` for the edge visibility rule and `spec-graph.md` for the filtering algorithm.

**Label merge (companion function):**

| Member | Behavior | Input | Output | Errors |
|--------|----------|-------|--------|--------|
| `PosetTrait.mergeLabels(base, changes)` | Applies the [label merge law](model.md#merge-laws); reads no storage and does not touch `labelIndex` | `base`: Set<Label>; `changes`: Collection<WriterChange<Set<Label>>> | `Set<Label>` | `MergeConflictException` under that law's conflict rule |

The `labels` property of an edge takes this law through `edgePropertyLaw("labels")` (`design-graph.md`), which accepts stored label lists and returns the merged property value.

---

## Exception / Error Types

| Exception | When raised |
|-----------|------------|
| `EntityNotExistException` | `addEdge` with missing src/dst node (from `IGraph`) |
| `MergeConflictException` | `PosetTrait.mergeLabels` with opposing changes to one label |

`delEdge(src, dst, tag, label)` on a non-existent edge is a no-op. Removing a label the edge does not carry — including from an unlabeled edge — is a no-op: only the labeled `delEdge` call that removes the edge's last carried label deletes the edge.

## Caller Examples

Use `ExampleNode` and `ExampleEdge` from the [Graph example](design-graph.md#caller-examples) and its imports, including `GraphWrite.Companion.atomic`. Import `Label`, `PosetDftImpl` and `PosetTrait` from `edu.jhu.cobra.commons.graph.poset`.

```kotlin
class LabeledGraph : AbcMultipleGraph<ExampleNode, ExampleEdge>(), PosetTrait<ExampleNode, ExampleEdge> {
    override val storage = NativeStorageImpl()
    override val graphId = "labeled"
    override val poset = PosetDftImpl(NativeStorageImpl())
    override fun newNodeObj() = ExampleNode()
    override fun newEdgeObj() = ExampleEdge()
}
val graph = LabeledGraph()
graph.addNode("a")
graph.addNode("b")
graph.poset.setParents(Label("child"), mapOf("context" to Label("parent")))
graph.storage.atomic { graph.addEdge("a", "b", "calls", Label("child")) }
check(graph.getOutgoingEdges("a", Label("parent")).single().dstNid == "b")
```

## Open Gaps

[Open questions](design-gaps-label.md).
