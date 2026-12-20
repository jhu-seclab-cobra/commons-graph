# Glossary — Storage

Layered Storage: the composition of an immutable Frozen layer and a mutable Active layer behind one storage contract.

---

## Layered Storage

### Layered Storage
- **Definition:** A Storage that combines read-only saved data with writable changes in one view for phase-based analysis.
- **Example:** A `LayeredStorageImpl` after one `freeze` → one Frozen layer holding every entity added so far and an empty Active layer.
- **Source:** `storage/LayeredStorageImpl.kt` `LayeredStorageImpl`; `docs/design-storage.md` LayeredStorageImpl

### Frozen layer
- **Definition:** The immutable layer of a Layered Storage that holds saved entities and their properties independently of the physical identifier layout.
- **Example:** A Layered Storage that added nodes `a` and `b` and then froze → the layer holding `a` and `b`.
- **Source:** `docs/design-storage-access.md` Typed adjacency and frozen arrays; `storage/FrozenLayer.kt` `FrozenLayer`

### Active layer
- **Definition:** The mutable layer of a Layered Storage that receives every write, records edits and deletions of frozen entities, and lets a read fall through to the Frozen layer for what it does not hold.
- **Example:** A frozen node `a` whose property `p` is set after the freeze → the Active layer holds the edit of `p`; a read of another property of `a` falls through to the Frozen layer.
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

### Buffer run
- **Definition:** An uninterrupted sequence of writes by one owner in a single write buffer.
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
- **Example:** Two reads of `k` after completion on revertible Storage → the second reuses the first result until a revert or restart.
- **Source:** `storage/RevertAwareCache.kt` `RevertAwareCache`

### Graph cache directory
- **Definition:** A directory holding a Storage export whose replacement and recovery use a shared file lock.
- **Example:** An export published at `graphs/g` → readers under the lock find the export at `graphs/g`.
- **Source:** `storage/nio/GraphCacheDirectory.kt` `GraphCacheDirectory`

### Stage
- **Definition:** A temporary sibling directory holding the files of a Storage export before publication.
- **Example:** A new export for `g` under construction → its files are written to a stage beside `g`.
- **Source:** `storage/nio/GraphCacheDirectory.kt` `publish`
