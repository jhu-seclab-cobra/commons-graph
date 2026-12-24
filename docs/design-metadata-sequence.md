# Metadata Sequence Design

## Design Overview

- **Classes:** `MetadataSequence` (final class) in `edu.jhu.cobra.commons.graph.storage`, with the companion constant `LARGEST_COUNT`.
- **Relationships:** A `MetadataSequence` reads and writes one metadata entry of one `IStorage` through `getMeta` and `setMeta`, inside `IStorage.criticalSection`. It sits beside [MetadataCounters](design-metadata-counters.md): the counters number from 1 and return the count, the sequence numbers from 0 and returns a text. `LARGEST_COUNT` is the law of the counters, so one law covers both kinds of entry.
- **Abstract:** None.
- **Exceptions:** `ArithmeticException` when the count overflows `Long`; an exception of `format` propagates.
- **Dependency roles:** Stateful numbering: `MetadataSequence`. Text of a count: the `format` function of the caller. `IntVal` of commons-value is the stored form of the count.

A caller that needs an ID stream with its own text, apart from the node counts, keeps one count in a metadata entry. Each instance retains the metadata key and formatting function supplied by the caller. Algorithm steps and bounds: [Metadata sequence](spec-metadata-sequence.md).

## Class / Type Specifications

### `MetadataSequence(storage: IStorage, key: String, format: (Long) -> String)`

- **Visibility:** Public final class.
- **Responsibility:** Issue the texts `format(0)`, `format(1)`, ... of one storage, keep the next count in the entry `key`, and let a caller undo the count of one analysis together with the counts of `MetadataCounters`.
- **State:** The count in memory, read from the entry when the object is made (0 when absent or not an `IntVal`).
- **Lifetime:** One object per storage and key, as long as the caller issues. Thread-safe through the critical section of the storage.

Code: `storage/MetadataSequence.kt`

## Function Specifications

### `next(): String`

- **Behavior:** Takes `format(count)`, increases the count with `Math.incrementExact` and writes the new count to the entry as an `IntVal`, in one critical section. Later calls use the count in memory, never the entry.
- **Output:** The text. **Errors:** `ArithmeticException` at overflow.
- **Verification:** `MetadataSequenceTest` covers the first text, the stored value and the single read.

### `saveCount(other: AutoCloseable? = null): AutoCloseable`

- **Behavior:** Records the count in memory. Closing the result sets the count back to the record and then closes `other`, so the result of `MetadataCounters.saveCounts` restores with it. The close restores memory only; the caller discards the storage writes of the same period.
- **Verification:** `MetadataSequenceTest` covers the restore with the counters.

## Caller Examples

```kotlin
val names = MetadataSequence(storage, "stretch_counter") { "s$it" }
val saved = names.saveCount(counters.saveCounts())
```
