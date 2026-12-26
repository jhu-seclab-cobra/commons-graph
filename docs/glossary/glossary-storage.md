# Glossary — Storage

Layered Storage: the composition of an immutable Frozen layer and a mutable Active layer behind one storage contract.

---

## Logical rows

### Storage origin
- **Definition:** The identity shared by Storage instances in which each logical row number denotes the same row.
- **Example:** A row read through `StorageAccess` and through its underlying `LayeredStorageImpl` → one Storage origin.
- **Source:** `storage/StorageOrigin.kt` `StorageOrigin`; `storage/IStorage.kt` `IStorage`; `IGraph.kt` `NodeIdentity`

## Layered Storage

### Layered Storage
- **Definition:** A Storage that combines read-only saved data with writable changes in one view for phase-based analysis.
- **Example:** Add Nodes `a` and `b`, delete `b`, then freeze. The Frozen layer contains only `a` and the Active layer is empty.
- **Source:** `storage/LayeredStorageImpl.kt` `LayeredStorageImpl`; `docs/design-storage.md` LayeredStorageImpl

### Frozen layer
- **Definition:** The immutable layer of a Layered Storage that holds saved entities and their properties independently of the physical identifier layout.
- **Example:** A Layered Storage that added nodes `a` and `b` and then froze → the layer holding `a` and `b`.
- **Source:** `docs/design-storage-access.md` Typed adjacency and frozen arrays; `storage/FrozenLayer.kt` `FrozenLayer`

### Active layer
- **Definition:** The writable layer of Layered Storage that holds new rows, promoted Nodes, Edge edits and deletion markers under the layer selection rules.
- **Example:** After a write to `p` on frozen Node `a`, reads of `a` use its complete promoted row in the Active layer.
- **Source:** `storage/ActiveLayer.kt` `ActiveLayer`; `storage/LayeredStorageImpl.kt` `clearActiveLayer`

### Freeze
- **Definition:** The operation of a Layered Storage that merges the Frozen layer and the Active layer into a new Frozen layer and resets the Active layer, so that exactly one Frozen layer remains.
- **Example:** An Active layer holding node `c` over a Frozen layer holding `a` → a new Frozen layer holding `a` and `c`, and an empty Active layer.
- **Source:** `storage/LayeredStorageImpl.kt` `freeze`

## Structural Access

### Tag group
- **Definition:** The string a storage's constructor-fixed pure function assigns to an immutable complete edge tag for directional adjacency selection.
- **Example:** `tagGroup = { it.substringBefore('@') }` maps `write@1` and `write@2` to `write`.
- **Source:** `storage/IStorage.kt` `tagGroup`; `docs/design-storage.md` IStorage

### Read scope
- **Definition:** The guarded lifetime during which a reader can borrow one consistent Storage view.
- **Example:** `reader.read(action)` → the action may consume a borrowed cell reader; that reader expires when the action returns.
- **Source:** `docs/design-storage.md` Typed storage capabilities

### Compressed sparse row (CSR)
- **Definition:** An adjacency representation grouping a node's incident edge identifiers into contiguous ranges addressed by offsets.
- **Example:** Offsets `[0,2,2]` and edges `[e1,e2]` → the first node has two selected edges and the second has none.
- **Source:** `docs/design-storage-access.md` Typed adjacency and frozen arrays
- **Literature:** [@graphflow2021, sec. 4.1.1] — borrowed

## Buffers and suppliers

### Write buffer
- **Definition:** A scope that collects Graph writes until commit, discard or hold.
- **Example:** A property update after `openBuffer()` belongs to the open buffer.
- **Source:** `storage/WriteBuffer.kt` `WriteBuffer`

### Held buffer
- **Definition:** An outermost Write buffer awaiting publication or release.
- **Example:** After `hold()`, a new Node can be visible before its Edges are published.
- **Source:** `storage/WriteBuffer.kt` `HoldableBuffer`

### Writer of a key
- **Definition:** A Held buffer that wrote a property or metadata key directly or through committed children.
- **Example:** When a child writes `p` and commits into `b`, the writer of `p` is `b` once held.
- **Source:** `storage/GroupImage.kt` `GroupImage`

### Publication group
- **Definition:** A set of Held buffers checked together before any of their changes are applied.
- **Example:** Two buffers submitted together for publication form one group.
- **Source:** `docs/spec-publication.md`

### Property family
- **Definition:** An anchor property and the properties with a given member prefix on one Edge tag.
- **Example:** For tag `t`, anchor `keys` and prefix `v.`, the family includes `keys` and `v.a`.
- **Source:** `storage/EdgePropertyFamilies.kt` `EdgePropertyFamilies`

### Tombstone
- **Definition:** A deletion marker in the Active layer that hides a frozen entity.
- **Example:** Deleting frozen Edge `e` leaves a marker that hides `e` until the Active layer is cleared or frozen.
- **Source:** `docs/model.md` Layered Storage lifecycle

### Property row
- **Definition:** The named property values of one entity.
- **Example:** A Node with only `p = 1` has a row containing that single binding.
- **Source:** `docs/design-storage.md` `IStorage`

### Adjacency list
- **Definition:** The incident Edges of one Node in a specified direction.
- **Example:** For `a → b` and `c → a`, the outgoing list of `a` contains only `a → b`.
- **Source:** `docs/design-storage-access.md` Typed adjacency and frozen arrays

### Snapshot
- **Definition:** A selection fixed at a specified read boundary, with membership alone or both membership and values fixed.
- **Example:** `getLabeledEdges` fixes carrier membership during selection without copying Edge properties.
- **Source:** `poset/PosetTrait.kt` `getLabeledEdges`

### Buffer run
- **Definition:** A record that pairs a Write buffer with an optional owner and an optional side tag.
- **Example:** A side buffer kept with tag `t` → a run with no owner and tag `t`.
- **Source:** `storage/BufferRun.kt` `BufferRun`

### Buffer runs
- **Definition:** The sequence of buffers a caller keeps across nested bodies and side writes for later retirement.
- **Example:** A nested body completes and a side write is kept → the sequence includes the nested buffer followed by the tagged buffer.
- **Source:** `storage/BufferRuns.kt` `BufferRuns`; `storage/RetireWithRoots.kt` `retireWithRoots`

### Publication guard
- **Definition:** A check on whether a caller may discard buffers after a publication attempt.
- **Example:** A merge conflict before any write, confirmed by the caller → `canDiscard` becomes `true`.
- **Source:** `storage/PublicationGuard.kt` `PublicationGuard`

### Observed reads
- **Definition:** Reads that report the write buffers supplying a value or identity when an observer and an interpretation view are available.
- **Example:** A lookup misses and buffer `b` allocated the Node → the observer receives `b` before the image is read.
- **Source:** `storage/ObservedReads.kt` `ObservedReads`, `observedReads`; `storage/ObservedImages.kt` `lookupNode`, `captureEdge`, `withoutKeys`

## Fields and cells

### Counted pair field
- **Definition:** A stored list of ordered text pairs with a count for each occurrence.
- **Example:** Pair `(a, b)` with count `0` → the stored entry is `[a, b]`.
- **Source:** `storage/CountedPairField.kt` `CountedPairField`

### Cell coordinates
- **Definition:** The ordered text components of a cell address encoded after a fixed prefix with a length for each component.
- **Example:** Prefix `p` and components `a, bc` → property name `p1:a2:bc`.
- **Source:** `storage/CellCoordinates.kt` `CellCoordinates`

### Cell selection
- **Definition:** A read of an indexed family that checks a cell’s payload key against its address.
- **Example:** Cell named for `a` with payload key `b` → selection rejects the cell.
- **Source:** `storage/CellSelection.kt` `CellSelection`

### Indexed prepend
- **Definition:** An update that adds an entry at the front of a stored list and records the resulting active value in a membership index.
- **Example:** New entry `x` and active list `[y]` with no other changes → the index follows `[x, y]`.
- **Source:** `storage/IndexedPrepend.kt` `prependIndexed`

### Cell publication
- **Definition:** A write of a changed cell together with the supplied membership anchor when the cell is new.
- **Example:** A missing cell and a supplied anchor → one update writes both.
- **Source:** `storage/CellPublication.kt` `publishCell`

### Cell grouping
- **Definition:** A mapping from keys derived from accepted cells to their distinct second address components in encounter order.
- **Example:** Accepted cells `(a, x)` and `(b, x)` both yield key `k` → the group for `k` contains `x` once.
- **Source:** `storage/CellGrouping.kt` `groupCells`; [Cell grouping design](../design-storage-cell-grouping.md)

## Metadata and cached results

### Indexed roots
- **Definition:** Root Nodes numbered from zero with metadata for each number’s identifier and path and a separate mapping from paths to numbers.
- **Example:** The first root has ID `r` and path `p` → number `0` identifies `r` and its path `p`.
- **Source:** `storage/IndexedRoots.kt` `IndexedRoots`

### Metadata counters
- **Definition:** A root count and counts by scope that number items from one in Storage metadata.
- **Example:** A fresh counter for scope `s` → the first two numbers are `1` and `2`.
- **Source:** `storage/MetadataCounters.kt` `MetadataCounters`

### Metadata sequence
- **Definition:** An identifier sequence that formats successive counts from zero and records the next count in Storage metadata.
- **Example:** Formatter `n` followed by the count and no stored count → the first ID is `n0`.
- **Source:** `storage/MetadataSequence.kt` `MetadataSequence`

### Revert-aware cache
- **Definition:** A store of read results that retains values after completion on revertible Storage and clears them on restart or revert.
- **Example:** After completion on revertible Storage, a second read of `k` reuses a non-null result until restart or revert.
- **Source:** `storage/RevertAwareCache.kt` `RevertAwareCache`

### Graph cache directory
- **Definition:** A directory holding a Storage export whose replacement and recovery use a shared file lock.
- **Example:** An export published at `graphs/g` → readers under the lock find the export at `graphs/g`.
- **Source:** `storage/nio/GraphCacheDirectory.kt` `GraphCacheDirectory`

### Stage
- **Definition:** A temporary sibling directory holding the files of a Storage export before publication.
- **Example:** A new export for `g` under construction → its files are written to a stage beside `g`.
- **Source:** `storage/nio/GraphCacheDirectory.kt` `publish`
