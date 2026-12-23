# Storage scopes

> Read fixed snapshots and update registered fields during a guarded callback.

## Quick Start

```kotlin
import edu.jhu.cobra.commons.graph.storage.GraphReader

fun nodeIds(reader: GraphReader): Set<Int> =
    reader.read { scope -> scope.getNodeIDs() }
```

## API

- Import `edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic`. Use `access.atomic { access.writer.write { write -> write.deleteEdge(id) } }` for deletion. Keep property, cell and content writes in the same pair of callbacks.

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

- Register keys with the [Storage schema](storage.md#registered-fields-and-cells) before using typed access.
- Use `GraphReader.read` for reads and `GraphWriter.write` for updates.

## Gotchas

- Keep the scope, its iterators and cell readers on the entering thread and inside the callback. Later use raises `IllegalStateException`.
- Return fixed maps, immutable payloads or ID snapshots when a result must outlive the callback.
