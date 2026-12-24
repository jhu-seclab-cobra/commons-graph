# Cell Selection Design

## Design Overview

- **Classes:** Public `CellSelection<T : Any, K : Any>` with the nested public `Failures`.
- **Relationships:** Reads through `ContentReads` and checks the payloads of one `IndexedPropertyKey`. It uses the
  canonical name that its caller supplies for a key; [Cell address](design-cell-address.md) can build that name.
- **Abstract:** None; the key of a payload, the canonical name of a key and the failure messages are constructor
  parameters.
- **Exceptions:** `IllegalStateException` for every failure it reports.
- **Dependency roles:** `CellSelection` owns the read counts and the checks of the selected payload and of a family row.
  The caller owns the key type, the canonical name, the words of the messages and the membership anchor, which it reads
  with its own index.

The class lives in `edu.jhu.cobra.commons.graph.storage`. One edge holds many cells of one indexed family, each at the
property name of its key, and an anchor that lists the keys. A caller selects one cell, or takes all cells of the edge
and checks them against the anchor. Steps and read counts: [Cell selection](spec-cell-selection.md).

## Class / Type Specifications

### `CellSelection<T : Any, K : Any>`

- **Responsibility:** Select the cell of one key and validate the cells of one edge row.
- **Constructor:** `CellSelection(family, keyOf, nameOf, failures)`. `family` is the registered family. `keyOf` gives
  the key a payload records. `nameOf` gives the canonical property name of a key. `failures` holds the messages.
- **State:** None beyond the constructor values; no mutable state.
- **Threading:** The caller holds whatever lock the reads need; the class adds none.

Code: `storage/CellSelection.kt`

### `CellSelection.Failures(keyMismatch, nameMismatch, membershipMismatch)`

- **Responsibility:** The messages of the failures of `select`, `collect` and `complete`.

## Function Specifications

### `select(access: ContentReads, id: Int, key: K, layer: StorageLayer): T?`

- **Responsibility:** The payload of the cell of `key` in `layer`, or null when the cell is absent.
- **Behavior:** One `getEdgeContent` read at `nameOf(key)`; no read of the row or of the anchor.
- **Errors:** `IllegalStateException(keyMismatch)` when the payload records another key.

### `row(access: ContentReads, id: Int, layer: StorageLayer): ContentMap`

- **Responsibility:** The properties of edge `id` in `layer`, with an ACTIVE row limited to the properties whose own
  ACTIVE read returns content.
- **Behavior:** One row read; in ACTIVE one more point read per listed property.

### `collect(row: ContentMap, read: (T) -> V): Map<K, V>`

- **Responsibility:** The cells of `row` by key, in the order of the row; a property whose name does not start with
  the member prefix of `family` is skipped.
- **Behavior:** One decode of the payload and one `nameOf` call per cell.
- **Errors:** `IllegalStateException(nameMismatch)` when a cell name differs from `nameOf` of the key its payload
  records.

### `complete(access: ContentReads, id: Int, layer: StorageLayer, read: (T) -> V, members: () -> Set<K>): Map<K, V>`

- **Responsibility:** `collect` of `row`, with its keys equal to the anchor.
- **Behavior:** `members` is called once, after the cells are collected.
- **Errors:** `IllegalStateException(membershipMismatch)` when the keys differ from `members()`; the failures of
  `collect`.

## Exception / Error Types

- `IllegalStateException` reports stored cells that contradict their names or the anchor; the stored data is wrong, not
  the call.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.storage.CellSelection

val cells = CellSelection(
    family = owners,                       // an IndexedPropertyKey<Owner>
    keyOf = Owner::id,
    nameOf = { id -> "owner:${id.length}:$id" },
    failures = CellSelection.Failures("Owner of another id", "Owner name differs from its id", "Owners differ from anchor"),
)
val one = cells.select(reads, edgeId, "o1", StorageLayer.ACTIVE)
val all = cells.complete(reads, edgeId, StorageLayer.VISIBLE, read = { it }, members = { anchorIds() })
```
