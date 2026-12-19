# Metadata Counters Design

## Design Overview

- **Classes:** `MetadataCounters` (final class) in `edu.jhu.cobra.commons.graph.storage`, with the companion constant `LARGEST_COUNT`.
- **Relationships:** A `MetadataCounters` reads and writes the metadata entries of one `IStorage` through `getMeta` and `setMeta`, inside `IStorage.criticalSection`. `LARGEST_COUNT` is a `PropertyMergeLaw` that a graph declares for the entries the counters write.
- **Abstract:** None.
- **Exceptions:** `IllegalStateException` when counts are saved twice; `IllegalArgumentException` for a stored count that is not an `IntVal` (at the first read of the counter or inside the law); `ArithmeticException` when a count overflows `Long`.
- **Dependency roles:** Stateful numbering: `MetadataCounters`. Pure law: `LARGEST_COUNT`. `IntVal` of commons-value is the stored form of a count.

A caller that numbers its nodes or other items from 1 keeps one count in a metadata entry per scope: a root counter, and one counter for each scope that the caller names. The class holds no ID text, no scope format and no counter name: the caller passes the name of the root entry and a function from the root name and a scope to the name of that scope's entry, and builds its own text from the returned count. Algorithm steps and bounds: [Metadata counters](spec-metadata-counters.md).

## Class / Type Specifications

### `MetadataCounters(storage: IStorage, rootName: String, scopeName: (root: String, scope: String) -> String)`

- **Visibility:** Public final class.
- **Responsibility:** Number the items of one storage from 1 per counter, keep each count in a metadata entry, and let a caller undo the counts of one analysis.
- **State:** The root counter, opened when the object is made from the stored value of `rootName` (0 when absent); a map from scope to counter, filled at the first use of a scope; the counts saved by `saveCounts`, or none.
- **Lifetime:** One object per storage and root name, as long as the caller numbers. It is thread-safe through the critical section of the storage; two objects over one storage with one root name do not see each other's unsaved counts.

### `MetadataCounters.LARGEST_COUNT: PropertyMergeLaw`

- **Visibility:** Public constant of the companion.
- **Responsibility:** Merge the writers of one counter entry by the largest count.

## Function Specifications

### `next(scope: String? = null): Long`

- **Visibility:** Public.
- **Responsibility:** Return the next count of the counter of `scope`.
- **Behavior:** A null `scope` uses the root counter; another scope uses the counter whose entry is `scopeName(rootName, scope)`, opened at its first use from the stored value of that entry (0 when absent). When counts are saved and this counter is not yet in the saved counts, its current count is recorded there first. The count grows by one with `Math.incrementExact`, and the new count is written to the entry as an `IntVal`. One critical section, one lookup of the scope and one `setMeta` per call.
- **Output:** The new count, at least 1. **Errors:** `ArithmeticException` at overflow, `IllegalArgumentException` for a stored value that is no `IntVal`, and any error of `scopeName`.
- **Verification:** `MetadataCountersTest` covers the root counter, a scope counter, the first use from a stored value and the stored form.

### `saveCounts(): AutoCloseable`

- **Visibility:** Public.
- **Responsibility:** Let the caller restore the counts it changes after this call.
- **Behavior:** Starts recording the first count of each counter that `next` changes. Closing the result sets each recorded counter back to its recorded count and ends the saving. The restore changes the counts held in memory only: the caller discards the storage writes of the same period itself, so that the entries and the counts agree again. A count already saved before is not recorded again, so the counts are those at the first change.
- **Errors:** `IllegalStateException` with the message `Counts are already saved` when counts are already saved and not yet closed.
- **Verification:** `MetadataCountersTest` covers restore, a count that stays unchanged, the second save and a save after the close.

### `LARGEST_COUNT.merge(base, changes)`

- **Behavior:** The merged value is the largest of the stored count `base` and the largest `after` of the changes; changes without an `after` are skipped; with no count at all the result is null. A `base` that is the largest is returned as it is.
- **Errors:** `IllegalArgumentException` with the message `count is not an integer: <value>` for a `base` or an `after` that is no `IntVal`.
- **Verification:** `MetadataCountersTest` covers a writer above and below the stored count and a value that is no integer.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.storage.IStorage
import edu.jhu.cobra.commons.graph.storage.MetadataCounters

class Numbering(storage: IStorage, private val graphId: String) {
    private val counters = MetadataCounters(storage, "__${graphId}_counter__") { root, scope -> "$root:$scope" }

    fun next(scope: String? = null): String =
        "${graphId}_${scope?.plus('.') ?: ""}${counters.next(scope)}"
}
```
