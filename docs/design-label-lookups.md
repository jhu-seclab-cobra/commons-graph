# Label lookups

## Design Overview

The [poset](design-label.md#iposet) owns stored label IDs. Two [graph algorithms](design-algorithm.md)
accept a parent function or an iterable of candidate keys in priority order.
The [lookup algorithms](spec-label-lookups.md) specify read order and cost.

## Function Specifications

### `IPoset.resolveLabelIdOrBound(label: Label): Int?`

Code: `poset/LabelResolution.kt`

The extension in `poset` accepts any label. It returns the ID from `resolveLabelId` when present.
Only [Label.INFIMUM](glossary/glossary-labels.md#labelinfimum) and
[Label.SUPREMUM](glossary/glossary-labels.md#labelsupremum) may return null.
A missing ordinary label raises the error below.

### `firstPresentUpTo(start: K, parent: (K) -> K?, stop: K, includeStart: Boolean = true, read: (K) -> R?): R?`

Code: `algorithm/FirstPresentUpTo.kt`

This inline function in `algorithm` accepts non-null elements and a finite chain ending at the stop or a null parent.
It returns the first non-null value through the stop, including an empty collection, or null on a miss.
Setting `includeStart` to false skips only the initial read. The stop still applies at the start.

### `firstGroupInOrder(records: Iterable<T>, keyOf: (T) -> K, order: Iterable<K>): List<T>`

Code: `algorithm/FirstGroupInOrder.kt`

This inline function in `algorithm` accepts finite inputs and keys with stable equality and hash codes.
It returns the records of the first represented key in the supplied order, in record order, or an empty list.

## Exception / Error Types

A missing ordinary label raises `IllegalStateException` with `Missing poset label ` followed by the label's core.
Both algorithms propagate callback failures.

## Caller Examples

```kotlin
val poset = PosetDftImpl(NativeStorageImpl())
val child = Label("child")
val root = Label("root")
poset.setParents(child, mapOf("up" to root))
val id = poset.resolveLabelIdOrBound(child)
check(id != null)
val parent = firstPresentUpTo(child, { poset.getParents(it)["up"] }, stop = root, includeStart = false) {
    poset.resolveLabelIdOrBound(it)
}
check(parent == poset.resolveLabelId(root))
val selected = firstGroupInOrder(listOf(root, child, root), keyOf = { it }, order = listOf(root, child))
check(selected == listOf(root, root))
```
