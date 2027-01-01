# Edge Type Property Design

## Design Overview

- **Classes:** Public `TypeProperty<X : IEntity, T : IEntity.Type>` and the public `AbcEdge.setEdgeType` extension live in `TypeProperty.kt` and `EdgeTypeProperty.kt` in `edu.jhu.cobra.commons.graph`.
- **Relationships:** `setEdgeType` writes the property that holds the edge type of an [Edge](glossary/glossary-graph.md#edge), the property that `TypedEdgeKind.edgeTypeProperty` names in [typed edges](design-typed-edges.md). It reads the tag of the Edge and the stored property, and writes through `AbcEdge.set`.
- **Abstract:** None.
- **Exceptions:** `IllegalArgumentException` when the value does not name the group of the tag.
- **Dependency roles:** Helper over `AbcEdge.eTag`, `AbcEdge.get` and `AbcEdge.set`. The grouping of tags is the caller's function; the library knows no tag format.

Steps and bounds: [Edge type property](spec-edge-type-property.md).

## Class / Type Specifications

### TypeProperty

Code: `TypeProperty.kt`

A field binds a key and an enum default to one name table for both operations. Construction rejects a non-enum default. Each operation validates its receiver with the supplied check.

- `get(entity)` reads without a context. A missing key returns the default. Non-text and unknown names go to the optional malformed-value function or yield the default. A node object [keeps the constant it found](design-entity.md#abcnode); an Edge reads its type every time.
- `set(entity, value)` checks the [write context](design-graph.md#graphwrite) first and rejects a constant outside that table with `IllegalArgumentException`. With a grouping function it requires an Edge and delegates to `setEdgeType`. Otherwise it writes the name unless the stored text already matches.

### KeptTypes

Code: `storage/KeptTypes.kt`

Internal. It ends the types that [node objects](design-entity.md#abcnode) keep after a read. Its count `ended` says how often that happened, and a node object uses its type only while the count is the one of that read. A Storage and every view over it share one instance through their [Storage origins](design-storage.md#storageorigin).

- The count rises before a node deletion, before a clear and before a write that replaces or removes a present value of a property whose type some node object keeps. A first value, an equal value and a write of another property leave it unchanged.
- It rises in the critical section of the change. A reader in another thread gets the old type until then, and afterwards waits for the section and gets the new type.
- A removed or restored row leaves the count unchanged, since a `RevertNotice` names its nodes.
- One rise ends the types of all node objects of the Storage and its views: each type that is asked again costs one more read.
- A Storage of another module takes its origin from `StorageOrigin.create()`, which has no `KeptTypes`. Node objects over it keep no type and read the Storage every time.

## Function Specifications

### `setEdgeType(key, value, unset, groupOf)`

Code: `EdgeTypeProperty.kt`

- **Visibility:** Public extension of `AbcEdge` requiring `GraphWrite<*>` before either branch.
- **Responsibility:** Write the edge type property of an Edge so that the stored name always names the group of the Edge tag.
- **Behavior:** When `value` equals `unset`, remove the property `key`. Otherwise require that `value.name` equals `groupOf(eTag)`, then write `value.name` as a string value unless the property already holds that name.
- **Input:** `key` the property name; `unset` the value that stands for no type; `groupOf` returns the group name of a tag and is called once per assigned value other than `unset`.
- **Output:** None. **Errors:** `IllegalArgumentException` "Edge type <value name> does not match tag <tag>", with nothing written.
- **Verification:** `EdgeTypePropertyTest` checks the removal, a value of the group, a value of another group, and that writing the stored name causes no second storage write.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.TypeProperty

val link = TypeProperty<MyEdge, Link>("link", Link.UNDEFINED, groupOf = { it.substringBefore('@') })
graph.storage.atomic { link.set(edge, Link.CALLS) }
check(link.get(edge) == Link.CALLS)
```
