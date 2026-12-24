# Reverse Incidence Index Design

## Design Overview

- **Classes:** Public `ReverseIncidenceIndex<D, K>`.
- **Relationships:** None; the class stands alone and depends on no Graph, Storage or Label type.
- **Abstract:** None.
- **Exceptions:** No exception type.
- **Dependency roles:** Data holder with the update operations: `ReverseIncidenceIndex`. Callers own the keys, the
  meaning of a dependency and when to record, mark and take.

The class lives in `edu.jhu.cobra.commons.graph.index` in the core `commons-graph` module. A dependent is a key whose
last computation read a set of dependencies, for example a node whose result read other nodes. The index answers which
dependents a change to one dependency affects. Its steps and bounds: [Reverse incidence index](spec-reverse-incidence.md).

## Class / Type Specifications

### `ReverseIncidenceIndex<D, K>`

Code: `index/ReverseIncidenceIndex.kt`

- **Responsibility:** Keep, per dependent, the dependencies its last record read and, per dependency, the dependents
  that hold it, the two directions in step; keep the marks of the dependents a change affected.
- **State:** The record of each dependent (a set of dependencies, kept by reference), the dependents of each dependency
  (hash sets), the marks (a set in marking order) and the counters `visits`, `insertions` and `removals`.
- **Methods:**
  - `record(dependent, dependencies)` replaces the record of `dependent` and clears its mark. An empty set leaves the
    dependent with no record.
  - `drop(dependent)` removes the record and the mark; a dependency left with no dependent leaves the index.
  - `dependentsOf(dependency)` returns the dependents that hold `dependency`, as a view of the index state.
  - `mark(dependency)` marks every dependent that holds `dependency`.
  - `markDependent(dependent)` marks `dependent` when it has a record.
  - `take(selected)` removes and returns the marks that `selected` accepts, in marking order.
- **Lifetime:** The index lives as long as its owner; a record lives until the next `record` or `drop` of its dependent.
- **Threading:** One owner calls every operation; the class holds no lock.

## Function Specifications

### `record(dependent: D, dependencies: Set<K>)`

- **Responsibility:** Replace the record of one dependent.
- **Behavior:** Drop the earlier record and mark of `dependent`; when `dependencies` is not empty, keep it and add
  `dependent` to the dependents of each element. `insertions` grows by the size of `dependencies`.
- **Input:** `dependencies` is not changed by the caller while recorded.
- **Output:** None. **Errors:** None.

### `drop(dependent: D)`

- **Responsibility:** Remove one dependent from the index.
- **Behavior:** Remove its mark and its record; remove it from the dependents of each recorded dependency and delete a
  dependency whose dependents become empty. `removals` grows by the size of the removed record.
- **Output:** None. **Errors:** None; a dependent with no record is a no-op.

### `dependentsOf(dependency: K): Set<D>`

- **Responsibility:** Answer which dependents a change to `dependency` affects.
- **Output:** The dependents holding `dependency`; the empty set when none does. The set changes with the next `record`
  or `drop`, so the caller copies it to keep it.

### `mark(dependency: K)` and `markDependent(dependent: D)`

- **Responsibility:** Mark the affected dependents.
- **Behavior:** `mark` appends each dependent of `dependency` to the marks; a dependent already marked keeps its
  position, and `visits` grows by one per dependent examined, marked or not. `markDependent` appends `dependent` when it
  has a record and does not change `visits`.

### `take(selected: (D) -> Boolean): List<D>`

- **Responsibility:** Hand out the marks a caller handles now.
- **Behavior:** Remove each marked dependent that `selected` accepts and return them in marking order; the other marks
  stay. An unmarked dependent is never returned.

## Exception / Error Types

The class introduces no exception type; every operation accepts any key, a dependent or dependency with no record
included.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.index.ReverseIncidenceIndex

val index = ReverseIncidenceIndex<String, Int>()
index.record("a", setOf(1, 2))
index.record("b", setOf(2))
index.mark(2)
check(index.take { it == "a" } == listOf("a"))
check(index.dependentsOf(2) == setOf("a", "b"))
index.record("a", setOf(3))
check(index.dependentsOf(2) == setOf("b"))
index.drop("b")
check(index.dependentsOf(2).isEmpty())
```
