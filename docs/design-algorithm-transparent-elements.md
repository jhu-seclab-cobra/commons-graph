# Expansion by key design

## Design Overview

The core `commons-graph` module provides a public inline list extension in
`algorithm/TransparentElements.kt`. The caller supplies the predicate, key and expansion.
[Transparent members](design-transparent-joins.md) reads pairs of keys and payloads and returns keys.
This extension accepts elements that callers already hold in a list and keeps the element selected by
each key. The [specification](spec-algorithm-transparent-elements.md) gives the steps and bounds.

## Class / Type Specifications

There are no new types. A list holds the replacements only when the predicate selects an element.

## Function Specifications

### `List<T>.expandTransparentBy(transparent: (T) -> Boolean, keyOf: (T) -> K, expand: (T) -> Sequence<T>): List<T>` <a id="expandtransparentby"></a>

Code: `algorithm/TransparentElements.kt`

- **Responsibility** — Keep the position of each replacement relative to the surrounding elements.
- **Input** — A finite list that stays unchanged during the call, finite expansions and keys with stable
  equality and hash codes. A recursive caller supplies an acyclic expansion.
- **Behavior** — Test each input occurrence once. Read one expansion per selected occurrence.
  The caller controls any further expansion through `expand`.
- **Output** — With no selection, return the same list without allocating a result or reading a key.
  With a selection, return the first element of each key in expanded order.
- **Errors** — Callback exceptions propagate unchanged.

## Exception / Error Types

The extension introduces no exception types.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.expandTransparentBy

val items = listOf("a1", "group", "b1")
val result = items.expandTransparentBy({ it == "group" }, { it.first() }) { sequenceOf("b2", "a2") }
check(result == listOf("a1", "b2"))
```
