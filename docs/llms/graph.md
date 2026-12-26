# Graph & Base Classes

> Typed directed graph API with abstract base classes for multi-edge and simple-edge graphs.

## Quick Start

```kotlin
import edu.jhu.cobra.commons.graph.IGraph

fun connect(graph: IGraph<*, *>): String {
    graph.addNode("a")
    graph.addNode("b")
    return graph.addEdge("a", "b", "calls").id
}
```

## API

- Import `edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic`. Use `graph.storage.atomic { … }` for claims, deletion, typed insertion and promotion. Reads, `addNode` and three-argument `addEdge` require no context.

### `IGraph<N : AbcNode, E : AbcEdge>`

- **`val nodeIDs: Set<NodeID>`** -- All node IDs in the graph.
- **`addNode(withID: NodeID): N`** — Registers a Node under `StrVal(withID).core`. Raises `EntityAlreadyExistException` for a duplicate [identifier](#gotchas).
- Pass a Node or a [copy of its identity](entity.md#abcnode-abstract-class-extends-abcentity) from the same [Storage origin](storage.md#istorage-extends-flushable). `readNode`, `claimNode` and `claimTyped` reject another origin before checking the registered row, even for equal IDs and row numbers. This comparison reads no Storage row.
- **`claimNode(from: NodeIdentity): N`** — Registers an existing row and marks ownership without checking or setting the type. A foreign origin, wrong registered row or wrong stored ID raises `IllegalArgumentException`. A missing row on first claim raises `EntityNotExistException`.
- **`readNode(from: NodeIdentity): N`** — Reads without claiming the row. A foreign origin, wrong registered row, missing row or wrong stored ID raises `IllegalArgumentException`.
- **`resolveNodeId(storageId: Int): NodeID?`** — Returns a registered application identifier or null.
- **`getNode(whoseID: NodeID): N?`** -- Retrieve a node by ID. Returns `null` if absent.
- **`containNode(whoseID: NodeID): Boolean`** -- Check node existence.
- **`delNode(whoseID: NodeID): Unit`** -- Delete a node and all incident edges.
- **`getAllNodes(doSatisfy: (N) -> Boolean = { true }): Sequence<N>`** -- Snapshot sequence of nodes, optionally filtered.
- **`addEdge(src: NodeID, dst: NodeID, tag: String): E`** -- Create an edge. Raises `EntityNotExistException` if nodes missing, `EntityAlreadyExistException` if edge exists.
- **`getEdge(src: NodeID, dst: NodeID, tag: String): E?`** -- Retrieve an edge. Returns `null` if absent.
- **`containEdge(src: NodeID, dst: NodeID, tag: String): Boolean`** -- Check edge existence.
- **`delEdge(src: NodeID, dst: NodeID, tag: String): Unit`** -- Delete an edge.
- **`getAllEdges(doSatisfy: (E) -> Boolean = { true }): Sequence<E>`** -- Snapshot sequence of edges, optionally filtered.
- **`getIncomingEdges(of: NodeID): Sequence<E>`** -- All incoming edges to a node.
- **`getOutgoingEdges(of: NodeID): Sequence<E>`** -- All outgoing edges from a node.
- **`getIncomingEdges(of: NodeID, group: String): Sequence<E>`** -- Incoming visible edges in the requested Tag group.
- **`getOutgoingEdges(of: NodeID, group: String): Sequence<E>`** -- Outgoing visible edges in the requested Tag group.
- **`getIncomingEdges(of: NodeID, groups: Set<String>): Sequence<E>`** -- Incoming visible edges selected by any requested Tag group.
- **`getOutgoingEdges(of: NodeID, groups: Set<String>): Sequence<E>`** -- Outgoing visible edges selected by any requested Tag group.
- **`getChildren(of: NodeID, edgeCond: (E) -> Boolean = { true }): Sequence<N>`** -- Direct successors via outgoing edges.
- **`getParents(of: NodeID, edgeCond: (E) -> Boolean = { true }): Sequence<N>`** -- Direct predecessors via incoming edges.
- **`getDescendants(of: NodeID, edgeCond: (E) -> Boolean = { true }): Sequence<N>`** -- BFS transitive successors.
- **`getAncestors(of: NodeID, edgeCond: (E) -> Boolean = { true }): Sequence<N>`** -- BFS transitive predecessors.

### `AbcMultipleGraph<N, E>` (implements `IGraph` and `GraphMergeLaws`)

- **`getIncomingEdges(of: NodeID, group: String, limit: Int, matches: (E) -> Boolean = { true }): Sequence<E>`** — Returns up to `limit` visible incoming Edges accepted by the read-only predicate in Storage Tag group order. A negative limit raises `IllegalArgumentException`.
- **`getOutgoingEdges(of: NodeID, group: String, limit: Int, matches: (E) -> Boolean = { true }): Sequence<E>`** — Returns up to `limit` visible outgoing Edges accepted by the read-only predicate in Storage Tag group order. A negative limit raises `IllegalArgumentException`.
- **`findAncestor(of: NodeID, edgeCond: (E) -> Boolean = { true }, matches: (N) -> Boolean): N?`** — Returns the first matching ancestor in breadth-first order along incoming Edges accepted by `edgeCond`, or `null` if none. Both predicates must be read-only.
- **`findDescendant(of: NodeID, edgeCond: (E) -> Boolean = { true }, matches: (N) -> Boolean): N?`** — Returns the first matching descendant in breadth-first order along outgoing Edges accepted by `edgeCond`, or `null` if none. Both predicates must be read-only.

- **`claimTyped(from: NodeIdentity, type: T, typeProperty: TypeProperty<N, T>): N`** — Applies the checks and errors of `claimNode` first. Sets the type on first registration. A matching repeat returns the registered Node. A conflicting type raises `GraphStructureException` without writing. Use `graph.storage.atomic { graph.claimTyped(from, type, typeProperty) }`.
- On an unregistered ID, all three operations check existence once. If present, `readNode` reads the stored ID once. Both claims read it once for a copy and skip it for a bound Node. A successful first claim reads the owners once and writes only a missing mark. A first typed claim also reads the type once and writes it only on change.
- On a registered ID at the same row, `readNode` and `claimNode` read no row. `claimTyped` reads only the type, once. A registered ID at another row fails before any row read. See [identity checks](../design-graph.md#abcmultiplegraph).
- `edgeTagsOf(types, unset)` in the Graph package collects the enum names except the supplied default.
- **`AbcMultipleGraph(storage: IStorage, graphId: String, importedNodeOrder: List<Int>? = null)`** — The constructor restores the registry once and installs one listener on revertible Storage. The first lookup does no scan. The next cache access after a revert applies pending Edge notices under the lock. `AbcSimpleGraph` takes the same arguments.
- **`protected abstract fun newNodeObj(): N`** -- Factory for an unbound node instance.
- **`protected abstract fun newEdgeObj(): E`** -- Factory for an unbound edge instance.
- **`protected open fun isEdgeVisible(edge: E): Boolean`** -- Declare enumerated edge visibility here; do not hide edges in whole-adjacency overrides.

### Stored rows

- `IStorage.getNodeRowKind(id)` and `IStorage.getEdgeRowKind(id)` return `RowKind.GRAPH_NODE`, `GRAPH_EDGE` or `OTHER` for a Label or its parent link. An unrecognized row or mixed endpoints raise `IllegalStateException`.
- `IStorage.getNodeId(id)` reads the stored Node ID without a Graph registration. For a row without a text ID it raises `IllegalStateException`, while `IStorage.lookupNodeId(id)` returns null.
- `AbcMultipleGraph.RESERVED_NODE_PROPS` holds the property names for identity and ownership.

- **`IStorage.edgeRow(id: Int, layer: StorageLayer): Map<String, IValue>?`** — Reads an Edge row or returns `null` if the layer lacks it. A flat store has no frozen rows.
- **`IStorage.edgeProperty(id: Int, name: String, layer: StorageLayer): IValue?`** — Reads one property from the selected layer or returns `null` for absence.
- **`ContentStorage.nodeContents(id: Int): ContentMap`** — Reads the admitted properties of a Node.
- **`ContentStorage.edgeContents(id: Int): ContentMap`** — Reads the admitted properties of a visible Edge.
- **`ContentStorage.edgeContents(id: Int, layer: StorageLayer): ContentMap?`** — Reads the selected layer’s contents or returns `null` for an absent row.

### `GraphMergeLaws` (implemented by `AbcMultipleGraph`)

- Merge declarations accept prospective writer changes as `WriterChange(before, after)`; null denotes an absent property, and invoking a declaration writes no Storage.

- **`nodePropertyLaw(name: String): PropertyMergeLaw`** -- Node ID property immutable, owner set by union, other names `PropertyMergeLaw.EQUAL_OR_FAIL`.
- **`edgePropertyLaw(name: String): PropertyMergeLaw`** -- Labels by the label merge law (`model.md` Merge Laws), other names `EQUAL_OR_FAIL`.
- **`edgeUniqueKeys(edge: EdgeKey): Map<String, List<String>>`** -- Declared unique keys besides the triple; default none. Override to declare.
- **`coalesceEdges(additions: Collection<EdgeKey>, present: Collection<EdgeKey> = emptyList()): Set<EdgeKey>`** -- Coalesces by `(src, dst, tag)` and validates declared keys.
- **`PropertyMergeLaw.merge(base: IValue?, changes: Collection<PropertyChange>): IValue?`** -- Merged value or `MergeConflictException`; the result never depends on writer order.

### Merge functions

- **`rankedMergeLaw(rankOrDefault: (IValue?) -> R, order: Comparator<in R>): PropertyMergeLaw`** — Keeps the greatest present value among the base and the after-images, or `null` if all are absent. Equal ranks must identify equal present values.
- **`minimumCounts(keys: Collection<K>, sources: List<Map<K, Int>>, comparator: Comparator<in K>): Map<K, Int>`** — Returns the least recorded count per requested key in comparator order. Raises `NoSuchElementException` if no source holds a requested key.

### `AbcSimpleGraph<N, E>` (extends `AbcMultipleGraph`)

- **`addEdge(src: NodeID, dst: NodeID, tag: String): E`** -- Raises `EntityAlreadyExistException` if a visible edge from `src` to `dst` exists, regardless of tag.
- The labeled `addEdge` overload requires `PosetTrait`; the same one-visible-edge-per-direction constraint applies.
- **`edgeUniqueKeys(edge: EdgeKey): Map<String, List<String>>`** -- Declares the `(src, dst)` pair as a unique key, so `coalesceEdges` fails for two distinct edges on one pair.

### Node and position lookup

- **`internNode(key: NodeID, lookup: (NodeID) -> N?, validate: (N) -> Unit = {}, create: (NodeID) -> N): N`** — Validate a Node found by stable key or create one on a miss. See [Node interning](../design-node-interning.md).
- **`PartitionMembership<K : Any>(globalKey: K, initialKeys: Set<K>?)`** — `holds` accepts a looked-up Node or one with a reached or global key. Pass `null` for all partitions. See [partition membership](../design-partition-membership.md) and [ordering](../spec-partition-membership.md).
- **`orderedChildren(edges: Sequence<E>, ordinal: (E) -> Int, resolve: (E) -> N?, accept: (E) -> Boolean = { true }): List<N>`** — Resolve accepted Edges in stable ordinal order. [Ordered children](../design-ordered-children.md) omits unresolved children.
- **`orderedIndexedChildren(edges: Sequence<E>, ordinal: (E) -> Int, resolve: (E) -> N?, accept: (E) -> Boolean = { true }): List<Pair<Int, N>>`** — Retain the ordinal with each resolved child.
- **`QualifiedTags(separator: Char, width: Int, accepts: (String) -> Boolean)`** — Use `qualifierOf` for a [qualified tag](../design-qualified-keys.md). Supply a predicate that recognizes [valid suffixes](../spec-qualified-keys.md).
- **`PositionIndex<P, E, R>(outgoing: (NodeID) -> Sequence<E>, positionOf: (E) -> P, select: (P, List<E>) -> List<R>)`** — Call `at` for a [position](../design-position-index.md) and reuse the [selection](../spec-position-index.md) while the input stays fixed.
- **`keyedLookup(pointRead: ((K) -> E?)?, scan: () -> Sequence<E>, keyOf: (E) -> K): (K) -> E?`** — Supply a [point read](../design-algorithm-keyed-lookup.md) or pass `null` to index one scan.
- **`Sequence<E>.parallelTargets(targetOf: (E) -> T, labelsOf: (E) -> Iterable<L>, resolve: (T) -> V, position: (V) -> SourcePosition, tie: (V) -> String): List<ParallelTarget<V, L>>`** — Group labels per target and return [parallel targets](../design-algorithm-parallel-targets.md) in source position order.
- **`PositionedTagCodec(singlePrefix: String, pairPrefix: String)`** — Supply two nonempty prefixes, neither a prefix of the other, for [single and paired endpoints](../design-positioned-tag-codec.md).

### Typed Edges

- **`TypedEdgeKind<E : AbcEdge, T : IEntity.Type>(fromType: IEntity.Type, toType: IEntity.Type, edgeType: T, edgeTypeProperty: TypeProperty<E, T>, nodeTypeName: (AbcNode) -> String?)`** — Supply endpoint types, an Edge type and the properties used for [typed Edges](../design-typed-edges.md).
- **`requireNodeType(node: AbcNode, expected: IEntity.Type, typeNameOf: (AbcNode) -> String?): Unit`** — Raises `IllegalArgumentException` if the type name differs from `expected.name`.
- **`AbcMultipleGraph<N, E>.addTypedEdge(from: AbcNode, to: AbcNode, kind: TypedEdgeKind<E, T>, validate: () -> Unit = {}, record: (E) -> Unit = {}): E`** — Check both endpoints and validate the payload before adding or reusing the Edge and calling `record`.
- **`raiseProperty(entity: X, property: TypeProperty<X, C>, value: C, order: Comparator<in C>): Boolean`** — Write and return `true` only for a higher value.
- **`AbcMultipleGraph<N, E>.getTypedChildren(of: AbcNode, ofType: IEntity.Type, nodeTypeName: (AbcNode) -> String?, edgeType: T, edgeTypeProperty: TypeProperty<E, T>): Sequence<N>`** — List children in outgoing Edge order for the requested type.
- **`AbcMultipleGraph<N, E>.getSelectedTargets(of: AbcNode, ofType: IEntity.Type, nodeTypeName: (AbcNode) -> String?, label: Label, select: (NodeID, Label) -> Iterable<E>): Set<N>`** — Return distinct targets in selection order. A missing target raises `IllegalStateException`.
- **`AbcMultipleGraph<N, E>.getSelectedSources(of: AbcNode, ofType: IEntity.Type, nodeTypeName: (AbcNode) -> String?, edgeType: T, edgeTypeProperty: TypeProperty<E, T>, label: Label, select: (NodeID, Label) -> Iterable<E>): Sequence<N>`** — Return sources of incoming Edges of the requested type under the label selection.
- **`AbcMultipleGraph<N, E>.requireTypedEdge(edge: E, kind: TypedEdgeKind<E, T>): Unit`** — [Check an existing Edge](../design-typed-edge-check.md) without writing. A wrong type or missing endpoint raises `IllegalArgumentException`.

### Walks and checks

- **`SingleParentChain<S, K>(start: S, keyOf: (S) -> K, countsStart: Boolean = true, parents: (S) -> List<S>?)`** — Consume `states` once. Inspect `end` after exhaustion for a root, repeated key, fork or unavailable parent list.
- **`provesBackwardToGoal(start: P, isGoal: (P) -> Boolean, admit: (P) -> Boolean, predecessors: (P) -> List<P>?, spend: () -> Boolean): Boolean`** — Requires at least one goal. Fails on exhausted budget, denied admission or a missing predecessor list at a non-goal.
- **`reachesOrUnknown(start: N, neighbors: (N) -> Iterable<N>, isGoal: (N) -> Boolean, isIncomplete: (N) -> Boolean): Boolean?`** — Returns `true` for a positive-length path to a goal. A miss gives `null` after incomplete exploration and `false` otherwise.
- **`depthFirstSequence(start: Iterable<T>, children: (T) -> Sequence<T>, keyOf: (T) -> K): Sequence<T>`** — Visit parents before children in [depth-first order](../design-algorithm-depth-first-walk.md). Omit `keyOf` to allow [repeat visits](../spec-algorithm-depth-first-walk.md).
- **`CycleCutSearch<K, R : Any>(cut: R)`** — Call `visit` to expand a key. An [open key](../design-algorithm-cycle-cut-search.md) returns `cut` under the [reuse rules](../spec-algorithm-cycle-cut-search.md).
- **`postorderSequence(root: T, children: (T) -> Sequence<T>, keyOf: (T) -> K): Sequence<T>`** — Yield one item per key in [postorder](../design-algorithm-postorder-walk.md) after its [children](../spec-algorithm-postorder-walk.md).
- **`Sequence<E>.targetsAndOwners(endpoints: (E) -> K, targets: (E) -> Set<T>, owner: (E) -> O): Pair<Map<K, Set<T>>, Map<T, Set<O>>>`** — Return the last target set per endpoint key and distinct owners per target in first-encounter order.
- **`requireMinimumChildren(node: N, bound: (N) -> Pair<L, Int>?, children: (N, L) -> Sequence<*>, failure: (node: N, label: L, minimum: Int, found: Int) -> Throwable): Unit`** — Count children only when a bound exists. Throw the supplied failure if too few match.
- **`acquireAll(keys: List<K>, lookup: (K) -> V?, validate: (V) -> Unit, create: (K) -> V): List<V>`** — Validate existing values before creating missing ones.
- **`firstAncestorOr(start: K, parentOf: (K) -> K?, matches: (K) -> Boolean, otherwise: () -> K): K`** — Test the start before reading its parent. Call `otherwise` on a miss.

### Links, snapshots and loop records

- **`linkDistinct(sources: Iterable<T>, idOf: (T) -> K, skip: K, seen: MutableSet<K> = HashSet(), link: (T) -> Unit): Unit`** — [Link](../design-algorithm-distinct-links.md) the first source per key outside `seen` and `skip`.
- **`SnapshotLog<P : Any, L : Any, I : Any, V>(idOf: (V) -> I)`** — Use stable keys for [snapshots](../design-snapshot-log.md).
- **`record(point: P, label: L, values: List<V>): Unit`** — Record each distinct label and ordered key list once per point. Repeated keys within a list count.
- **`snapshots(point: P): List<Snapshot<L, I>>`** — Return snapshots in first-recorded order.
- **`LoopRecord<N>.references(node: (N) -> Int, label: (Label) -> Int?, source: (N) -> Int): List<Int>`** — List references in field order. See [Loop record operations](../design-loop-record-operations.md).
- **`List<LoopBinding<N>>.withBackEdges(arrivals: Iterable<Pair<N, BackEdgeValue<N>>>, isSelf: (LoopBinding<N>, BackEdgeValue<N>) -> Boolean): List<LoopBinding<N>>`** — Replace back edges with arrivals grouped by binding, excluding self references.

## Configuration

- Supply a unique `graphId: String`, an `IStorage` and the two entity factories in an `AbcMultipleGraph` subclass; construction is shown in [Graph design](../design-graph.md#caller-examples).
- Override `isEdgeVisible` to narrow full/grouped adjacency, all-edge reads and restored-edge resolution; read only fixed edge fields, introduce no side effect and never traverse adjacency. Whole-adjacency overrides do not declare visibility.
- Supply `poset: IPoset` when implementing `PosetTrait`. The base class owns the [label index](../design-label.md).

## Gotchas

- Different strings representing the same bytes identify one Node only with a `StrVal` that canonicalizes text. The [standalone build](../design-gaps-graph.md) pins commons-value 0.2.0, which preserves distinct input strings.
- Enumerated edges have both endpoints registered and pass `isEdgeVisible`; caller predicates see only those edges. Exact-tag CRUD retains complete-triple identity even for a hidden edge. Selected queries preserve full directional encounter order.
- `NodeID` is a `String` typealias. Callers provide node IDs; the graph manages internal `Int` storage IDs.
- `delNode` cascades to all incident edges. No orphan edges remain.
- `AbcSimpleGraph` enforces one visible edge per direction per node pair. The `tag` distinguishes the edge but the constraint is on `(src, dst)`.
- The labeled `addEdge` overload on `PosetTrait` adds the Label to an existing Edge or creates the Edge.
- When two Graph objects share the same Storage and `graphId`, adding a Node through one leaves the other’s registry unchanged. To read the new Node, construct a new object with the same Storage and `graphId`.
- Pass imported Storage IDs in `importedNodeOrder` to list owned Nodes in that order, followed by all remaining owned Nodes in Storage order. Each owned row costs one owner read and one ID read. An unowned row costs one owner read during the scan and one more if supplied in the list.
- `AbcMultipleGraph` member queries returning `Sequence` return a snapshot taken at the call. Later writes do not change which entities it yields. Label-filtered `PosetTrait` queries are lazy (see [Label API](label.md)).
- Import `edu.jhu.cobra.commons.graph.storage.readExactOutgoing`. If starting from a Node ID, resolve it with `getNode` first and stop on a miss. The [extension](../design-adjacency-reads.md#exactoutgoingread) accepts a resolved row directly.
- **`readExactOutgoing(projection: AdjacencyProjection, source: Int, kinds: () -> Set<IValue>, key: IValue, supplied: (Set<IValue>) -> Set<Int>? = { null }): ExactOutgoingRead?`** — Without a matching index, returns `null` for a caller scan and invokes neither callback. Otherwise it calls `kinds` once and `supplied` once with that result. Only a `null` answer uses the index. An empty set means no matches.
- Consume the result under the lookup lock, as in `graph.storage.atomic { graph.readExactOutgoing(projection, source, kinds, key)?.toList() }`. Each iteration reads one structure per selected Edge, skips unregistered destinations and preserves repeated registered destinations. Reading only `edgeIds` resolves none. Callback and Storage failures propagate unchanged.
- On thread-safe Storage, individual Graph and Label hierarchy operations are atomic. A lazy labeled traversal can span several operations. Keep each check and its action together as in `graph.storage.atomic { if (!graph.containNode(id)) graph.addNode(id) }`.
- Entities in a snapshot read storage live. On an entity that another thread has deleted, property access raises `EntityNotExistException`.
- Share a graph across threads only when its storage is thread-safe (`graph.storage.criticalSectionLock != null`); its Label hierarchy Storage must be thread-safe or externally synchronized. Concurrent-use constraints: [Storage Gotchas](storage.md#gotchas).
