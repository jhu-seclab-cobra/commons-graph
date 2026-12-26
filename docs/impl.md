# Implementation Notes

## APIs

### commons-value 0.2.0

- **[IValue]** `import edu.jhu.cobra.commons.value.IValue` — Top-level value type interface; subtypes: `NullVal`, `StrVal`, `IntVal`, `FloatVal`, `ListVal`, `SetVal`, `MapVal`.
- **[StrVal]** `import edu.jhu.cobra.commons.value.StrVal` — `StrVal(core: String)` / `"text".strVal` -- string value.
- **[IntVal]** `import edu.jhu.cobra.commons.value.IntVal` — `IntVal(core: Long)` / `42.intVal` -- integer value (Int/Long stored as Long).
- **[FloatVal]** `import edu.jhu.cobra.commons.value.FloatVal` — `FloatVal(core: Double)` / `3.14.floatVal` -- floating-point value (Float/Double stored as Double).
- **[ListVal]** `import edu.jhu.cobra.commons.value.ListVal` — `ListVal(vararg vals)` / `listOf(v1, v2).listVal` -- ordered list value.
- **[SetVal]** `import edu.jhu.cobra.commons.value.SetVal` — Duplicate-free set value.
- **[MapVal]** `import edu.jhu.cobra.commons.value.MapVal` — Key-value mapping value; `put(key, value)` and indexed assignment mutate the map.
- **[NullVal]** `import edu.jhu.cobra.commons.value.NullVal` — Null value -- distinct from Kotlin `null` (`NullVal` = "present but empty"; `null` = key absent).
- **[DftByteArraySerializerImpl]** `import edu.jhu.cobra.commons.value.serializer.DftByteArraySerializerImpl` — `serialize(value): ByteArray` / `deserialize(bytes): IValue` -- binary serializer for MapDB/Neo4j.
- **[DftCharBufferSerializerImpl]** `import edu.jhu.cobra.commons.value.serializer.DftCharBufferSerializerImpl` — `serialize(value): CharBuffer` / `deserialize(buf): IValue` -- text serializer for GML/CSV IO.
- **[commons-value]** `import edu.jhu.cobra.commons.value.orEmpty` — `ListVal?.orEmpty()` / `SetVal?.orEmpty()` / `MapVal?.orEmpty()` -- returns empty collection value for `null`.

### JGraphT 1.5.3

- **[DirectedPseudograph]** `import org.jgrapht.graph.DirectedPseudograph` — `DirectedPseudograph(String::class.java)` -- allows self-loops and parallel edges; used by `JgraphtStorageImpl`.
- **[Graph]** `import org.jgrapht.Graph` — `addVertex(v)` / `removeVertex(v)` / `addEdge(src, dst, edge)` / `incomingEdgesOf(v)` / `outgoingEdgesOf(v)` -- O(1) adjacency.
- **[GmlExporter]** `import org.jgrapht.nio.gml.GmlExporter` — GML export with attribute providers.
- **[GmlImporter]** `import org.jgrapht.nio.gml.GmlImporter` — GML import with attribute consumers.
- **[SupplierUtil]** `import org.jgrapht.util.SupplierUtil` — `createIntegerSupplier()` / `createStringSupplier()` -- auto-incrementing suppliers for GML IO.

### MapDB 3.1.0

- **[DBMaker]** `import org.mapdb.DBMaker` — `memoryDB()` / `fileDB(file)` -- config: `concurrencyDisable()`, `fileMmapEnableIfSupported()`, `closeOnJvmShutdown()`, `make()`.
- **[DB]** `import org.mapdb.DB` — `hashMap(name, keySerializer, valueSerializer)` / `indexTreeList(name)` -- `.createOrOpen()` / `.create()`, `.counterEnable()` makes `size` O(1).
- **[Serializer]** `import org.mapdb.Serializer` — `STRING` / `BYTE_ARRAY` -- custom: `serialize(DataOutput2, T)` / `deserialize(DataInput2, Int): T`.

### Neo4j 2026.08.0

- **[DatabaseManagementServiceBuilder]** `import org.neo4j.dbms.api.DatabaseManagementServiceBuilder` — `DatabaseManagementServiceBuilder(path).build()` -- creates `DatabaseManagementService`.
- **[GraphDatabaseService]** `import org.neo4j.graphdb.GraphDatabaseService` — `database.beginTx()` -- all reads and writes require a transaction.
- **[Transaction]** `import org.neo4j.graphdb.Transaction` — `tx.commit()` / `tx.close()` / `tx.findNode(label, key, value)` / `tx.createNode(label)`.
- **[Node]** `import org.neo4j.graphdb.Node` — `setProperty` / `getProperty` / `getRelationships(Direction)` / `delete()` / `createRelationshipTo(other, type)`.
- **[Relationship]** `import org.neo4j.graphdb.Relationship` — `delete()` / `startNode` / `endNode` / `type`.

## Libraries

- `com.github.jhu-seclab-cobra:commons-value:0.2.0` -- `IValue` type system and serializers; alias `libs.cobra.commons.value`
- `org.jgrapht:jgrapht-core:1.5.3` -- graph data structures; alias `libs.jgrapht.core`
- `org.jgrapht:jgrapht-io:1.5.3` -- GML import/export; alias `libs.jgrapht.io`
- `org.mapdb:mapdb:3.1.0` -- embedded off-heap storage; alias `libs.mapdb.core`
- `org.neo4j:neo4j:2026.08.0` -- embedded graph database; alias `libs.neo4j.core`

- `io.github.oshai:kotlin-logging-jvm:8.0.4` -- logging facade; alias `libs.kotlin.logging`
- `org.slf4j:slf4j-api:2.0.15` -- SLF4J API; alias `libs.slf4j.api`
- `ch.qos.logback:logback-classic:1.5.13` -- test event capture; depends on SLF4J 2.0.15; alias `libs.logback.classic`

## Developer Instructions

- `KotlinCompile.friendPaths` accepts core main output through `from(coreCompilation.flatMap { it.destinationDirectory })`; only the three backend main compilation tasks receive this internal-visibility access and depend on core compilation.

- `MapVal.put(key, value)` mutates the map; in MapDB off-heap storage, re-`put` after modification.
- `incomingEdgesOf` / `outgoingEdgesOf` return internal Set references; copy before modification.
- `getAllEdges(from, to)` returns `null` when a vertex does not exist; validate before calling.
- `removeVertex(id)` automatically removes all incident edges.
- File-based DB collections: `.createOrOpen()`, not `.create()`.
- MapDB 3.x non-transactional mode: `db.close()` persists data; no `commit()` needed.
- File-based DB: always enable `fileMmapEnableIfSupported()`.
- MapDB storage persists entity properties, edge structure, and meta in MapDB maps; adjacency indices are on-heap, rebuilt from the persisted edge structure on open.
- MapDB meta round-trips through `MapDbGraphIOImpl`: export writes an `indexTreeList("meta")` into the export file; import restores it via `setMeta`.
- For Neo4j 2026.08.0, use `readTx` for queries and `writeTx` for updates. Both close the transaction on exit. `writeTx` commits only after the action succeeds.
- Neo4j `deleteNode` must first delete all incident relationships; otherwise `ConstraintViolationException`.
- Neo4j `clear()` must delete relationships before nodes.
- Neo4j property values serialized to `ByteArray` via `DftByteArraySerializerImpl`.
- Neo4j internal `__sid__` property stores IStorage Int ID as `Long`; schema indexes on `__sid__` enable indexed lookups.
- Neo4j storage meta lives on one node labeled `_M` with marker property `__meta_id__`; found via `findNode(META_LABEL, META_ID, 0L)`; excluded from `nodeIDs` because entity queries use label `_N`.
- GML export enables `EXPORT_CUSTOM_VERTEX_ATTRIBUTES` and `EXPORT_CUSTOM_EDGE_ATTRIBUTES` to write the registered providers: `nid` for nodes, `esrc`/`edst`/`etype` for edges, and encoded user property names. GML reserves `weight` for a numeric edge value, so serialized user values never use raw user names as GML keys. Label flags only control labels and do not enable these attributes.
- `closeOnJvmShutdown()` is a safety net; call `close()` explicitly as primary path.
- Use `lazy` for Neo4j DB initialization to avoid constructor blocking.
- JDK `ReentrantReadWriteLock`: `writeLock()` returns one `Lock` instance per lock; the write-lock holder may take the read lock, a read-lock holder never gets the write lock (no upgrade, it blocks forever). `kotlin.concurrent.withLock` takes any `Lock`.

### Storage performance measurements

- Set quantitative targets and caller budgets before measurement. Compare revisions under identical JVM and heap settings. Record revisions, query mix and complete outcomes.
- Account for hash capacity, adapters, wrappers, dictionaries, exact and label indexes, active edits, shared payloads, notifications and workspace. Measure retained heap separately from structural estimates.
- **Typed selection and identity.** Hold the selected neighborhood fixed and grow unrelated kinds and names independently. Count Edge acquisitions, row probes and copies, identity probes, insertion time and allocation per read. Keep pair and group indexes. Stop on unrelated scans, extra selected reads or changes in identity, order or observations.
- **ID lifetime.** Hold live size fixed while increasing deletion holes and the highest ID. Measure capacity, map bytes, resize peaks and probes across Freeze and clear. Stop if surviving IDs change, live IDs wrap or recur, stale handles succeed or capacity exceeds budget.
- **Mutable layout.** Compare sorted and linear rows and vectors and lists on 200,000 Nodes and 199,999 Edges with 0, 1, 3 and 6 properties, then on observed row sizes and degrees. Vary unrelated kinds and history independently. Count visits, copies, index updates, boxing, retained heap and resize peaks. Require a measured gain after index costs. Stop on changed results, typed row copies, resource regressions or budget overruns.
- **Frozen layout.** Vary degree and active edit density across deletion, import and repeated Freeze. Count passes, time, retained heap, peak live and committed heap, bytes copied per entry and clear notices. Check frozen Edge deletion and prior state after injected failure. Stop before exceeding the combined storage and workspace budget or on changed reads, identity, order, notices or resource leaks.
- **Families and payloads.** Exercise the [frozen and active example](design-storage-families.md#typed-indexed-families), later writes, revert and Freeze with varied payload sizes, ordered duplicate and empty references and mutable aliases. Count copied and decoded Nodes, hashing, equality checks and retained sharing. Stop on inherited frozen inputs, alias mutation, incomplete inputs, changed references, failed round trips, recapture of immutable payloads or prepend work proportional to history length.
- **Primitive collections.** Compare JDK collections, pinned fastutil-core and HPPC for observed integer, long and pair keys. Include zero, negative, absent and null cases, deletions, different cardinalities, resizes and collisions. Measure boxing, allocation, retained capacity, median and 95th percentile time. Keep the JDK implementation at each site without a measured gain or with changed semantics, time or heap regressions or budget overruns.
- **Labels and indexes.** Vary label counts, duplicates, hierarchy queries, repeated coverage and unrelated memberships. Count admissions, hashing, unions and retained entries. Keep interning or memoization only if total time or retained heap improves. Stop on changed candidates or visibility, unbounded retention or index costs that erase savings.
- **Concurrency.** Exercise concurrent reads and writes, compound inserts, exclusion during Freeze and clear, and expired views. Count consistency and cache failures, blocked time, throughput and snapshot allocations. Stop on races, deadlocks, starvation, stale access, mutable escaped payloads or resource regressions.
- **Backends.** Measure artifact size and loaded classes with and without optional integrations. Check that construction loads no unused persistence engine. Stop removal if the external client inventory is incomplete or any required persistence, interoperability or resource contract would fail.
- **Logging.** Compare identical bulk operations with logging disabled and enabled under parallel use with a bounded sink. Measure logger time, optional counter overhead, allocations, output, summaries and errors. Require complete outcomes and one detail per handled error. Stop on per-Entity events, new read or write checks or allocations, unbounded output, budget overruns or changed results.
- **Caller results.** Replay authorized traces covering typed selection, adapters, empty results, import, export, retirement, publication and revert. Measure observations, phase allocation and CPU time, peak space during Freeze and relevant memberships. Require a measured phase improvement. Stop on incomplete runs, changes to facts, inputs, observations, outputs or statuses, or regressions in time or peak heap. Callers check buffers, history and references with their chosen driver.
- Check both adapter paths with the same default settings and codec round trips. For field and cell reads, hold a two-property row fixed while varying unrelated names across 1, 100 and 10,000.
- Exercise both adjacency directions, self-loops, parallel Edges, deletion, empty selections, layer and label selection, acquisition observations and compound writes. Reuse these checks for collection, record and CSR comparisons. Evaluate default changes and backend removal separately.

## Design-Specific

- Neo4j `org.neo4j.graphdb.Label` is a node classification interface (schema indexing), unrelated to commons-graph `Label` value class.
- `MapDbValSerializer<T>` bridges `DftByteArraySerializerImpl` and MapDB `Serializer`.
- Internal `Neo4jEntityProperties` extensions: `Entity.keys` filters reserved properties (`__meta_id__`, `__sid__`, `__tag__`); `Entity[name]` throws `InvalidPropNameException` for reserved names.
