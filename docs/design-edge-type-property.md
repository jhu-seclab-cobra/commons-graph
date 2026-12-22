# Edge Type Property Design

## Design Overview

- **Classes:** None. One public extension of `AbcEdge` in `edu.jhu.cobra.commons.graph`, `setEdgeType`, in the file `EdgeTypeProperty.kt` beside `TypedEdges.kt`.
- **Relationships:** `setEdgeType` writes the property that holds the edge type of an [Edge](glossary/glossary-graph.md#edge), the property that `TypedEdgeKind.edgeTypeProperty` names in [typed edges](design-typed-edges.md). It reads the tag of the Edge and the stored property, and writes through `AbcEdge.set`.
- **Abstract:** None.
- **Exceptions:** `IllegalArgumentException` when the value does not name the group of the tag.
- **Dependency roles:** Helper over `AbcEdge.eTag`, `AbcEdge.get` and `AbcEdge.set`. The grouping of tags is the caller's function; the library knows no tag format.

Steps and bounds: [Edge type property](spec-edge-type-property.md).

## Function Specifications

### `setEdgeType(key, value, unset, groupOf)`

- **Visibility:** Public extension of `AbcEdge`.
- **Responsibility:** Write the edge type property of an Edge so that the stored name always names the group of the Edge tag.
- **Behavior:** When `value` equals `unset`, remove the property `key`. Otherwise require that `value.name` equals `groupOf(eTag)`, then write `value.name` as a string value unless the property already holds that name.
- **Input:** `key` the property name; `unset` the value that stands for no type; `groupOf` returns the group name of a tag and is called once per assigned value other than `unset`.
- **Output:** None. **Errors:** `IllegalArgumentException` "Edge type <value name> does not match tag <tag>", with nothing written.
- **Verification:** `EdgeTypePropertyTest` checks the removal, a value of the group, a value of another group, and that writing the stored name causes no second storage write.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.AbcEdge
import edu.jhu.cobra.commons.graph.setEdgeType

// Tags are the link type name, then an optional position after an at sign.
private fun groupOf(tag: String): String = tag.substringBefore('@')

abstract class MyEdge : AbcEdge() {
    var link: Link
        get() = decode(this["link"])
        set(value) = setEdgeType("link", value, Link.UNDEFINED, ::groupOf)
}
```
