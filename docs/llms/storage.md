# Storage Backends

> Pluggable graph storage with auto-generated Int IDs, property management, and adjacency queries.

## Quick Start

```kotlin
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.storage.NativeStorageImpl
import edu.jhu.cobra.commons.value.IntVal
import edu.jhu.cobra.commons.value.strVal

val storage = NativeStorageImpl()
val nodeA = storage.addNode(mapOf("name" to "foo".strVal))
val nodeB = storage.addNode()
val edgeId = storage.addEdge(nodeA, nodeB, "calls")
storage.atomic { storage.setEdgeProperties(edgeId, mapOf("weight" to IntVal(5))) }
```

## API

- Use `storage.atomic { … }` for property updates, deletion, `clearActiveLayer` and `GraphWriter.write`. The context expires on return or failure. It cannot be used on another thread. Earlier writes survive failure.

### `IStorage` (extends `Flushable`)

- **`val origin: StorageOrigin`** — Identifies logical rows by reference without granting access. `StorageAccess` and row-preserving decorators forward the underlying origin, even when they replace `registered`. Each `InterpretationStorage` has a separate origin.
- **`StorageOrigin.create(): StorageOrigin`** — To implement Storage in another module, call this once for each independent set of logical rows. Keep the result for the lifetime of the instance. Node objects over this Storage read their type from it every time; over the Storages of this module they keep the type they read.

**Node Operations**

- **`val nodeIDs: Set<Int>`** -- All node IDs.
- **`containsNode(id: Int): Boolean`** -- Check node existence.
- **`addNode(properties: Map<String, IValue> = emptyMap()): Int`** -- Create node, return auto-generated ID.
- **`getNodeProperties(id: Int): Map<String, IValue>`** -- All properties. Raises `EntityNotExistException` if absent.
- **`getNodeProperty(id: Int, name: String): IValue?`** -- Single property. Returns `null` if property absent.
- **`setNodeProperties(id: Int, properties: Map<String, IValue?>): Unit`** -- Update properties. `null` values delete the property.
- **`deleteNode(id: Int): Unit`** -- Delete node and all incident edges.

**Edge Operations**

- **`val edgeIDs: Set<Int>`** -- All edge IDs.
- **`containsEdge(id: Int): Boolean`** -- Check edge existence.
- **`addEdge(src: Int, dst: Int, tag: String, properties: Map<String, IValue> = emptyMap()): Int`** -- Create edge, return auto-generated ID. Raises `EntityNotExistException` if endpoints missing.
- **`getEdgeStructure(id: Int): EdgeStructure`** -- Returns `EdgeStructure(src: Int, dst: Int, tag: String)`.
- **`getEdgeProperties(id: Int): Map<String, IValue>`** -- All properties.
- **`getEdgeProperty(id: Int, name: String): IValue?`** -- Single property.
- **`setEdgeProperties(id: Int, properties: Map<String, IValue?>): Unit`** -- Update properties. `null` values delete.
- **`deleteEdge(id: Int): Unit`** -- Delete an edge.

**Adjacency**

- **`getIncomingEdges(id: Int): Set<Int>`** -- Incoming edge IDs to a node.
- **`getOutgoingEdges(id: Int): Set<Int>`** -- Outgoing edge IDs from a node.
- **`val tagGroup: (String) -> String`** -- Constructor-fixed pure mapping of a complete immutable tag to its Tag group; default identity.
- **`getIncomingEdges(id: Int, group: String): Set<Int>`** -- Copies selected IDs in full directional encounter order; raises `EntityNotExistException` for a missing node.
- **`getOutgoingEdges(id: Int, group: String): Set<Int>`** -- Copies selected IDs in full directional encounter order; raises `EntityNotExistException` for a missing node.
- **`getIncomingEdges(id: Int, groups: Set<String>): Set<Int>`** -- Copies IDs selected by any requested Tag group in full directional encounter order.
- **`getOutgoingEdges(id: Int, groups: Set<String>): Set<Int>`** -- Copies IDs selected by any requested Tag group in full directional encounter order.
- **`getEdges(src: Int, dst: Int, tag: String? = null): Set<Int>`** -- Copies pair IDs, optionally restricted to the complete tag; returns empty for missing endpoints or matches.
- **`findEdge(src: Int, dst: Int): Int?`** -- First pair ID, or null for missing endpoints or matches.
- **`findEdge(src: Int, dst: Int, tag: String): Int?`** -- First complete-triple ID, or null for missing endpoints or matches.

**Metadata**

- **`val metaNames: Set<String>`** -- All metadata property names.
- **`getMeta(name: String): IValue?`** -- Retrieve metadata value.
- **`setMeta(name: String, value: IValue?): Unit`** -- Set or delete (`null`) metadata.
- **`IStorage.adoptMeta(key: String, expected: T, encode: (T) -> IValue, decode: (IValue) -> T?, writeOnMatch: Boolean, refusal: (found: Any) -> String): Unit`** — [Adopt a missing setting](../design-metadata-adoption.md) or check a stored one. A mismatch raises `IllegalStateException`. Set `writeOnMatch` to rewrite a match.

**Lifecycle**

- **`clear(): Unit`** -- Remove all nodes, edges, and metadata.
- **`transferTo(target: IStorage): Map<Int, Int>`** -- Copy all data to target. `target` must be a different storage instance; raises `IllegalArgumentException` if same. Returns node ID mapping (source to target).
- Persistent backends (`MapDBStorageImpl`, `Neo4jStorageImpl` and their concurrent variants) implement `AutoCloseable`. Call `close()` to release resources. `IStorage` itself is not closeable.

**Concurrency**

- **`val criticalSectionLock: Lock?`** -- The lock `criticalSection` holds. Non-null on a thread-safe implementation, `null` on a single-threaded one.
- **`IStorage.addMember(member: V, read: () -> Set<V>?, write: (Set<V>) -> Unit): Boolean`** — Rechecks a miss inside the critical section and returns `true` only if it wrote the union. Supply a stable snapshot or `null` from `read` and leave the set unchanged if `write` fails.
- **`IStorage.criticalSection(action: () -> T): T`** -- Runs the block atomically against every other operation on the same thread-safe storage and returns its result. Runs unguarded on a single-threaded one. Reentrant: a nested `criticalSection` on the same storage and thread proceeds.

### Implementations

- **`NativeStorageImpl(projection: AdjacencyProjection? = null, tagGroup: (String) -> String = { it })`** -- In-memory, single-threaded; omit the projection for ordinary storage.
- **`NativeConcurStorageImpl(tagGroup: (String) -> String = { it })`** -- In-memory, thread-safe.
- **`LayeredStorageImpl(frozenLayerFactory: () -> IStorage = { NativeStorageImpl() })`** -- Freeze-and-stack for phased pipelines. Thread-safe. The Frozen layer is read-only, so the default single-threaded factory stays safe.
- **`LayeredStorageImpl(projection: AdjacencyProjection?, tagGroup: (String) -> String, frozenLayerFactory: () -> IStorage = { NativeStorageImpl(tagGroup = tagGroup) })`** -- Construct with fixed Tag group selection and the same default frozen grouping.
- **`AdjacencyProjection(edgeTag: String, kindProperty: String, keyProperty: String)`** -- Select exact adjacency by an edge tag and two fixed destination fields; configure it before creating rows.
- **`ExactAdjacencyStorage.getExactOutgoingEdges(source: Int, kind: IValue, key: IValue): Set<Int>`** -- Return matching physical edge IDs; requires a configured projection.
- **`ExactAdjacencyReads.getExactOutgoingEdges(source: Int, kinds: Set<IValue>, key: IValue): Set<Int>`** -- Selects the requested kinds in one operation.
- **`ExactAdjacencyStorage.attachExact(source: Int, target: Int, properties: Map<String, IValue> = emptyMap()): Int`** -- Reuse or create the projected relation; raises `IllegalArgumentException` for a conflicting target key.

### `LayeredStorageImpl`

- **`val layerCount: Int`** -- Number of layers (1 = active only, 2 = active + frozen).
- **`freeze(): Unit`** -- Merges the visible image into one Frozen layer and resets the Active layer.
- **`clearActiveLayer(): Unit`** -- Reverts temporary changes; frozen entities and their prior images reappear.
- **`bindPropertyFamilies(families: EdgePropertyFamilies): Unit`** -- Binds the immutable property family; raises `IllegalStateException` for an unequal rebind.
- **`getEdgeProperties(id: Int, layer: StorageLayer): Map<String, IValue>?`** -- Returns the selected complete image or null; `FROZEN` ignores visible deletion.
- **`getEdgeProperty(id: Int, name: String, layer: StorageLayer): IValue?`** -- Returns the selected named property; `ACTIVE` reads only explicit edits on a promoted Edge.
- **`hasActiveEdgeProperty(id: Int, name: String): Boolean`** -- True for an explicit edit, null removals included.

### External Backend Modules

- **`JgraphtStorageImpl`** -- JGraphT backend (module: `commons-graph-impl-jgrapht`).
- **`JgraphtConcurStorageImpl`** -- Concurrent JGraphT backend.
- **`MapDBStorageImpl`** -- MapDB persistent backend (module: `commons-graph-impl-mapdb`).
- **`MapDBConcurStorageImpl`** -- Concurrent MapDB backend.
- **`Neo4jStorageImpl`** -- Neo4j backend (module: `commons-graph-impl-neo4j`).
- **`Neo4jConcurStorageImpl`** -- Concurrent Neo4j backend.

### Capability adapters

- **`StorageAccess(storage: LayeredStorage)`** — Takes exclusive ownership. Raises `IllegalArgumentException` without a compound guard.
- **`val reader: GraphReader`** — Supplies guarded reads.
- **`val writer: GraphWriter`** — Supplies guarded writes and layer operations.
- **`val compatibility: LayeredStorage`** — Returns the owner through the layered interface.
- **`StorageAccess.close(): Unit`** — Closes the owned Storage once and invalidates access.
- **`GraphReader.read(action: (StorageReadScope) -> R): R`** — Returns the result of a read-only callback.
- **`GraphWriter.write(action: (StorageWriteScope) -> R): R`** — Returns the result of an exclusive write callback. Failure leaves earlier successful writes in place.
- **`GraphWriter.freeze(): Unit`** — Merges visible data into the Frozen layer.
- **`GraphWriter.clearActiveLayer(): Unit`** — Discards active changes.
- **`GraphWriter.clear(): Unit`** — Clears both layers.
- See [Storage scopes](storage-scopes.md) for the methods of `StorageReadScope` and `StorageWriteScope`.

### Registered fields and cells

- **`StorageSchema(keys: List<PropertyKey<*>>)`** — Fixes registrations at construction. Conflicting keys raise `IllegalArgumentException`.
- **`LayeredStorageImpl(schema: StorageSchema, projection: AdjacencyProjection? = null, tagGroup: (String) -> String = { it })`** — Enables registered access.
- **`PropertyKey<T>(name: String, type: KClass<T>, codec: PropertyCodec<T>)`** — Binds a name to a payload type and codec. `textPropertyKey(name)` registers text. Use `AbcMultipleGraph.nodeIdKey` and `nodeOwnersKey` for Graph identity and ownership. `OwnerNames.capture(names)` copies a set of strings into an immutable payload.
- **`IndexedPropertyKey<T>(name: String, memberPrefix: String, type: KClass<T>, indexedCodec: IndexedPropertyCodec<T>, edgeTag: String? = null)`** — Registers a family anchor and cell prefix with an optional tag restriction.
- **`CellReader<T>.lookup(first: String, second: String): T?`** — Returns the selected immutable payload or `null`.
- **`CellReader<T>.members(): List<String>`** — Returns fixed membership in encounter order.
- **`CellReader<T>.hasEdit(first: String, second: String): Boolean`** — Tests for an explicit entry, including deletion.
- **`PropertyValue.capture(key: PropertyKey<T>, value: T): PropertyValue`** — Captures a typed payload.
- **`PropertyValue.membership(key: IndexedPropertyKey<*>, members: List<String>): PropertyValue`** — Captures fixed family membership.
- **`PropertyValue.legacy(value: IValue): PropertyValue`** — Captures an extension value.
- **`PropertyValue.get(key: PropertyKey<T>): T`** — Reads a captured payload.
- **`PropertyValue.members(key: IndexedPropertyKey<*>): List<String>`** — Reads family identifiers.
- **`PropertyValue.snapshot(): IValue`** — Returns independent compatibility content.
### Metadata and caches

- **`IndexedRoots(storage: IStorage, counterKey: String, idKeyPrefix: String, pathKeyPrefix: String, numberKeyPrefix: String)`** — Call `add` for a zero-based [root number](../design-indexed-roots.md) and `setNumber` for the [reverse path lookup](../spec-indexed-roots.md).
- **`RevertAwareCache<K, V>(storage: Any?, load: (K) -> V)`** — Call `complete` to cache reads on `IRevertibleStorage`. A revert or `restart` clears results and resumes uncached reads. Serialize reads and reverts.
- **`GraphCacheDirectory`** — Use `withLock` for recovery and access to a [cache directory](../design-storage-graph-cache.md). `exportStaged` takes the lock for publication. Call `publish` directly only while holding it.

### Buffer ownership and publication

- **`InterpretationStorage.withBuffer(completed: (R) -> Boolean, body: () -> R): R`** — Commit if `completed` accepts the result. Discard a still-open buffer on rejection or failure.
- **`BufferRun<out O : Any, out T : Any>(buffer: WriteBuffer, owner: O?, tag: T?)`** — Read the buffer, its optional owner and its optional side tag.
- **`BufferRuns<O : Any, T : Any>(storage: InterpretationStorage)`** — Use `startBody` to open a run and `endRun` to commit it. `nested` resumes the caller after a nested body. Inspect `runs` for [kept buffers](../design-buffer-ownership.md).
- **`BufferRuns.keepSideIfSupplied(tag: (N) -> T, body: () -> N): N`** — Return the Node from `body` and keep its side buffer with `tag(node)` only if it supplied that Node. Call `discardOpen()` after a throw.
- **`BufferRuns.keep(buffer: WriteBuffer): Unit`** — Include an untagged buffer in the kept list. Use `discardOpen()` for a [pending run](../spec-buffer-ownership.md).
- **`PublicationGuard.publish(isUnapplied: () -> Boolean, publish: () -> Unit): Unit`** — Check `canDiscard` before discarding. `publish` disables discard and restores it on a merge conflict only when `isUnapplied()` returns `true`.
- **`InterpretationStorage.retireWithRoots(dropped: List<WriteBuffer>, explicit: Collection<Int>, edges: Set<Int> = emptySet()): List<WriteBuffer>`** — Return the buffers from `dropped` that were retained, in input order.

### Suppliers and images

- **`Supplied<T>.observed(observe: (Set<WriteBuffer>) -> Unit): T`** — Pass the suppliers to `observe` and return the supplied value.
- **`observedReads(storage: ContentStorage, observe: ((Set<WriteBuffer>) -> Unit)?): ObservedReads`** — Use [observed reads](../design-observed-images.md) when both an observer and an interpretation view exist. Otherwise read without reporting.
- **`ObservedReads.lookupNode(id: Int, found: () -> I?, read: () -> I): I`** — Return a known image or report the allocating buffer before reading on a miss.
- **`ObservedReads.captureEdge(id: Int, acceptTag: (String) -> Boolean, reserved: Set<String>, resolveSource: (Int) -> E, resolveTarget: (Int) -> E, image: (source: E, target: E, tag: String, contents: MutableMap<String, PropertyValue>) -> I): I?`** — Return `null` for a rejected tag. Otherwise resolve both endpoints and build the [image](../spec-observed-images.md) without reserved keys.
- **`ContentMap.withoutKeys(reserved: Set<String>): MutableMap<String, PropertyValue>`** — Copy the entries except those with reserved names.
- **`SuppliedEdgeReads.walkSuppliedEdges(nodeRow: Int?, direction: EdgeDirection, observe: (Set<WriteBuffer>) -> Unit, acceptTag: (String) -> Boolean, resolveEndpoint: (Int) -> E?, build: (src: E, dst: E, tag: String, contents: () -> ContentMap) -> R): Sequence<R>`** — Lazily filter by tag and resolve both endpoints before reporting structure suppliers. Call `contents` to read and report contents on demand.
- **`IStorage.readEdgesInGroups(expectedTagGroup: (String) -> String, groups: Set<String>, tagOf: (E) -> String, readIndexed: () -> Sequence<E>, readAll: () -> Sequence<E>, filterIndexed: Boolean = false): Sequence<E>`** — Use [indexed reads](../design-grouped-edge-read.md) when `tagGroup` is the same function as `expectedTagGroup`. Otherwise filter the full read.
- **`ContentMap.groupCells(key: IndexedPropertyKey<T>, accept: (first: String, second: String) -> Boolean, keysOf: (first: String, cell: T) -> Iterable<K>): Map<K, Set<String>>`** — Group the second address components of accepted cells by keys derived from the first component and payload.

## Configuration

- For registered fields and cells, construct `StorageAccess(LayeredStorageImpl(StorageSchema(keys)))`. Supply codecs that validate inputs, capture immutable payloads and encode independent compatibility values. The caller defines schema and reference semantics.
- Release direct access to the supplied Storage and close the owner after releasing its Graphs.
- Choose [constructor settings](#implementations) before creating rows. Keep `tagGroup` pure and fixed for the Storage lifetime.
- Configure projected destination fields before creating projected Edges and keep them unchanged while such an Edge exists.
- Bind an optional `EdgePropertyFamilies` declaration once, before or after import; unequal rebinding fails.

## Gotchas

- `StorageAccess` provides guarded readers and writers and captures mutable compatibility values on admission and snapshot reads. A raw `IStorage` map copy alone gives no such guarantee. [`ArrayStorage`](../design-storage.md#typed-storage-capabilities) is unavailable.
- Exit the read scope before writing, freezing, reverting, clearing, closing or entering a compatibility critical section. These attempts raise `IllegalStateException`.
- Use scopes, iterators and cell readers only on the entering thread during the callback. Expired or cross-thread use raises `IllegalStateException`. Immutable payloads, fixed maps and ID snapshots can escape.
- Reacquire IDs after `clear`. Use registered keys only with a matching schema. See [field errors](../design-storage-fields.md#exception--error-types) and [cell errors](../design-storage-families.md#exception--error-types).
- Share one storage instance across threads only when `storage.criticalSectionLock != null`. `criticalSection` does not guard a single-threaded storage; two threads on one corrupt it.
- On thread-safe Storage, each `IStorage` call is atomic. Put the entire check-then-add or read-modify-write in one `storage.atomic { … }`, including any read that decides the write. `criticalSection` alone supplies no write context.
- For lazy traversals, thread-safe Storage makes individual calls atomic. Follow the [traversal lifetime](label.md#gotchas) for a consistent read.
- Never call a `suspend` function inside `criticalSection`. The coroutine can resume on another thread, which does not own the lock.
- Never wait inside `criticalSection` for another thread that uses the same storage (`Future.get()`, `CountDownLatch.await()`, `Thread.join()`, `runBlocking`, `awaitAll`). Both threads block forever.
- Take the locks of two storages in one fixed order on every thread. Nesting `a.criticalSection { b.criticalSection { } }` on one thread and the reverse on another deadlocks. So do `a.transferTo(b)` and `b.transferTo(a)` running at the same time.
- Revert listeners on `LayeredStorageImpl` run while the lock is held. A listener never blocks, may read the storage, and never writes it.
- A `RevertListener` gets one `RevertNotice(removed, restored, edgeStructuresBefore)` per revert (`clearActiveLayer()` and `clear()`), empty ones included. `removed` and `restored` are `StorageEntityIds(nodes, edges)`. A restored edge missing from `edgeStructuresBefore` has reappeared.
- Stop every thread that uses a persistent concurrent backend before calling `close()`.
- Storage exceptions (`EntityNotExistException`, `EntityAlreadyExistException`, `InvalidPropNameException`, `FrozenLayerModificationException`) extend `GraphException`. Catch `GraphStructureException` separately for a Graph invariant violation.
- `IStorage` IDs are auto-generated `Int` values. Never hard-code or predict them.
- A Tag group never changes complete-tag identity: grouping `write@1` as `write` does not make an exact lookup of `write` match it.
- Native directional reads preserve insertion order. Layered reads place frozen rows before active-only rows, and promotion retains frozen order.
- Collection snapshots from thread-safe Storage retain their membership across later writes, Freeze and revert.
- `deleteNode` cascades to all incident edges in the same storage.
- `setNodeProperties`/`setEdgeProperties` with `null` values delete those properties, not set them to null.
- `LayeredStorageImpl` raises `FrozenLayerModificationException` when deleting a frozen node. Deleting a frozen edge masks it until a revert or freeze.
