# Storage property families

## Design Overview

- **Classes:** public `EdgePropertyFamilies` and `LayeredEdgeReads`; internal `ActiveLayer` and `LayerStack` consume the declaration.
- **Relationships:** `LayeredStorageImpl` owns one nullable declaration and supplies a stable accessor to both internal layers.
- **Exceptions:** [Binding and cell errors](#exception--error-types) distinguish invalid arguments, invalid access state and missing Edges.
- **Dependency roles:** The caller declares the family; Storage owns its binding and layer selection.

## Class / Type Specifications

### EdgePropertyFamilies

`EdgePropertyFamilies(edgeTag: String, memberPrefix: String, anchorName: String)` is an immutable declaration with no stored list, callback, registry or mutable member. `NONE` is null. A property belongs to the family when its edge has `edgeTag` and its name equals `anchorName` or starts with `memberPrefix`.

Code: `storage/EdgePropertyFamilies.kt`

### LayeredEdgeReads

`propertyFamilies: EdgePropertyFamilies?` exposes the bound declaration. `getEdgeProperty(id: Int, name: String, layer: StorageLayer): IValue?` reads one selected property; `hasActiveEdgeProperty(id: Int, name: String): Boolean` distinguishes an explicit null edit from no edit. Constructor overloads configure the same slot; they do not allocate separate declarations.

`LayerReads` adds `getEdgeProperties(id, layer)`, the whole row of one layer. `edgeRow` and `edgeProperty` read any storage and treat a storage without layers as holding every edge in its active layer and none in its frozen one. The baseline of a write (`writeTargetEdgeContent`) is the active layer for a family member and ordinary sparse visibility otherwise. `labelsOf` decodes the labels a row holds under `LABELS_KEY`.

Code: `storage/LayerReads.kt`

## Function Specifications

`IStorage.bindPropertyFamilies(families: EdgePropertyFamilies): Unit` binds a declaration during construction, before or after import, without inspecting or migrating rows. Flat stores inherit its no-op default; forwarding stores delegate it. `LayeredStorageImpl` binds under its write lock: an absent declaration is assigned, an equal tuple succeeds without mutation, and an unequal tuple fails without changing Storage. Freeze, clear and revert retain the declaration; a separate Storage instance binds independently.

`EdgePropertyFamilies?.anchor(tag: String, name: String): String?` classifies a property, returning its family anchor or null. Classification compares one tag, anchor and prefix, with string work bounded by the addressed key and declaration lengths; binding compares one fixed tuple independent of Graph size.

The [model](model.md#property-families-in-layered-storage) owns family visibility. `ActiveLayer.composePromotedCaptured` composes admitted whole-row content for reads and Freeze without encoding compatibility values: while copying frozen properties, omit family members whose anchor has an explicit active edit, then apply every explicit active edit, null removals included. Other properties retain sparse fallback. Capturing the declaration once adds classification work per visited property; no per-edge, per-label, per-write or per-buffer registration state is retained.

### Typed indexed families

A registered indexed `PropertyKey<T>` owns a private primitive pair-key directory of immutable cells. `CellReader<T>` borrows access within the [read scope](design-storage.md#typed-storage-capabilities), selects one cell without cloning the directory, and rejects use after scope exit. Only immutable selected `T` may escape. The writer captures each changed payload once and updates cells and labels atomically under the storage guard. Legacy names project this one family, without an independent decoded cache.

The first active write to a frozen call family starts with an empty label set and empty input collection, never seeded from the frozen payload. Frozen label `L` with input `n7` and active label `L2` with input `n9` expose only the active family: `L2` cannot inherit frozen input `n7`. Later active writes retain earlier active cells; revert restores the complete frozen family. Layer selection applies to labels and inputs together in named/cell reads, whole-row reads and Freeze. Caller schemas own call-specific policy; storage provides atomic family mechanics.

Typed labels use one immutable sorted distinct primitive-ID set; membership uses binary search and union visits both sets. Inserting one member copies existing identifiers around the insertion position found by binary search.

A separate immutable primitive-ID array retains the caller's membership encounter order and contains exactly the same identifiers. Assignment records the supplied order; a newly present member is appended and removal retains the order of remaining members. `CellReader.members` and compatibility membership values follow this array, independent of dictionary allocation on other entities. Order metadata and its maintenance allocations belong to the complete layout measurement.

Cells do not become thousands of property names or a copied directory per write. Full compatibility snapshots enumerate requested cells and payloads. A cell update includes new-payload capture and any label union; the whole family update is not constant-time.

`StorageReadScope.edgeCells(id, key, layer)` borrows a `CellReader<T>` for the selected image. An absent family yields empty membership and `null` on lookup. [Registered fields](design-storage-fields.md#storageschema-and-propertykey) define schema registration and capture.

## Exception / Error Types

`bindPropertyFamilies` throws `IllegalStateException` for an unequal rebind and preserves the declaration and data. `getEdgeProperty` returns null for an absent selected property; `hasActiveEdgeProperty` remains true for an explicit null edit.

- `IllegalArgumentException` rejects a cell write with a mismatched Edge tag or payload type and a scalar write with an indexed key. Codec validation failures propagate before publication.
- `IllegalStateException` reports an unavailable schema, an incompatible key or stored family, or use of a reader outside its [read scope](design-storage-capabilities.md#read-scope), on another thread or after closure.
- `EntityNotExistException` reports a cell write to a missing or tombstoned Edge.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.storage.EdgePropertyFamilies
import edu.jhu.cobra.commons.graph.storage.LayeredStorageImpl

val storage = LayeredStorageImpl()
storage.bindPropertyFamilies(EdgePropertyFamilies("call", "p_", "labels"))
check(storage.propertyFamilies?.anchorName == "labels")
```

Register an `IndexedPropertyKey` before constructing schema storage, write its labels/cells through the guarded writer, and select one immutable payload through `edgeCells(entity,key,layer)` inside a read scope. A reader used after scope exit fails; the selected payload remains valid.

## Open Gaps

[Typed storage implementation](design-gaps-storage.md#typed-storage-implementation) tracks the remaining physical layout, lifetime and acceptance requirements.
