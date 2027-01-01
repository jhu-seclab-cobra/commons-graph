# Entity Design

## Design Overview

- **Classes**: `InternalID`, `NodeID`, `IEntity`, `AbcEntity`, `AbcNode`, `AbcEdge`
- **Relationships**: `AbcNode` extends `AbcEntity` and implements `IEntity`; `AbcEdge` extends `AbcEntity` and implements `IEntity`
- **Abstract**: `IEntity` (sealed; implemented by `AbcNode`, `AbcEdge`); `AbcEntity` (sealed; extended by `AbcNode`, `AbcEdge`)
- **Exceptions**: `EntityNotExistException` raised by storage layer on missing entity
- **Dependency roles**: Data holders: `InternalID` (typealias for `Int`), `NodeID` (typealias for `String`). Orchestrator: `AbcNode` / `AbcEdge` (bridge identity to storage-backed property access). Helpers: `AbcEntity` (property delegate utilities).

The bound [Storage](design-storage.md#istorage) owns Entity properties. Reads need no context. Both property writes require a [live write context](design-graph.md#graphwrite) even through an interface, a callback or a property accessor.

See `model.md` for entity identity rules, edge identity semantics, and existence conditions.

---

## Class / Type Specifications

### InternalID

**Responsibility:** Storage-internal opaque identifier.

```kotlin
internal typealias InternalID = Int
```

### NodeID

**Responsibility:** User-provided node identifier. The graph keeps its canonical text, so two texts that stand for the same bytes are one node ID ([design-graph.md](design-graph.md#design-overview)).

```kotlin
typealias NodeID = String
```

---

### IEntity

Code: `IEntity.kt`

**Responsibility:** Sealed interface defining the identity and property access contracts for all graph elements.

**State / Fields:**
- `id: String` -- the entity's identifier (NodeID for nodes, derived edge ID for edges)
- `type: IEntity.Type` -- the entity's type descriptor

**Methods:**

```kotlin
sealed interface IEntity {
    interface Type { val name: String }
    val id: String
    val type: Type
    operator fun get(name: String): IValue?
    context(scope: GraphWrite<*>) operator fun set(name: String, value: IValue?)
    operator fun contains(name: String): Boolean
    fun asMap(): Map<String, IValue>
    context(scope: GraphWrite<*>) fun update(props: Map<String, IValue?>)
}
```

| Method | Behavior | Input | Output | Errors |
|--------|----------|-------|--------|--------|
| `get` | Returns a property value by name | `name`: property name | `IValue?` | -- |
| `set` | Sets a property value (null removes it) | `name`: property name; `value`: IValue or null | -- | -- |
| `contains` | Checks property existence through `hasNodeProperty` or `hasEdgeProperty`. Registered graph views select the field without copying its value. | `name`: property name | `Boolean` | -- |
| `asMap` | Returns a shallow property-map snapshot; contained Value objects keep their mutability | -- | `Map<String, IValue>` | -- |
| `update` | Updates multiple properties at once (null values remove) | `props`: map of name->value | -- | -- |

---

### AbcEntity

Code: `AbcEntity.kt`

**Responsibility:** Sealed base class providing property delegate utilities (`EntityProperty`, `EntityType`) and a typed accessor `getTypeProp<T>(name)`.

Both overloads of `EntityProperty` and the enum delegate `EntityType` return `ReadOnlyProperty`. They use `get` and retain the declared default or nullable result. Use [TypeProperty](design-edge-type-property.md#typeproperty) for a shared enum reader and writer.

---

### AbcNode

Code: `AbcNode.kt`

**Responsibility:** Abstract base class bridging node identity to storage-backed property access. No-arg constructor with post-construction `bind()` injection, so a subclass constructor carries no storage or identity argument.

**State / Fields:**

```kotlin
abstract class AbcNode : AbcEntity(), ReadableNode {
    final override lateinit var origin: StorageOrigin
        private set
    var storageId: Int                         // injected by bind()
    lateinit var nodeId: NodeID                // injected by bind()
    internal fun bind(storage: IStorage, storageId: Int, nodeId: NodeID)
    override val id: NodeID                    // delegates to nodeId
    abstract override val type: AbcNode.Type
}
```

- `storageId` -- the storage-internal `Int` ID, injected via `bind()`; used for all storage operations
- `nodeId` -- the user-provided `NodeID`, injected via `bind()`
- `id` -- returns `nodeId`
- `bind()` stores the Storage reference, its [Storage origin](design-storage.md#storageorigin), the logical row and the Node ID together. A copy of the identity retains the same `origin` reference.
- `doUseStorage(target)` returns `origin === target.origin`. It reads no row and accepts decorators that preserve the logical rows of the bound Storage.
- Property access filters the reserved graph-layer properties (`PROP_NODE_ID`, `PROP_OWNERS`) from all user-facing APIs
- The object keeps the constant that the last [TypeProperty](design-edge-type-property.md#typeproperty) read found, so a repeated read of a node type takes no lock and reaches no Storage. It costs a reference and an `Int` per object.

A kept type ends when the Storage raises the count of its [KeptTypes](design-edge-type-property.md#kepttypes), when a revert notice names the node and when the graph removes the node. These reads reach the Storage every time:
- a read of an absent or unknown type name, or through another `TypeProperty` than the last one;
- a first read inside a critical section or a read scope. It keeps nothing, so that no other thread gets a type of an unfinished section;
- a read through an object that the graph does not hold, which no revert notice reaches: the one `readNode` returns for an unregistered node, or one of a removed node.

A graph updates its node objects in its own revert listener. A listener registered before the graph can therefore still get the older type while the notice is delivered.

---

### AbcEdge

Code: `AbcEdge.kt`

**Responsibility:** Abstract base class bridging edge identity to storage-backed property access. No-arg constructor with post-construction `bind()` injection, so a subclass constructor carries no storage or identity argument. Structural info (source, destination, tag) is injected at bind time, so reading it needs no storage lookup.

**State / Fields:**

```kotlin
abstract class AbcEdge : AbcEntity() {
    var storageId: Int                         // injected by bind()
    lateinit var srcNid: NodeID                // injected by bind()
    lateinit var dstNid: NodeID                // injected by bind()
    lateinit var eTag: String                  // injected by bind()
    internal fun bind(storage: IStorage, storageId: Int, srcNid: NodeID, dstNid: NodeID, tag: String)
    override val id: String                    // "$srcNid-$eTag-$dstNid"
    // Inherits val type: IEntity.Type
    open val labels: Set<Label>                // default: storedLabels
    open val indexedLabels: Set<Label>         // default: storedLabels
    val storedLabels: Set<Label>
    context(scope: GraphWrite<*>) internal fun recordStoredLabels(values: Set<Label>)
    internal fun isStored(): Boolean
}
```

- `storageId` -- the storage-internal `Int` ID, injected via `bind()`
- `srcNid` / `dstNid` -- source and destination `NodeID`s, injected at bind time
- `eTag` -- the edge tag, injected at bind time
- `storedLabels` -- the set of `Label` values, backed by a `ListVal` storage property named `"labels"`; the internal write is coordinated by `PosetTrait` (see `design-label.md`)
- `labels` -- the visibility labels; `storedLabels` unless the edge type overrides it with labels its graph implies (see `design-label.md`)
- `indexedLabels` -- the labels the graph's label index lists the edge under and checks a carrier by; `storedLabels` unless the edge type overrides it with labels its storage keeps beyond the stored ones (see `design-label.md`)
- `isStored()` -- whether the bound storage still contains `storageId`
- `bind()` -- post-construction injection of storage reference, storage ID, and structural info
- `toString()` format: `{srcNid-eTag-dstNid, type}`

---

## Exception / Error Types

| Exception | When raised |
|-----------|------------|
| `EntityNotExistException` | Node/edge does not exist in storage (from storage layer) |


## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.AbcEdge
import edu.jhu.cobra.commons.graph.AbcMultipleGraph
import edu.jhu.cobra.commons.graph.AbcNode
import edu.jhu.cobra.commons.graph.storage.NativeStorageImpl
import edu.jhu.cobra.commons.value.StrVal

class NamedNode : AbcNode() {
    enum class Kind : AbcNode.Type { DEFAULT }
    override val type = Kind.DEFAULT
    val name: StrVal by EntityProperty(default = StrVal())
}
class NamedEdge : AbcEdge() {
    enum class Kind : AbcEdge.Type { DEFAULT }
    override val type = Kind.DEFAULT
}
class NamedGraph : AbcMultipleGraph<NamedNode, NamedEdge>(NativeStorageImpl(), "named") {
    override fun newNodeObj() = NamedNode()
    override fun newEdgeObj() = NamedEdge()
}
val graph = NamedGraph()
val node = graph.addNode("a")
graph.storage.atomic { node["name"] = StrVal("alice") }
check(node.name.core == "alice")
```
