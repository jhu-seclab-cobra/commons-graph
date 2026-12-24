# Adding a member to a stored set

## Design Overview

The public extension `addMember` in `edu.jhu.cobra.commons.graph.storage` of `commons-graph` uses the [critical section](design-storage-concurrency.md#storage-critical-section) of `IStorage`. Callbacks own the stored representation. The extension owns the [membership checks and union](spec-set-addition.md#steps).

## Function Specifications

### `IStorage.addMember(member: V, read: () -> Set<V>?, write: (Set<V>) -> Unit): Boolean`

- **Input** — `read` returns a stable snapshot of the set or `null` for absence. `write` replaces that same set and must leave it unchanged on failure. Members must have stable equality and hash codes.
- **Concurrency** — Concurrent callers must use thread-safe Storage and serialize changes through that Storage's critical section. The first read must be safe outside the section.
- **Behavior** — An existing member needs no critical section. A miss requires a second read inside the section before any write.
- **Output** — The call returns `true` only when it wrote the union. Either read finding the member gives `false`.

Code: `storage/SetAddition.kt`

## Exception / Error Types

Exceptions from either callback propagate. The extension never mutates a set returned by `read` and cannot undo side effects of `write`.

## Caller Examples

```kotlin
val storage = NativeConcurStorageImpl()
val added = storage.addMember(
    StrVal("blue"),
    read = { (storage.getMeta("colors") as SetVal?)?.core },
    write = { colors -> storage.setMeta("colors", SetVal(colors)) },
)
check(added)
```
