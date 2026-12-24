# Cell Grouping Design

## Design Overview

- **Classes:** None; one public extension function `ContentMap.groupCells` in `CellGrouping.kt`.
- **Relationships:** Reads address coordinates through the internal `indexedCodec` of `IndexedPropertyKey<T>` and reads
  accepted payloads through `PropertyValue.get`.
- **Abstract:** None; `accept` and `keysOf` supply cell selection and group-key derivation.
- **Exceptions:** None of its own; exceptions raised by `cellAddress`, `accept`, `PropertyValue.get` or `keysOf`
  propagate unchanged.
- **Dependency roles:** `groupCells` owns the single pass over the row, address-filtered payload read and
  encounter-ordered set grouping. The caller owns the cell key, coordinate filter and group-key derivation.

The function lives in `edu.jhu.cobra.commons.graph.storage`, beside [Registered storage fields](design-storage-fields.md),
[Cell address](design-cell-address.md) and [Cell selection](design-cell-selection.md). One edge row may hold cells of
an indexed family keyed by two string coordinates; a caller filters cells by their address components and inverts each
accepted cell's payload keys to the set of second coordinates that carry them. Steps and bounds:
[Cell grouping](spec-storage-cell-grouping.md).

## Function Specifications

### `ContentMap.groupCells(key, accept, keysOf): Map<K, Set<String>>`

- **Visibility:** Public; `T` is non-null, `K` has stable equality and hash code.
- **Responsibility:** Group the second address component of accepted cells of `key` under each group key derived by
  `keysOf`.
- **Behavior:** Visits each entry `(name, value)` of this `ContentMap` once in row order. Asks `key.indexedCodec` for
  `cellAddress(name)`; skips the entry when `cellAddress` returns `null`. Otherwise calls `accept(first, second)`;
  when false, skips the entry without calling `value.get(key)` or `keysOf`. When true, calls `value.get(key)` once and
  adds `second` to a `LinkedHashSet` under each `k` in `keysOf(first, cell)` inside a `LinkedHashMap`.
- **Parameters:** `key`, registered `IndexedPropertyKey<T>` whose family is grouped; `accept`, filter on `(first,
  second)`; `keysOf`, derives zero or more group keys from `first` and the payload `cell`.
- **Input:** One edge property row (`ContentMap`), such as an image returned by `ContentStorage.edgeContents`.
- **Output:** A map whose keys appear in order of their first derivation and whose sets hold distinct `second` strings in
  encounter order.
- **Cost:** One `cellAddress` call per row entry, one `accept` call per in-family cell, one `PropertyValue.get` and one
  `keysOf` call per accepted cell, and one set insertion per derived key.
- **Errors:** None added; codec errors from `cellAddress`, payload errors from `PropertyValue.get` and caller errors
  from `accept` or `keysOf` reach the caller unchanged.
- **Verification:** `CellGroupingTest` covers skipping out-of-family properties, skipping payload reads for rejected
  cells, grouping across cells, deduplicating repeated keys within one cell, preserving key and member encounter order,
  and propagating codec address errors.

Code: `storage/CellGrouping.kt`

## Exception / Error Types

The function introduces no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.storage.StorageLayer
import edu.jhu.cobra.commons.graph.storage.edgeContents
import edu.jhu.cobra.commons.graph.storage.groupCells

val grouped = storage.edgeContents(edgeId, StorageLayer.ACTIVE)
    .orEmpty()
    .groupCells(
        familyKey,
        accept = { first, _ -> first in wantedOwners },
        keysOf = { first, cell -> cell.entries.map { first to it } },
    )
```
