# Grouped Edge Read Design

## Design Overview

- **Functions:** Public inline extension `IStorage.readEdgesInGroups` in `edu.jhu.cobra.commons.graph.storage` (file `GroupedEdgeRead.kt`).
- **Relationships:** Inspects [`IStorage.tagGroup`](design-storage-access.md#istorage) by object identity (`===`) and delegates edge reading to caller-supplied lambdas; holds no Graph or Storage state.
- **Abstract:** None.
- **Exceptions:** None of its own; whatever the invoked read lambda raises.
- **Dependency roles:** Helper beside `IStorage.kt` and `ExactOutgoingRead.kt` that selects between an indexed tag-group read and a filtered full read.

The function carries no tag grammar of any application: the caller supplies the expected [Tag group](glossary/glossary-storage.md#tag-group) function, the selected group names, the tag extractor, and both read lambdas. Steps and bounds: [Grouped edge read](spec-grouped-edge-read.md).

## Function Specifications

### `IStorage.readEdgesInGroups(expectedTagGroup, groups, tagOf, readIndexed, readAll, filterIndexed)`

- **Visibility:** Public `inline`.
- **Responsibility:** Select `readIndexed()` when `tagGroup === expectedTagGroup` and `readAll()` otherwise; return the sequence directly when indexed and `filterIndexed` is `false`, or filter it lazily by `expectedTagGroup(tagOf(edge)) in groups`.
- **Parameters:**
  - `expectedTagGroup`: `noinline (String) -> String` compared by reference identity against `IStorage.tagGroup` and used for fallback or post-index filtering.
  - `groups`: `Set<String>` of accepted tag groups.
  - `tagOf`: `crossinline (E) -> String` extracting an edge's complete tag when filtering runs.
  - `readIndexed`: `() -> Sequence<E>` reading edges through the storage's tag-group index.
  - `readAll`: `() -> Sequence<E>` reading all incident edges for fallback filtering.
  - `filterIndexed`: `Boolean = false`; when `true`, filters the indexed sequence by the same group predicate.
- **Returns:** `Sequence<E>` in the encounter order of the chosen read.
- **Verification:** `GroupedEdgeReadTest` checks identity match, mismatch (default identity and distinct equal lambda), order preservation, single read invocation, and `filterIndexed = true`.

Code: `storage/GroupedEdgeRead.kt`

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.storage.NativeStorageImpl
import edu.jhu.cobra.commons.graph.storage.readEdgesInGroups

val groupOf: (String) -> String = { it.substringBefore('@') }
val storage = NativeStorageImpl(tagGroup = groupOf)
val selected =
    storage.readEdgesInGroups(
        expectedTagGroup = groupOf,
        groups = setOf("write"),
        tagOf = { it },
        readIndexed = { sequenceOf("write@1") },
        readAll = { sequenceOf("write@1", "read@1") },
    )
check(selected.toList() == listOf("write@1"))
```
