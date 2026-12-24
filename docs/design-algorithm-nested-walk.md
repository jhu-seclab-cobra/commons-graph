# Nested list walk design

## Design Overview

The public inline function in `algorithm/NestedWalk.kt` belongs to the core `commons-graph` module.
It reports occurrences in [nested order](spec-algorithm-nested-walk.md). The
[postorder walk](design-algorithm-postorder-walk.md) suppresses repeated keys, and the
[tree fold](design-algorithm-tree-fold.md) requires a frame and a result for each member.
Here only lists need frames and the caller can act on an item before descent.

## Class / Type Specifications

Each frame pairs a list with an iterator of items of type `I`. Lists and leaves share the value type
`V`. A set of kinds `K` distinguishes lists from leaves. The function declares no types.

## Function Specifications

### `walkNested`

Code: `algorithm/NestedWalk.kt`

```kotlin
public inline fun <V, I, K> walkNested(
    root: V,
    items: (V) -> Iterator<I>,
    enter: (I) -> V,
    kindOf: (V) -> K,
    nested: Set<K>,
    leaf: (V, K) -> Unit,
    exit: (V) -> Unit,
): Unit
```

- **Responsibility** — Report items, leaves and finished lists in order without recursive calls.
- **Input** — A finite nesting rooted at `root`. Supply a fresh ordered iterator through `items` for each
  occurrence. Keep active iterators valid. Supply the set of list kinds in `nested`.
- **Behavior** — `enter` receives each item once. `kindOf` classifies its result once.
  A kind in `nested` selects a list. Otherwise `leaf` receives both the value and the kind.
  A nested list finishes before the next sibling. `exit` receives each finished list, including the root.
- **Output** — Events only. The caller owns any collected result.
- **Errors** — Iterator and callback exceptions propagate unchanged.

## Exception / Error Types

The walk defines no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.walkNested

val lists = mapOf("outer" to listOf("inner", "b"), "inner" to listOf("a"))
val events = mutableListOf<String>()
walkNested(
    root = "outer",
    items = { lists.getValue(it).iterator() },
    enter = { it },
    kindOf = { it },
    nested = lists.keys,
    leaf = { value, _ -> events += value },
    exit = { events += "end $it" },
)
check(events == listOf("a", "end inner", "b", "end outer"))
```
