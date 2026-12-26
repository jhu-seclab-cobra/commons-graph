# Entities

> Graph entities (nodes, edges) with storage-backed typed property access.

## Quick Start

```kotlin
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.IEntity
import edu.jhu.cobra.commons.graph.storage.IStorage
import edu.jhu.cobra.commons.value.StrVal

fun setColor(storage: IStorage, entity: IEntity): StrVal? = storage.atomic {
    entity["color"] = StrVal("red")
    entity["color"] as? StrVal
}
```

## API

- Declare `context(scope: GraphWrite<*>)` for `set`, indexed assignment and `update`, or call them inside `graph.storage.atomic { … }`. Read delegated fields as `val`.

### `IEntity` (sealed interface)

- **`val id: String`** -- For nodes: user-provided `NodeID`. For edges: display string `"$src-$tag-$dst"`; use the `(srcNid, dstNid, eTag)` triple for identity because delimiters can occur in components.
- **`val type: IEntity.Type`** -- Entity type information. `IEntity.Type` has `val name: String`.
- **`operator get(name: String): IValue?`** -- Retrieve property. Returns `null` if absent.
- **`operator set(name: String, value: IValue?): Unit`** -- Set property. Pass `null` to remove.
- **`operator contains(name: String): Boolean`** -- Check property existence.
- **`fun asMap(): Map<String, IValue>`** -- Snapshot of all properties.
- **`fun update(props: Map<String, IValue?>): Unit`** -- Bulk update. `null` values remove properties.

### `AbcEntity` (sealed class, implements `IEntity`)

- **`inline fun <reified T : IValue> getTypeProp(name: String): T?`** -- Type-safe property retrieval. Returns `null` on type mismatch.
- **`protected inline fun <reified T : IValue> EntityProperty(optName: String? = null, default: T): ReadOnlyProperty<IEntity, T>`** -- Delegate for non-nullable typed property with default.
- **`protected inline fun <reified T : IValue?> EntityProperty(optName: String? = null): ReadOnlyProperty<IEntity, T?>`** -- Delegate for nullable typed property.
- **`protected inline fun <reified T : IEntity.Type> EntityType(optName: String? = null, default: T): ReadOnlyProperty<IEntity, T>`** -- Delegate for enum-based `IEntity.Type` property.

### `AbcNode` (abstract class, extends `AbcEntity`)

- **`val nodeId: NodeID`** -- User-provided node identifier (same as `id`).
- **`val storageId: Int`** — The logical row. Use `graph.resolveNodeId(storageId)` to find the registered `NodeID` or get `null`.
- **`val origin: StorageOrigin`** — When copying a `NodeIdentity`, retain this reference alongside `id` and `storageId` from the same Node. Pass the copy to `readNode`, `claimNode` or `claimTyped`.
- **`abstract val type: AbcNode.Type`** -- Node type. Subclasses implement `AbcNode.Type` as an enum.
- **`fun doUseStorage(target: IStorage): Boolean`** — Returns whether `target.origin` is the same reference as `origin`, including through row-preserving decorators.

### `AbcEdge` (abstract class, extends `AbcEntity`)

- **`val srcNid: NodeID`** -- Source node ID.
- **`val dstNid: NodeID`** -- Destination node ID.
- **`val eTag: String`** -- Edge tag.
- **`val storageId: Int`** -- The Edge row. For a Node row, use `graph.resolveNodeId(storageId)` to find its registered `NodeID`.
- **`val storedLabels: Set<Label>`** — Read the assigned labels.
- **`val labels: Set<Label>`** -- Visibility labels, including any implied labels. Add a stored label with `graph.storage.atomic { graph.setLabels(edge, edge.storedLabels + label) }`.
- **`open val indexedLabels: Set<Label>`** -- Labels the graph's label index lists the edge under and checks a carrier by; the stored labels unless the edge type overrides it with labels its storage keeps beyond them.
- **`val type: IEntity.Type`** — An Edge subclass can narrow the inherited property to `AbcEdge.Type`.

## Configuration

- Create bound Entities through a Graph; entity subclasses supply their type and optional property delegates.
- Set delegate defaults in the subclass. Pass `setColor` the Storage to which the Entity is bound.

## Gotchas

- Never instantiate `AbcNode` or `AbcEdge` subclasses directly. The graph layer calls `bind()` to inject storage and identity.
- `AbcNode` filters reserved properties (`__nid__`, `__owners__`) from all user-facing APIs (`get`, `set`, `contains`, `asMap`, `update`). Setting a reserved property raises `IllegalArgumentException`.
- `AbcNode.equals` compares by `NodeID`. `AbcEdge.equals` compares by `(srcNid, dstNid, eTag)` triple.
- `EntityType` reads the enum name from a `StrVal` and returns the default if the name is unknown.
- The nullable `EntityProperty` delegate reads a missing property as `null`. Remove a property with `graph.storage.atomic { entity[name] = null }`.
- Property reads and writes go directly to storage. No local caching in the entity object.
- Keep the read and write together with `graph.storage.atomic { entity["n"] = next(entity["n"]) }`.
