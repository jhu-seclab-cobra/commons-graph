# Ordered snapshots by point

## Design Overview

The public types `SnapshotLog` and `Snapshot` belong to `edu.jhu.cobra.commons.graph`
in `commons-graph`. Each log owns its records and lock. The caller supplies the key
function and determines the lifetime of the log. See the [recording steps](spec-snapshot-log.md).

## Class / Type Specifications

### `Snapshot<L, I>(label: L, values: List<I>)`

This data class holds the label and the ordered keys of an observation.
Both fields participate in equality. The log supplies an immutable list.

### `SnapshotLog<P : Any, L : Any, I : Any, V>(idOf: (V) -> I)`

Code: `SnapshotLog.kt`

Each instance keeps a hash map from points to insertion-ordered sets of snapshots.
Points, labels and keys must have stable equality and hash codes. The key function
must leave the input and log unchanged. Both methods synchronize on the instance.

- `record(point: P, label: L, values: List<V>): Unit` copies keys from a list
  that remains stable during the call. It retains the first occurrence of each
  snapshot at the given point.
- `snapshots(point: P): List<Snapshot<L, I>>` returns a separate list in recording
  order, empty for an unknown point. Reads share the immutable key lists.

## Exception / Error Types

A failure of `idOf` propagates before insertion.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.Snapshot
import edu.jhu.cobra.commons.graph.SnapshotLog

val log = SnapshotLog<String, String, Int, String>(String::length)
log.record("p", "left", listOf("a", "bb"))
check(log.snapshots("p") == listOf(Snapshot("left", listOf(1, 2))))
```
