# Revert-Aware Result Cache Design

Algorithm: [Revert-aware result cache](spec-storage-revert-cache.md). Storage contract: [Storage design](design-storage.md#irevertiblestorage).

## Design Overview

- **Classes**: `RevertAwareCache<K, V>`
- **Relationships**: `RevertAwareCache` holds a loader supplied by its caller and, when the storage it is given is an `IRevertibleStorage`, registers one `RevertListener` on it
- **Abstract**: none; the key type `K`, the result type `V` and the loader are type and function parameters
- **Exceptions**: none of its own; an exception of the loader propagates to the caller of `get` and keeps nothing for that key
- **Dependency roles**: Helper: `RevertAwareCache` owns the kept results and the completion mark. The caller owns the loader and decides when a run begins and completes.

The cache serves a caller that reads keyed results derived from a storage and wants to reuse them only while they cannot have changed. A non-null result on revertible Storage is reusable after its run completes, until the next run begins or the storage reverts. The cache carries no domain name, domain type or field of any consumer.

## Class / Type Specifications

### RevertAwareCache

**Responsibility:** Before completion or on non-revertible Storage every read loads. After completion on revertible Storage the cache reuses non-null results. A null result is loaded again on the next read. Restart or revert clears the cache and completion mark. The cache is not thread-safe.

**State:** the completion mark, the map of kept results, and whether the given storage is an `IRevertibleStorage`.

**Constructor:** `RevertAwareCache(storage: Any?, load: (K) -> V)`. `storage` is any object; the cache subscribes with `addRevertListener` only when it is an `IRevertibleStorage`, and the storage holds that listener for its own lifetime. A `null` or non-revertible storage makes a cache that never keeps a result.

| Method | Behavior | Input | Output | Errors |
|--------|----------|-------|--------|--------|
| `get` | With the completion mark, reuse a non-null result or load and store the value. Without the mark, load without keeping. | `key: K` | `V` | the loader's own |
| `restart` | Drops the kept results and clears the completion mark. | -- | -- | -- |
| `complete` | Sets the completion mark when the storage is revertible; leaves it clear otherwise. | -- | -- | -- |

The loader runs once per miss and once per read before `complete`, and never on a hit. A hit allocates and calls nothing beyond the map lookup.

Code: `storage/RevertAwareCache.kt`

A revert listener calls `restart`. The storage invokes it inside its critical section; it reads and writes only the cache.

## Exception / Error Types

The cache raises none. A loader exception leaves the key unkept and the kept results of other keys unchanged.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.storage.LayeredStorageImpl
import edu.jhu.cobra.commons.graph.storage.RevertAwareCache

val storage = LayeredStorageImpl()
val lengths = RevertAwareCache<String, Int>(storage) { name -> name.length }

lengths["abc"]         // loads: the run is not complete
lengths.complete()
lengths["abc"]         // loads and keeps
lengths["abc"]         // hit: the loader is not called
storage.atomic { storage.clearActiveLayer() }
lengths["abc"]         // loads: the revert dropped the kept result and the mark
lengths.restart()      // the next run begins; the mark is already clear
```

## Open Gaps

- Does a consumer with several threads reading one cache need a concurrent variant? The current class is single-threaded and no consumer asks for more.
