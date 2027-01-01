# Graph Design

## Design Overview

- **Classes**: `IGraph`, `AbcMultipleGraph`, `AbcSimpleGraph`, `GraphMergeLaws`, `PropertyMergeLaw`, `WriterChange`, `EdgeKey`
- **Relationships**: `AbcMultipleGraph` implements `IGraph` and `GraphMergeLaws`; `AbcSimpleGraph` extends `AbcMultipleGraph`
- **Abstract**: `IGraph` (implemented by `AbcMultipleGraph`); `AbcMultipleGraph` (extended by `AbcSimpleGraph`)
- **Exceptions**: `EntityAlreadyExistException` raised on duplicate node/edge add; `EntityNotExistException` raised on edge add with missing src/dst; `MergeConflictException` raised by a merge law; all extend `GraphException`
- **Dependency roles**: Data holders: `NodeID`. Orchestrator: `AbcMultipleGraph` (coordinates entity factories and graph storage). Helpers: `IStorage` (supplied at construction); `GraphEntityCache` (internal — NodeID↔Int index and soft-referenced entity wrappers). Code: `GraphEntityCache.kt`, `IdentityText.kt`

The Graph coordinates calls to `IStorage` for [property access](design-entity.md#design-overview) and [backend operations](design-storage.md#design-overview).

`AbcMultipleGraph` maintains bidirectional `NodeID`-to-`Int` mapping, delegating to `IStorage` via auto-generated `Int` IDs. See `spec-graph.md` for edge lookup and traversal algorithms.

A node ID is its canonical text, the `core` of `StrVal(id)` (commons-value `StrVal`): two texts that stand for the same bytes, such as `"é"` and `"\uDCC3\uDCA9"`, are one node ID. `addNode`, `claimNode` and `readNode` register, store and bind the canonical text, so `AbcNode.id`, `nodeIDs` and the stored node ID property hold the same text. A lookup by another text of the same bytes finds the node: `GraphEntityCache` looks up the given text and, only when that misses, its canonical text, so a lookup that hits costs no canonical scan. Canonical text keeps an unpaired surrogate outside U+DC80..U+DCFF as itself, so an ID holding one, such as `"n\uD800"`, is distinct from every other ID.

## Class / Type Specifications
### GraphWrite
Public `GraphWrite<G : Any>` has a private constructor. `GraphWrite.atomic(graph, action)` supplies a graph member and `IStorage.atomic(action)` supplies a Storage caller with a fresh context inside `criticalSection`, including on reentry and when there is no lock. Each returns the callback result and expires only its own context in `finally`. Earlier writes survive failure.
`checkWrite()` throws `IllegalStateException` outside the callback or on another thread. Passing an expected Storage also checks identity. Generic operations require `GraphWrite<*>` and check lifetime and thread before locking or returning early. A live context from another Storage suffices and does not lock the target for the caller. Code: `GraphWrite.kt`
### IGraph
Public `NodeIdentity` in the core module exposes `id: NodeID`, logical row `storageId: Int` and `origin: StorageOrigin`. A copy takes all three from the same Node. `ReadableNode` adds the type and read-only property queries (`get`, `contains`, `asMap`). [AbcNode](design-entity.md#abcnode) binds all three fields without exposing a writer through either interface. Code: `IGraph.kt`

**Responsibility:** Domain-facing contract defining node/edge CRUD and structural traversal. Edges are identified by their `(src: NodeID, dst: NodeID, tag: String)` triple.

**State / Fields:** `nodeIDs: Set<NodeID>` holds the registered IDs.

**Methods:**

```kotlin
interface IGraph<N : AbcNode, E : AbcEdge> {
    val nodeIDs: Set<NodeID>
    fun addNode(withID: NodeID): N
    context(scope: GraphWrite<*>) fun claimNode(from: NodeIdentity): N
    fun getNode(whoseID: NodeID): N?
    fun readNode(from: NodeIdentity): N
    fun resolveNodeId(storageId: Int): NodeID?
    fun containNode(whoseID: NodeID): Boolean
    context(scope: GraphWrite<*>) fun delNode(whoseID: NodeID)
    fun getAllNodes(doSatisfy: (N) -> Boolean = { true }): Sequence<N>
    fun addEdge(src: NodeID, dst: NodeID, tag: String): E
    fun getEdge(src: NodeID, dst: NodeID, tag: String): E?
    fun containEdge(src: NodeID, dst: NodeID, tag: String): Boolean
    context(scope: GraphWrite<*>) fun delEdge(src: NodeID, dst: NodeID, tag: String)
    fun getAllEdges(doSatisfy: (E) -> Boolean = { true }): Sequence<E>
    fun getIncomingEdges(of: NodeID): Sequence<E>
    fun getIncomingEdges(of: NodeID, group: String): Sequence<E>
    fun getOutgoingEdges(of: NodeID, group: String): Sequence<E>
    fun getIncomingEdges(of: NodeID, groups: Set<String>): Sequence<E>
    fun getOutgoingEdges(of: NodeID, groups: Set<String>): Sequence<E>
    fun getOutgoingEdges(of: NodeID): Sequence<E>
    fun getChildren(of: NodeID, edgeCond: (E) -> Boolean = { true }): Sequence<N>
    fun getParents(of: NodeID, edgeCond: (E) -> Boolean = { true }): Sequence<N>
    fun getDescendants(of: NodeID, edgeCond: (E) -> Boolean = { true }): Sequence<N>
    fun getAncestors(of: NodeID, edgeCond: (E) -> Boolean = { true }): Sequence<N>
}
```

| Method | Behavior | Input | Output | Errors |
|--------|----------|-------|--------|--------|
| `addNode` | Creates a new storage row marked as owned by this graph and registers the node in this graph under the canonical text of `withID` | `withID`: NodeID | `N` | `EntityAlreadyExistException` if exists |
| `claimNode` | Returns the registered Node or registers the existing row and marks this Graph as an owner. Leaves the type alone. | `from: NodeIdentity` | `N` | `IllegalArgumentException` for a foreign origin, wrong registered row or wrong stored ID. `EntityNotExistException` names the requested row if missing on first claim. |
| `getNode` | Retrieves a node by ID | `whoseID`: NodeID | `N?` | -- |
| `readNode` | Returns the registered Node or binds a wrapper to the existing row without registration or owner writes. | `from: NodeIdentity` | `N` | `IllegalArgumentException` for a foreign origin, wrong registered row, missing row or wrong stored ID |
| `resolveNodeId` | Reads the existing row-to-node entry in this graph's registry; no content read, allocation, scan or second mapping | logical row | `NodeID?`, null for a row this graph has not registered | -- |
| `containNode` | True exactly when this Graph has registered the ID | `whoseID: NodeID` | `Boolean` | -- |
| `delNode` | Removes all associated edges then the node | `whoseID`: NodeID | -- | -- |
| `addEdge` | Creates an Edge between registered Nodes | `src`, `dst`: NodeID, `tag`: String | `E` | `EntityNotExistException` for a missing endpoint, `EntityAlreadyExistException` for an existing triple or, in `AbcSimpleGraph`, a visible Edge on the directed pair |
| `getEdge` | Retrieves an edge by `(src, dst, tag)` | `src`, `dst`: NodeID; `tag` | `E?` | -- |
| `containEdge` | Checks if edge exists | `src`, `dst`: NodeID; `tag` | `Boolean` | -- |
| `delEdge` | Removes edge from storage | `src`, `dst`: NodeID; `tag` | -- | -- |
| `getAllNodes` / `getAllEdges` | Returns filtered sequence of entities | predicate | `Sequence<N>` / `Sequence<E>` | -- |
| `getChildren` / `getParents` | Adjacent nodes via outgoing/incoming edges | `of`: NodeID; `edgeCond` | `Sequence<N>` | -- |
| `getOutgoingEdges` / `getIncomingEdges` | Edges from/to a node | `of`: NodeID | `Sequence<E>` | -- |
| `getIncomingEdges` / `getOutgoingEdges` with `group` or `groups` | Select visible Edges in the given Tag group or any group in the set, in full directional order. An unregistered Node or empty selection yields no Edges. | `of: NodeID`, `group: String` or `groups: Set<String>` | `Sequence<E>` | -- |
| `getDescendants` / `getAncestors` | BFS traversal of all reachable nodes (typed edge queries: [spec-graph.md](spec-graph.md#bfs-traversal-descendants--ancestors)) | `of`: NodeID; `edgeCond` | `Sequence<N>` | -- |
### AbcMultipleGraph

**Responsibility:** Canonical `IGraph` implementation. Maintains bidirectional `NodeID`-to-`Int` mapping, delegating to `IStorage` via auto-generated `Int` IDs. Allows multiple parallel edges between the same `(src, dst)` pair. Label-filtered operations provided by `PosetTrait` when mixed in by concrete graph classes. Code: `AbcMultipleGraph.kt`, `EdgeTags.kt`, `NodeOwners.kt`, `RowKind.kt`

**State / Fields:**

```
AbcMultipleGraph
+-- storage: IStorage                       <- main graph storage
+-- graphId: String                         <- graph identifier for ownership tracking
+-- newNodeObj(): N                         <- subclass entity factory (protected abstract)
+-- newEdgeObj(): E                         <- subclass entity factory (protected abstract)
+-- isEdgeVisible(edge: E): Boolean         <- per-edge enumeration declaration (protected open)
+-- cache: GraphEntityCache<N, E>           <- NodeID↔Int index + entity wrappers (private, created at construction)
```

**Shared Storage.** Multiple graph instances may share a single `IStorage`. See `model.md` for shared-storage semantics and ownership invariants.

**Identity checks.** Inside `withCache`, `registeredNode` first requires `from.origin === storage.origin` for every identity, before looking up the ID. A foreign [Storage origin](design-storage.md#storageorigin) or a registered ID at another row fails without row reads or writes. An unregistered `readNode` tests existence once and reads the stored ID once if present. A first claim tests existence once, then reads the stored ID once for a bare identity only. A successful first claim reads the owner set once and writes it only if the owner is absent. For a registered ID at the same row, `readNode` and `claimNode` need no row access.

**Typed claims.** Public `claimTyped(from: NodeIdentity, type: T, typeProperty: TypeProperty<N, T>): N` takes the same write context as `claimNode` and applies its identity checks and errors first. In the same critical section a first claim sets the [type](design-edge-type-property.md#typeproperty) with one read and at most one write. A repeat reads the type once, returning the registered Node if it matches or raising `GraphStructureException` without writing if it differs.

Node/edge CRUD and structural queries run inside `storage.criticalSection` (`design-storage.md`), so each is atomic against other callers sharing a thread-safe storage. Structural member queries materialize their sequences inside the critical section. The [exact outgoing extension](design-adjacency-reads.md#exactoutgoingread) selects Edge IDs at the call and resolves destinations during iteration. Pure merge-law declarations read no storage and require no storage lock.

**Bounded group reads.** Public `AbcMultipleGraph.getIncomingEdges(of: NodeID, group: String, limit: Int, matches: (E) -> Boolean = { true }): Sequence<E>` and `getOutgoingEdges` with the same parameters return the first `limit` visible Edges satisfying the read-only predicate of the Storage Tag group. An unregistered Node or zero limit gives an empty sequence. A negative limit raises `IllegalArgumentException`. Both finish selection inside the critical section. They use the [directional index](design-storage-access.md#istorage) and the same endpoint and visibility checks as full reads. Callers that translate a group name must supply the Storage group.

Public `AbcMultipleGraph.findAncestor(of: NodeID, edgeCond: (E) -> Boolean = { true }, matches: (N) -> Boolean): N?` and `findDescendant` with the same parameters return the first matching Node in [traversal order](spec-graph.md#bfs-traversal-descendants--ancestors), or null for an absent start or no match. Predicates run under the same guard and must leave the graph unchanged. For example, after adding the example Edge, `graph.findAncestor("b") { it.id == "a" }` returns Node `a`.

**Revert coherence.** The constructor takes `storage: IStorage`, `graphId: String` and `importedNodeOrder: List<Int>? = null`. In one Storage critical section it creates the cache, restores its registry once and registers one listener on `IRevertibleStorage`. Restoration uses the constructor arguments and invokes no subclass factory. With an imported order, each listed row incurs one owner read and each owned row one ID read. The Storage scan skips registered rows, so it reads the owner again for each listed unowned row and reads no ID for that row. The first lookup does no further scan.

The listener evicts removed Nodes and Edge wrappers and reconciles restored Nodes with the registry using the construction test (owner mark and text ID). A restored Node that stays registered forgets its [kept type](design-entity.md#abcnode). The listener records restored Edge IDs and the IDs of Edges incident to newly registered Nodes in one pending set per cache. It calls no overridable Graph method, so a revert during subclass construction cannot read uninitialized fields.

The next access to the Graph's cache or [label index](design-label.md#labeledgeindex) takes the pending set inside the same Storage critical section. The base class detaches the set before resolving Edges so reentry cannot deliver it twice. It drops IDs deleted since the notice. For a hidden Edge the interpretation view looks up the surviving held image by ID and makes it readable only during repair. If any IDs remain, the base class restores the index if built, then calls `onRestoredEdges(ids)` once with those IDs. An unused Graph receives no callback. The default does nothing. A subclass can use `edgeByStorageId` to resolve an Edge only when both endpoints are registered and the Edge passes its visibility declaration.
The cache keeps the endpoint storage IDs with each cached wrapper, so `edgeByStorageId` reads the edge structure from storage only for an edge without a cached wrapper; an edge ID keeps its endpoints and names no other edge until a clear, and the listener and the delete operations evict the wrapper of an edge that leaves. The clear of an `IRevertibleStorage` sends a notice that evicts every removed edge; the clear of another storage sends none. One restored-edge read scope covers both ID resolution and label reads on an interpretation view.

**Edge isolation.** `edgeTagsOf(types, unset)` returns the names of the supplied enum entries except `unset`. A Graph whose Edge types use those tags can test membership in `isEdgeVisible`.

Full incoming/outgoing adjacency, their single/fixed-set group overloads, `getAllEdges` and restored-edge resolution apply the protected `isEdgeVisible(edge: E): Boolean` declaration after checking both endpoints in this graph's registry, inside the existing storage critical section. The default accepts every edge. The declaration is side-effect-free, reads only the edge's fixed fields and must not traverse adjacency; it introduces no index or write. Filtering retains the selected storage encounter order, and a caller predicate is applied only to visible edges. Exact-tag CRUD retains structural triple identity; label queries further filter the visible adjacency.

A subclass narrows enumerated edge visibility only by overriding `isEdgeVisible`; overriding whole adjacency or `getAllEdges` is not a supported way to hide edges. A selected-query override may route compatible tag groups, but delegates visibility to the base declaration. The same declaration decides whether an indexed pair candidate prevents a simple-graph insertion. See `model.md` for edge isolation and `spec-graph.md` for the pair check.

**Stored rows and ownership.** The Graph package provides two `IStorage` extensions because node and edge IDs occupy separate spaces. `getNodeRowKind(id)` returns `RowKind.GRAPH_NODE` for a text node ID, including a Node with a label property, and `OTHER` for a Label row. `getEdgeRowKind(id)` returns `GRAPH_EDGE` between graph nodes and `OTHER` between labels. An unrecognized node row or an edge joining the two kinds raises `IllegalStateException`. A missing row raises `EntityNotExistException`.

`lookupNodeId(id)` returns the stored text ID or null when the row has no text ID. `getNodeId(id)` requires that ID and raises `IllegalStateException` otherwise. Neither read requires registration in a particular Graph. Callers filtering stored properties use `AbcMultipleGraph.RESERVED_NODE_PROPS` to exclude identity and ownership.

`addNode` writes the `__owners__` property, the set holding this graph's ID, in the same storage call that creates the row. `claimNode` adds this graph's ID to the row's owner set when it is absent. Construction restores rows marked with this Graph's ID. A row with no owner set belongs to no graph. `AbcSimpleGraph` forwards the optional imported Storage IDs to the base constructor. It registers owned rows in that order, then the remaining owned rows in Storage order. The internal `NodeOwners` reuses one immutable `StrVal` per graph for reads and writes. When the owner is absent it copies the existing members directly into one new `SetVal` before appending the owner. Each row owns its mutable set. Its `LAW` merges the owner sets of several writers with `memberMergeLaw` without removals, and a created key with no owner stays present as the empty set. `nodeOwnersKey` is the schema key of the same property; it decodes to `OwnerNames`, an unmodifiable copy of the graph IDs in stored order, and raises `IllegalArgumentException` for a value that is no set of texts.
### AbcSimpleGraph

**Responsibility:** Graph variant enforcing at most one visible edge per directed `(src, dst)` pair. Extends `AbcMultipleGraph`. Node CRUD and traversal operations are inherited; label operations require `PosetTrait`. Code: `AbcSimpleGraph.kt`

**Overridden Methods:**

| Method | Behavior | Input | Output | Errors |
|--------|----------|-------|--------|--------|
| `addEdge(src, dst, tag)` | Rejects if a visible edge from `src` to `dst` already exists, then delegates to super; check and insert run in one critical section | `src`, `dst`: NodeID; `tag`: String | `E` | [Insertion errors](#igraph) |
| `edgeUniqueKeys(edge)` | Declares the `(src, dst)` pair as a unique key, so `coalesceEdges` rejects two distinct edges on one pair (`model.md` Merge Laws) | `edge`: EdgeKey | `Map<String, List<String>>` | -- |
### GraphMergeLaws

**Responsibility:** The pure merge laws a graph declares for the prospective changes of several writers; `AbcMultipleGraph` implements it. The laws and their rules: `model.md` Merge Laws; the steps: `spec-graph-merge.md`. Every member reads no storage, registers nothing and hooks no graph or storage write; it runs only when a caller invokes it. Code: `GraphMergeLaws.kt`

| Member | Behavior | Input | Output | Errors |
|--------|----------|-------|--------|--------|
| `nodePropertyLaw(name)` | Node ID property: `PropertyMergeLaw.IMMUTABLE`; owner set: union; any other name: `PropertyMergeLaw.EQUAL_OR_FAIL` | `name` | `PropertyMergeLaw` | -- |
| `edgePropertyLaw(name)` | The labels property: the label law of `PosetTrait.mergeLabels` over stored lists; any other name: `EQUAL_OR_FAIL` | `name` | `PropertyMergeLaw` | -- |
| `edgeUniqueKeys(edge)` | Declared unique keys of `edge` besides its triple, name to key components; default none. A variant overrides it | `edge`: EdgeKey | `Map<String, List<String>>` | -- |
| `coalesceEdges(additions, present)` | Coalesces additions by triple, then checks every declared key of the coalesced edges against each other and against `present` | `additions`, `present`: Collection<EdgeKey> | `Set<EdgeKey>` | `MergeConflictException` |

A variant declares its own property law by overriding `nodePropertyLaw` or `edgePropertyLaw` and delegating other names to `super`.
### PropertyMergeLaw and WriterChange

- `WriterChange<T>(before, after)` is one writer's change; `PropertyChange` is `WriterChange<IValue?>`, where null is an absent key.
- `PropertyMergeLaw.merge(base, changes): IValue?` is the pure law of one property. The companion holds `EQUAL_OR_FAIL`, the default, and `IMMUTABLE`. A declared law must not depend on the order of `changes`.
- `MergeConflictException(detail)` extends `GraphException`; a conflict fails the whole set, so the caller applies none of it. Code: `PropertyMerge.kt`
### EdgeKey

`EdgeKey(src, dst, tag)` is the graph-level identity of an edge; `AbcEdge.key` returns it for a bound edge. `NodeOwners` holds the owner law (`NodeOwners.LAW`) beside the owner marks it reads and writes.

## Exception / Error Types

| Exception | When raised |
|-----------|------------|
| `EntityAlreadyExistException` | Duplicate Node ID or Edge triple, or a visible Edge already on the directed pair in `AbcSimpleGraph` |
| `EntityNotExistException` | Adding an edge whose src/dst node is missing; claiming a node whose storage row is absent |
| `GraphStructureException` | An inconsistent Graph, including a claim under a different type. This `IllegalStateException` carries the graph ID, optional Node ID and diagnostic. |
| `MergeConflictException` | A merge law meets opposing changes, or `coalesceEdges` meets two edges sharing a declared unique key |

Deletion of a non-existent entity is a no-op at the graph level.

## Caller Examples

A subclass that owns tag `a` declares `override fun isEdgeVisible(edge: Edge): Boolean = edge.eTag == "a"` alongside its existing factories. On shared registered endpoints, an existing tag `b` edge is absent from its full, grouped and all-edge enumerations. A simple graph using that declaration may add the first tag `a` edge to those endpoints; another visible edge on the pair is rejected. A direct exact-tag operation still addresses the explicitly named structural triple.

```kotlin
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.AbcEdge
import edu.jhu.cobra.commons.graph.AbcMultipleGraph
import edu.jhu.cobra.commons.graph.AbcNode
import edu.jhu.cobra.commons.graph.storage.NativeStorageImpl

class ExampleNode : AbcNode() {
    enum class Kind : AbcNode.Type { DEFAULT }
    override val type = Kind.DEFAULT
}
class ExampleEdge : AbcEdge() {
    enum class Kind : AbcEdge.Type { DEFAULT }
    override val type = Kind.DEFAULT
}
class ExampleGraph : AbcMultipleGraph<ExampleNode, ExampleEdge>(NativeStorageImpl(), "example") {
    override fun newNodeObj() = ExampleNode()
    override fun newEdgeObj() = ExampleEdge()
    override fun isEdgeVisible(edge: ExampleEdge) = edge.eTag == "calls"
}
val graph = ExampleGraph()
listOf("a", "b").forEach(graph::addNode)
check(graph.addEdge("a", "b", "calls").dstNid == "b")
check(graph.getIncomingEdges("b", "calls", limit = 1).single().srcNid == "a")
check(graph.getOutgoingEdges("a", "calls", limit = 1).single().dstNid == "b")
graph.storage.atomic { graph.delEdge("a", "b", "calls") }
check(graph.readNode(graph.addNode("c")).origin === graph.storage.origin)
```

## Open Gaps

- [Other open questions](design-gaps-graph.md).
