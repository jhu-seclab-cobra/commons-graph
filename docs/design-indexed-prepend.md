# Indexed Prepend Design

## Design Overview

- **Classes:** None; one public inline extension function `ContentAccess.prependIndexed`.
- **Relationships:** Uses `ContentAccess` for the write and the read, `PropertyKey` for the property name and the typed
  value, and `StorageLayer.ACTIVE`. It knows no index type: the caller's index enters as a Boolean and a record
  function. [Followed steps](design-followed-steps.md) is the index the caller usually passes.
- **Abstract:** None; the stored list type `R`, the list with the new entry and the record function are parameters.
- **Exceptions:** `IllegalStateException` when the ACTIVE layer holds no value after the write.
- **Dependency roles:** `prependIndexed` owns the order write, then one ACTIVE read, then record, and the choice of
  the read-back value as the one the index follows. The caller owns the list layout, the new list, the test whether
  the entry is recorded, the index and the storage critical section.

The function lives in `edu.jhu.cobra.commons.graph.storage`. A caller keeps one in-memory index per stored list and
adds entries one at a time. The index must follow the value the storage holds, which can differ from the value written.
Steps and counts: [Indexed prepend](spec-indexed-prepend.md).

## Function Specifications

### `ContentAccess.prependIndexed(id, key, alreadyRecorded, prepended, record): Boolean`

- **Responsibility:** Add one entry to the stored list `key` of edge `id` once, and record it against the stored value.
- **Parameters:** `id` is the edge storage id. `key` is the registered property of the list. `alreadyRecorded` tells
  whether the caller's index holds the entry. `prepended` builds the list with the entry added to the list the caller
  read. `record` takes the value the ACTIVE layer holds after the write.
- **Behavior:** When `alreadyRecorded`, it returns false and calls nothing else. Otherwise it calls `prepended` once,
  writes the result with one `setEdgeContents` call, reads the property in the ACTIVE layer once, and calls `record`
  with that value; it returns true.
- **Errors:** `IllegalStateException` (from `checkNotNull`) when the read returns no value; the write has happened and
  `record` is not called.
- **Threading:** A [GraphWrite](design-graph.md#graphwrite) is checked before the first read or early return. The caller holds the storage critical section; the function takes no lock and the inline lambdas run
  on the calling thread.

Code: `storage/IndexedPrepend.kt`
