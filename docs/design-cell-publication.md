# Cell Publication Design

## Design Overview

- **Classes:** None; one public extension function `ContentAccess.publishCell`.
- **Relationships:** Uses `ContentAccess` and `IndexedPropertyKey` and `PropertyValue` for the cell and the anchor. It
  knows no index type: the caller's index entry is a type parameter that three functions pass along. The cell name can
  come from [Cell address](design-cell-address.md) and the cell can be read back with
  [Cell selection](design-cell-selection.md).
- **Abstract:** None; the root type `T` and the index entry type `M` are type parameters.
- **Exceptions:** `IllegalStateException` for an invalid context, and an exception of a caller function or of the storage propagates, and a failure of a
  call before the write leaves the storage unchanged.
- **Dependency roles:** `publishCell` owns the order read, prepare, write, follow-up, record, the rule that an unchanged
  root writes nothing, and the one-call write of a new cell with its anchor. The caller owns the preparation of the root,
  the index and its entry, the new anchor members, the follow-up and the storage critical section.

The function lives in `edu.jhu.cobra.commons.graph.storage`. One edge holds many cells of one indexed family and an
anchor property that lists their keys. Steps and counts: [Cell publication](spec-cell-publication.md).

## Function Specifications

### `ContentAccess.publishCell(id, family, cell, membership, prepare, record, anchor, onNewCell)`

- **Responsibility:** Write the new root of one cell when it changed, with its anchor when the cell is new.
- **Parameters:** `family` is the registered family; its name is the anchor property. `cell` is the property name of the
  cell. `membership` gives the index entry for the stored root. `prepare` gives the new root from the stored root and the
  entry, and returns the stored instance when nothing changes. `record` takes the entry and the root written. `anchor`
  gives the new members from the old ones; null writes no anchor. `onNewCell` runs after the write of a new cell; null
  runs nothing.
- **Behavior:** Reads the cell in the ACTIVE layer once. Calls `membership`, then `prepare`, once each. Returns when the
  prepared root is the stored instance. Otherwise writes the cell in one `setEdgeContents` call, with the anchor in the
  same call when the cell was absent and `anchor` is given; the anchor members are read in the ACTIVE layer, and only
  then. Then runs `onNewCell` for an absent cell and calls `record`.
- **Errors:** An expired context raises `IllegalStateException`.
- **Threading:** A [GraphWrite](design-graph.md#graphwrite) is checked before the first read or early return. The caller holds the storage critical section; the function takes no lock.

Code: `storage/CellPublication.kt`
