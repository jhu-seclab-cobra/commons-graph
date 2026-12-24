# Captured History Design

## Design Overview

- **Classes:** Public abstract `SingleLabelHistory<L : Any, E>` and the public function `replayByLabel`.
- **Relationships:** Both work over `StoredTreeLink` and `prepend` of commons-value, the persistent list of trees that
  shares earlier trees on every prepend. Neither depends on a Graph, Storage or Label type.
- **Abstract:** `SingleLabelHistory` is abstract; a subclass supplies the label and the root from its own validated
  producers.
- **Exceptions:** `replayByLabel` throws `IllegalStateException` with a message the caller supplies. No exception type
  of its own.
- **Dependency roles:** The library owns the replay order, the grouping, the repeated-pair check, the equality of two
  histories and the order of their entries. The caller owns the record shape, the validation and capture of an entry,
  the rule that a history holds one label, and when to prepend.

The declarations live in `edu.jhu.cobra.commons.graph.index` in the core `commons-graph` module. A caller stores a
history of recorded inputs as a persistent list of trees, newest first, and needs two derived views: the inputs of each
label in recording order, from a decoded stored value, and a typed root that holds the entries of one label with equality
by entry order. Their steps and bounds: [Captured history](spec-captured-history.md).

## Class / Type Specifications

### `SingleLabelHistory<L : Any, E>`

Code: `index/SingleLabelHistory.kt`

- **Responsibility:** Hold one label and the root of a nonempty persistent history of entries, and compare two
  histories by label and by entries in recording order.
- **Constructor:** `SingleLabelHistory(label: L, trees: StoredTreeLink<E>)`; the caller guarantees that the entries
  belong to `label`, are captured and are never changed.
- **State:** The label and the root, both immutable.
- **Properties:**
  - `label` and `trees` return the constructor arguments.
  - `newest: E` returns the entry of the first tree's root, the most recently recorded entry, without a traversal.
- **Methods:**
  - `entries(): List<E>` returns a fresh unmodifiable list of the entries oldest first; it visits every entry once.
  - `equals` holds for the same object, or for another `SingleLabelHistory` with an equal label and equal entries in
    the same order; the tree shape is not compared. `hashCode` combines the label and the entry list.
- **Lifetime:** Lives as long as a reference to it or to a history that shares its trees.
- **Threading:** Immutable; any thread may use it when the entries are immutable.

### `replayByLabel`

Code: `index/HistoryReplay.kt`

`StoredTreeLink<Pair<L, I>>?.replayByLabel(repeated: (L, I) -> String): Map<L, List<I>>` replays the pairs of a history
oldest first and returns the inputs of each label in recording order. A null history is an empty history.

## Function Specifications

### `replayByLabel(repeated)`

- **Responsibility:** Group the inputs of a history by label and reject a history that records one pair twice.
- **Guarantees after return:** Each label of the history is a key, in the order of its oldest pair; its list holds the
  inputs of that label oldest first; no pair occurs twice.
- **Errors:** A pair that an older entry already holds fails with `IllegalStateException` whose message is
  `repeated(label, input)`.
- **Cost:** One traversal of the history, one set insertion and one list append per entry, and one `repeated` call only
  on failure.

## Exception / Error Types

`replayByLabel` throws `IllegalStateException` with the caller's message for a repeated pair. `SingleLabelHistory`
throws nothing of its own.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.index.SingleLabelHistory
import edu.jhu.cobra.commons.graph.index.replayByLabel
import edu.jhu.cobra.commons.value.StoredTreeLink
import edu.jhu.cobra.commons.value.prepend

class Notes(label: String, trees: StoredTreeLink<Int>) : SingleLabelHistory<String, Int>(label, trees)

var root: StoredTreeLink<Pair<String, Int>>? = null
for (pair in listOf("a" to 1, "b" to 2, "a" to 3)) root = root.prepend(pair)
val grouped = root.replayByLabel { label, input -> "$label records $input twice" }
check(grouped == mapOf("a" to listOf(1, 3), "b" to listOf(2)))

var numbers: StoredTreeLink<Int>? = null
for (number in listOf(1, 3)) numbers = numbers.prepend(number)
val notes = Notes("a", checkNotNull(numbers))
check(notes.entries() == listOf(1, 3) && notes.newest == 3)
```
