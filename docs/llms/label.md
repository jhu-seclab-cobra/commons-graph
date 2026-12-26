# Label hierarchy

> Label hierarchy and label-selected edge queries.

## Quick Start

```kotlin
import edu.jhu.cobra.commons.graph.AbcEdge
import edu.jhu.cobra.commons.graph.poset.Label
import edu.jhu.cobra.commons.graph.poset.PosetTrait

fun directEdges(graph: PosetTrait<*, *>, label: Label): List<AbcEdge> =
    graph.getLabeledEdges(label).toList()
```

## API

- Call labeled `addEdge` and `delEdge`, `setLabels`, `visitLabeledEdgesSince`, `relabel` and `copyLabel` inside `graph.storage.atomic { … }`. Import `edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic`. `setParents` obtains its own context.

### `Label` (inline value class)

- **`Label(core: LabelID)`** — Creates a label from a `String` (`LabelID`). Equality for different spellings of the same bytes requires [canonical text conversion](graph.md#gotchas). The standalone commons-value 0.2.0 dependency keeps them distinct.
- **`Label(strVal: StrVal)`** -- Create from `StrVal`.
- **`val core: LabelID`** -- The underlying string identifier.
- **`Label.INFIMUM: Label`** -- Greatest lower bound. Below all labels in the Label hierarchy.
- **`Label.SUPREMUM: Label`** -- Least upper bound. Above all labels in the Label hierarchy.

### `IPoset` (interface)

- **`val allLabels: Set<Label>`** -- All registered labels, including `Label.INFIMUM` and `Label.SUPREMUM`.
- **`fun resolveLabelId(label: Label): Int?`** — Returns the stored ID without registering a label. Returns `null` for an unstored label, including either unstored bound.
- **`fun getParents(label: Label): Map<String, Label>`** -- Named parent labels.
- **`fun setParents(label: Label, parents: Map<String, Label>): Unit`** -- Replace all parents for a label.
- **`fun getAncestors(label: Label): Sequence<Label>`** -- All transitive ancestors through the parent hierarchy.
- **`fun compare(a: Label, b: Label): Int?`** -- Compare in hierarchy. Positive if `a > b`, negative if `a < b`, `0` if equal, `null` if incomparable.

### `PosetTrait<N, E>` (interface, extends `IGraph`)

- Labeled writes, direct-carrier queries and relabel/copy operations are atomic on thread-safe Storage; synchronize a full lazy iteration explicitly.

- **`fun addEdge(src: NodeID, dst: NodeID, tag: String, label: Label): E`** -- Creates or reuses an Edge and assigns the `Label`.
- **`fun delEdge(src: NodeID, dst: NodeID, tag: String, label: Label): Unit`** -- Remove label; delete edge if removing that label leaves no stored labels. An absent label is a no-op.
- **`fun getOutgoingEdges(of: NodeID, label: Label, cond: (E) -> Boolean = { true }): Sequence<E>`** -- Label-filtered outgoing edges.
- **`fun getIncomingEdges(of: NodeID, label: Label, cond: (E) -> Boolean = { true }): Sequence<E>`** -- Label-filtered incoming edges.
- **`fun getChildren(of: NodeID, label: Label, cond: (E) -> Boolean = { true }): Sequence<N>`** -- Nodes via label-filtered outgoing edges.
- **`fun getParents(of: NodeID, label: Label, cond: (E) -> Boolean = { true }): Sequence<N>`** -- Nodes via label-filtered incoming edges.
- **`fun getDescendants(of: NodeID, label: Label, cond: (E) -> Boolean = { true }): Sequence<N>`** -- BFS via label-filtered edges.
- **`fun getAncestors(of: NodeID, label: Label, cond: (E) -> Boolean = { true }): Sequence<N>`** -- BFS via label-filtered edges.
- **`fun getLabeledEdges(label: Label): Sequence<E>`** -- Edges that directly carry `label` (no Label hierarchy covering). Assignments must use the owning Graph’s label operations.
- **`fun relabel(from: Label, to: Label, cond: (E) -> Boolean = { true }): Unit`** -- On every edge carrying `from` that satisfies `cond`, replace `from` with `to`. No-op when `from == to`.
- **`fun copyLabel(from: Label, to: Label, since: Long = 0L, cond: (E) -> Boolean = { true }): Long`** -- Add `to` beside `from` on every edge carrying `from` that satisfies `cond` and was recorded under `from` after record `since`; no label is removed. Returns the record count: pass it as `since` to the next copy of `from` so that copy reads only the edges recorded under `from` in between. No-op when `from == to`.
- **`PosetTrait.mergeLabels(base: Set<Label>, changes: Collection<WriterChange<Set<Label>>>): Set<Label>`** -- Pure merge under the label merge law (`model.md` Merge Laws); `MergeConflictException` under that law's conflict rule.

- **`fun restoreLabelIndex(ids: Set<Int>, resolve: (Int) -> E?): Unit`** — Record externally assigned labels for the resolved edges. The base graph restores the index automatically on revert. When Storage has an interpretation view, one read scope covers both ID resolution and label reads.
- **`fun setLabels(edge: E, labels: Set<Label>): Unit`** — Replaces stored labels; an empty set keeps the Edge without a label.
- **`fun visitLabeledEdgesSince(label: Label, since: Long = 0L, visit: (E) -> Label?): Long`** — Visits current carriers recorded after the cursor. A non-null result adds the label if absent and records it even when present. Returns the final cursor.

### Stored labels

- **`labelsOf(properties: Map<String, IValue>): Set<Label>`** — Reads the labels stored under `LABELS_KEY`. A missing list gives an empty set.

### Edge Visibility Rules

- An edge is visitable under label `by` if at least one of its labels `l` satisfies `by == l` or `by > l` in the Label hierarchy.
- `Label.SUPREMUM` disables label filtering -- all edges pass.
- `Label.INFIMUM` is below all labels -- an edge carrying it is visible under every label; as a query label it matches only the edges carrying it.
- Edges with no labels are visible only when no label filter is applied.

### Label path index and lookups

- **`LabelPathIndex()`** — Call `add(entered, path)` to assign or move a label. `pathOf` returns its path or `null`. `enteredOf` gives the inverse in insertion order.
- **`IPoset.resolveLabelIdOrBound(label: Label): Int?`** — [Resolve a stored ID](../design-label-lookups.md). Only an unstored bound returns `null`. Other missing labels raise `IllegalStateException`.
- **`firstPresentUpTo(start: K, parent: (K) -> K?, stop: K, includeStart: Boolean = true, read: (K) -> R?): R?`** — Return the first non-null result through `stop`, optionally skipping the start.
- **`firstGroupInOrder(records: Iterable<T>, keyOf: (T) -> K, order: Iterable<K>): List<T>`** — Select the first nonempty group in the supplied key order.
- **`groupMembership(group: G, groupOf: (Label) -> G): (Label) -> Boolean`** — Reuse the group comparison for each label.
- **`partitionDescendants(items: Sequence<T>, start: L, labelOf: (T) -> L, partitionOf: (L) -> P, ancestors: (L) -> Sequence<L>): List<T>`** — Keep strict descendants of `start` in its partition.
- **`onlyRivalLabels(keys: List<K>, classify: (K, Label) -> Boolean?): (Collection<Label>) -> Boolean`** — Accept a collection if some key gives at least one `false` and no `true` among its classifications.

### Counted label history

- **`LabelCollapseLog`** — Implement `parent`, `count` and `link` to read the collapse parent, count and recorded links.
- **`LabelOwnEntry(first: Int, latest: Int?)`** — Pass the first collapse count and the latest own write count, or `null` for promotion by removal alone.
- **`LabelOriginReads<O, out W>`** — Implement `labelOf`, `writerOf` and `atLabel` to move an origin while retaining its writer.
- **`LabelHistory<O>(own: Map<Label, LabelOwnEntry> = emptyMap(), cuts: Set<Label> = emptySet(), origins: Map<O, Int> = emptyMap())`** — Supply own entries, cuts and origin counts to read visible labels or update the history.
- **`LabelEntriesCodec<O>(prefix: String, cut: String, diagnostic: String)`** — Encode and read a history on one Edge row.
- **`CollapseLogCodec(header: String, link: String, arrival: String, diagnostic: String)`** — Store and recover the collapse log as metadata.
- **`ImpliedEdgeLabels<O>(storage: ContentStorage, codec: LabelEntriesCodec<O>, log: LabelCollapseLog, implies: (tag: String) -> Boolean)`** — Use history and the collapse log for accepted tags. Leave other Edges to `PosetTrait`.

### Adoption and collapse

- **`LabelHistory<O>.adoptFrozen(active: LabelHistory<O>, log: LabelCollapseLog, label: Label, parent: Label, count: Int, write: (LabelHistory<O>) -> Unit, originChains: () -> List<Pair<O, Pair<Label, Int>>>, writerOf: (O) -> W, record: (W) -> Boolean): Boolean`** — Publish a missing own parent and record distinct matching writers. Returns whether either changed the row.
- **`carriersSince(since: Long, visitSince: (Long, (E) -> Label?) -> Long, eligible: (E) -> Boolean): Pair<List<E>, Long>`** — Return eligible carriers and the next cursor.
- **`earlierArrivals(label: Label, count: Int, upTo: Int, arrival: (Label, Int, Int) -> Pair<Label, Int>?, visit: (Label, (E) -> Label?) -> Unit, eligible: (E) -> Boolean): Set<E>`** — Return an ordered set. A missing prefix entry raises `IllegalStateException`.
- **`CollapseViews<R, K, I : Any, O, W>(log: LabelCollapseLog, root: Label, idOf: (R) -> K, entriesOf: (R) -> LabelHistory<O>, indexOf: (R) -> I, undone: (I) -> Long, storedOrigins: (R) -> Map<O, Int>, visibleOrigins: (LabelHistory<O>, LabelCollapseLog) -> Set<O>, frontWriters: (LabelHistory<O>, LabelCollapseLog) -> MutableMap<Label, MutableSet<W>>, writersAt: (I, Label, Int) -> Set<W>, contains: (I, Label, W) -> Boolean, origin: (Label, W) -> O, appendLink: (Label, Label, Label) -> Unit)`** — Use one instance per run. `takeArrivals` consumes links, `append` reports gains and `heal` publishes cut repairs.
- **`LabelCollapseLog.resolveVisibleOrigins(stored: CountedHistory<O>, labels: () -> Set<Label>, entries: () -> LabelHistory<O>, visibleOrigins: (LabelHistory<O>, LabelCollapseLog) -> Set<O>, build: (Map<O, Int>) -> CountedHistory<O>): CountedHistory<O>`** — Keep the original history until a supplied label collapses.

## Configuration

- Construct `Label(core: String)` with the required identifier.
- Construct `PosetDftImpl(storage: IStorage)` with separate Storage for the Label hierarchy.
- Supply `poset` on a Graph implementing `PosetTrait`. The base graph provides `labelIndex`.

## Gotchas

- Never assign `Label.SUPREMUM` to edges. It is a structural bound for the Label hierarchy.
- `setParents` replaces all parents. Merge with existing parents if appending: `poset.setParents(label, poset.getParents(label) + mapOf("new" to parentLabel))`.
- `compare` returns `null` for incomparable labels. Always handle the `null` case.
- Use the owning Graph’s `addEdge`, `delEdge`, `relabel`, `copyLabel`, `visitLabeledEdgesSince` or `setLabels` for label assignments. Generic property writes, direct Storage writes and writes through another Graph bypass the owning index.
- Never reuse a graph instance after `storage.clear()`: storage IDs restart and the index is not reset.
- Label-filtered `getOutgoingEdges`, `getIncomingEdges`, `getChildren`, `getParents`, `getDescendants`, and `getAncestors` are lazy. The underlying storage calls are individually atomic on thread-safe storage; label filtering and the whole iteration are not one atomic operation. Collect a list before modifying the graph mid-iteration. While other threads write, collect it inside the critical section: `graph.storage.criticalSection { graph.getDescendants(id, label).toList() }`. Keep the Label hierarchy unchanged during traversal, or synchronize its writers with the same enclosing critical section.
