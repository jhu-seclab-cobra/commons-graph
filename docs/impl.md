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

## Design-Specific

- Neo4j `org.neo4j.graphdb.Label` is a node classification interface (schema indexing), unrelated to commons-graph `Label` value class.
- `MapDbValSerializer<T>` bridges `DftByteArraySerializerImpl` and MapDB `Serializer`.
- `Neo4jEntityProperties` extensions: `Entity.keys` filters reserved properties (`__meta_id__`, `__sid__`, `__tag__`); `Entity[name]` throws `InvalidPropNameException` for reserved names.
