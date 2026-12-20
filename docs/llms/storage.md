# Storage Backends

> Pluggable graph storage with auto-generated Int IDs, property management, and adjacency queries.

## Quick Start

```kotlin
import edu.jhu.cobra.commons.graph.storage.NativeStorageImpl
import edu.jhu.cobra.commons.value.IntVal
import edu.jhu.cobra.commons.value.strVal

val storage = NativeStorageImpl()
val nodeA = storage.addNode(mapOf("name" to "foo".strVal))
val nodeB = storage.addNode()
val edgeId = storage.addEdge(nodeA, nodeB, "calls")
storage.setEdgeProperties(edgeId, mapOf("weight" to IntVal(5)))
```

## API

### `IStorage` (extends `Flushable`)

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
- **`LayeredStorageImpl(projection: AdjacencyProjection?, frozenLayerFactory: () -> IStorage = { NativeStorageImpl() })`** -- Construct with one fixed projection; the factory-only constructor remains available to Kotlin and Java callers.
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

### `StorageReadScope`

- **`getNodeInt(id: Int, key: PropertyKey<Int>): Int`** — Raises `IllegalStateException` for an absent required value.
- **`getNodeLong(id: Int, key: PropertyKey<Long>): Long`** — Raises `IllegalStateException` for an absent required value.
- **`getEdgeInt(id: Int, key: PropertyKey<Int>, layer: StorageLayer = StorageLayer.VISIBLE): Int`** — Raises `IllegalStateException` for an absent required value.
- **`getEdgeLong(id: Int, key: PropertyKey<Long>, layer: StorageLayer = StorageLayer.VISIBLE): Long`** — Raises `IllegalStateException` for an absent required value.
- **`getNodeContents(id: Int): Map<String, PropertyValue>`** — Returns a fixed content map.
- **`getNodeContent(id: Int, name: String): PropertyValue?`** — Returns the selected immutable value or `null`.
- **`getEdgeContents(id: Int, layer: StorageLayer = StorageLayer.VISIBLE): Map<String, PropertyValue>?`** — Returns a fixed content map or `null` for an absent image.
- **`getEdgeContent(id: Int, name: String, layer: StorageLayer = StorageLayer.VISIBLE): PropertyValue?`** — Returns one admitted value or `null`.
- **`getNodeProperty(id: Int, key: PropertyKey<T>): T?`** — Returns the selected immutable value or `null`.
- **`getEdgeProperty(id: Int, key: PropertyKey<T>, layer: StorageLayer = StorageLayer.VISIBLE): T?`** — Returns the selected immutable value or `null`.
- **`edgeCells(id: Int, key: IndexedPropertyKey<T>, layer: StorageLayer = StorageLayer.VISIBLE): CellReader<T>`** — Borrows a reader for the selected family.
- **`getNodeIDs(): Set<Int>`** — Returns a fixed ID snapshot.
- **`getEdgeIDs(): Set<Int>`** — Returns a fixed ID snapshot.
- **`getNodeProperties(id: Int): Map<String, IValue>`** — Returns a detached property map.
- **`getEdgeProperties(id: Int): Map<String, IValue>`** — Returns a detached property map.
- **`getEdgeProperties(id: Int, layer: StorageLayer): Map<String, IValue>?`** — Returns a detached map or `null` for an absent image.
- **`getIncomingEdges(id: Int, group: String? = null): Iterator<Int>`** — Returns an ordered iterator valid during the callback.
- **`getOutgoingEdges(id: Int, group: String? = null): Iterator<Int>`** — Returns an ordered iterator valid during the callback.

### `StorageWriteScope`

- **`validateNodeContents(properties: Map<String, PropertyValue?>): Unit`** — Validates without publishing.
- **`validateEdgeContents(tag: String, properties: Map<String, PropertyValue?>): Unit`** — Validates without publishing.
- **`captureNodeContents(properties: Map<String, IValue?>): Map<String, PropertyValue?>`** — Captures updates without publishing.
- **`captureEdgeContents(tag: String, properties: Map<String, IValue?>): Map<String, PropertyValue?>`** — Captures updates without publishing.
- **`setNodeContents(id: Int, properties: Map<String, PropertyValue?>): Unit`** — Validates the whole update and reuses admitted payloads.
- **`setEdgeContents(id: Int, properties: Map<String, PropertyValue?>): Unit`** — Validates the whole update and reuses admitted payloads.
- **`setNodeProperty(id: Int, key: PropertyKey<T>, value: T?): Unit`** — Captures before writing. Pass `null` to delete.
- **`setEdgeProperty(id: Int, key: PropertyKey<T>, value: T?): Unit`** — Captures before writing. Pass `null` to delete.
- **`setEdgeCell(id: Int, key: IndexedPropertyKey<T>, first: String, second: String, value: T?): Unit`** — Captures the cell and updates membership atomically. Pass `null` to delete.
- **`addNode(properties: Map<String, IValue> = emptyMap()): Int`** — Captures properties and returns the new ID.
- **`addEdge(src: Int, dst: Int, tag: String, properties: Map<String, IValue> = emptyMap()): Int`** — Captures properties and returns the new ID.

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
- Each single `IStorage` call on a thread-safe storage is atomic. A sequence of calls is not. Wrap every check-then-add, read-modify-write, or read that decides a write in one `storage.criticalSection { }`.
- Graph operations and Label hierarchy operations are atomic on their thread-safe Storage. Labeled traversal sequences are lazy: each step is atomic, but the whole iteration is not. Wrap a group of operations or an iteration that must be atomic together (see [Graph API](graph.md)).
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
