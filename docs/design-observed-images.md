# Observed Images Design

Algorithm: [Observed images specification](spec-observed-images.md). Supplied reads: [Storage design](design-storage.md). Observing reads: [Buffer scope design](design-storage-buffer-scope.md).

## Design Overview

- **Types:** `ObservedReads` and `observedReads` (`ObservedReads.kt`), the internal readers `PlainReads` and `SuppliedStorageReads`, and the functions `lookupNode`, `captureEdge` and `withoutKeys` (`ObservedImages.kt`), in `edu.jhu.cobra.commons.graph.storage`.
- **Relationships:** `observedReads` selects `SuppliedStorageReads` over `InterpretationStorage.supplied` when an observer is given and the storage has an interpretation view, and `PlainReads` over the storage otherwise. `SuppliedStorageReads` applies `Supplied.observed` to each supplied value. The three image functions call `ObservedReads` and nothing else.
- **Abstract:** `ObservedReads` is the interface a caller implements by delegation (`by`) when it adds reads of its own. It has two implementations, both internal.
- **Exceptions:** None of its own. A read of a missing entity throws what the storage throws.
- **Dependency roles:** A reader of node and edge images that must report which buffers its values came from. It carries no image type, no tag set and no reserved key: the caller supplies the lookup, the tag test, the reserved keys, the endpoint resolution and the image constructor.

Code: `storage/ObservedImages.kt`, `storage/PlainReads.kt`, `storage/SuppliedStorageReads.kt`

## Type Specifications

### `ObservedReads`

- **`identity(id)`:** Reports the buffer that allocated node `id` when one did. A plain read reports nothing.
- **`nodeContents(id)`, `edgeContents(id)`, `edgeStructure(id)`:** The admitted properties and the structure, each with its suppliers reported.
- **`incoming(id, groups)`, `outgoing(id, groups)`:** The edges of the tag groups `groups`, or of every group when `groups` is null.
- **`exactOutgoing(source, kinds, key)`:** The supplied exact outgoing read with its suppliers reported; null for plain reads, so the caller reads the storage's exact adjacency itself.
- **Cost:** One storage read and at most one observer call per call.

Code: `storage/ObservedReads.kt`

### `observedReads(storage, observe)`

- Returns plain reads when `observe` is null or `storage.interpretation` is null, supplied reads reporting to `observe` otherwise. It allocates one reader and keeps no state.

### `ObservedReads.lookupNode(id, found, read)`

- `inline`. Returns `found()` when it is not null with no read. Otherwise calls `identity(id)` and then `read()`, once.

### `ObservedReads.captureEdge(id, acceptTag, reserved, resolveSource, resolveTarget, image)`

- `inline`. Builds the image of edge `id` (spec: Edge Image). It returns null when `acceptTag` refuses the tag, after the structure read and no other read.

### `ContentMap.withoutKeys(reserved)`

- A mutable copy of the contents without `reserved`. Its cost is one pass over the contents.

## Caller Example

```kotlin
val reads = observedReads(graph.storage) { suppliers -> record(suppliers) }
val node = reads.lookupNode(id, { cache[id] }) { Image(reads.nodeContents(id).withoutKeys(RESERVED)) }
val edge = reads.captureEdge(id, { it == TAG }, RESERVED, ::nodeOf, ::nodeOf) { s, t, tag, map ->
    EdgeImage(s, t, tag, map)
}
```
