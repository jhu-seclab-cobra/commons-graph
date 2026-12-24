# Minimum counts by key

## Design Overview

The public function `minimumCounts` in `edu.jhu.cobra.commons.graph` of `commons-graph` assigns counts to keys selected by the caller. A caller can use the keys from a [Member merge](glossary/glossary-merge.md#member-merge) and supply its own ordering for the result.

## Function Specifications

### `minimumCounts(keys: Collection<K>, sources: List<Map<K, Int>>, comparator: Comparator<in K>): Map<K, Int>`

Code: `MinimumCounts.kt`

- **Input** — `keys` selects the keys to return. Each must occur in at least one of the `sources`. The maps must stay stable during the call. The `comparator` orders keys.
- **Behavior** — The [minimum over recorded counts](spec-minimum-counts.md#steps) ignores missing entries and keys outside the request.
- **Output** — A `LinkedHashMap` with one entry per requested key in comparator order. Ties keep the input order.

## Exception / Error Types

`NoSuchElementException` names the first key in sorted order that no source holds. Exceptions from the comparator or a source propagate.

## Caller Examples

```kotlin
val sources = listOf(mapOf("a" to 4, "b" to 2), mapOf("a" to 1))
val counts = minimumCounts(setOf("b", "a"), sources, naturalOrder())
check(counts.toList() == listOf("a" to 1, "b" to 2))
```
