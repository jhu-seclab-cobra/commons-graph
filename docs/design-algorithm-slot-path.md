# Slot Path Design

## Design Overview

Code: `algorithm/SlotPath.kt`

- **Classes:** Public data class `SlotPath<T>` holds one path; no other class.
- **Relationships:** `prependSlots` and `concatenateSlots` each read their arguments and return a new `SlotPath`.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type.
- **Dependency roles:** Kotlin collections hold the start and the successor sets; the caller chooses the slot type.

The declarations live in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, beside the
functions of [Graph algorithm design](design-algorithm.md). They need no Graph, Storage, Node ID or map of nodes: a
slot is any non-null value with stable equality and hash code that the caller picks, such as a field name, a
position or a record of both. The caller also decides where a path stops by putting the end edge among the
successors. Algorithm steps and bounds: [Slot path](spec-algorithm-slot-path.md).

## Class / Type Specifications

### `SlotPath<T : Any>(first: T? = null, next: Map<T, Set<T?>> = emptyMap())`

- **Visibility:** Public data class; `T` is non-null.
- **Responsibility:** Hold a finite path through slots as a start and a map from each slot to its successors.
- **State:** `first` is the slot the path starts at. `next` maps a slot to the slots that may follow it. A null
  successor is the end edge: the path may stop after the slot. A null `first` is the empty path.
- **Invariants:** None are checked. Equal slots are one slot, so their successors form one set. A slot that
  occurs among the successors need not be a key of `next`; it then has no successor and no end edge.
- **Lifetime:** The class holds the map and sets it was given and changes none of them; the functions below copy the
  map, build a new set for each slot they change and share the other sets with their arguments.

## Function Specifications

### `prependSlots(slots: List<T>, suffix: SlotPath<T>): SlotPath<T>`

- **Visibility:** Public.
- **Responsibility:** Put a list of slots before a path, each slot followed by the next one and the last one by the
  start of `suffix`.
- **Behavior:** Take the slots from last to first. Each slot adds the current start to its own successors, keeping
  the successors it already has in `suffix`, and becomes the current start. No slot gives an equal path with a
  copied map.
- **Input:** A finite list and a path; the caller changes neither during the call.
- **Output:** A path that starts at the first slot, or at the start of `suffix` when the list is empty. When
  `suffix` is empty, the last slot gets the end edge.
- **Errors:** None for the documented input.
- **Verification:** `SlotPathTest` covers prepending to the empty path and prepending a slot the path holds.

### `concatenateSlots(prefix: SlotPath<T>, suffix: SlotPath<T>): SlotPath<T>`

- **Visibility:** Public.
- **Responsibility:** Join two paths so that the second continues wherever the first stops.
- **Behavior:** An empty `prefix` returns `suffix` itself. Otherwise each end edge of `prefix` is replaced by the
  start of `suffix`, which is the end edge again when `suffix` is empty. Then the successors of `suffix` are added to
  those of `prefix`; slots equal in both paths take the union of their successors, which closes a cycle when
  `suffix` leads back to a slot of `prefix`.
- **Input:** Two finite paths; the caller changes neither during the call.
- **Output:** A path that starts at the start of `prefix`.
- **Errors:** None for the documented input.
- **Verification:** `SlotPathTest` covers an empty prefix, the end edge leading to the suffix and a suffix that
  repeats a slot of the prefix.

## Exception / Error Types

The declarations introduce no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.SlotPath
import edu.jhu.cobra.commons.graph.algorithm.concatenateSlots
import edu.jhu.cobra.commons.graph.algorithm.prependSlots

val prefix = prependSlots(listOf("a", "b"), SlotPath())
val suffix = prependSlots(listOf("a", "c"), SlotPath())
val path = concatenateSlots(prefix, suffix)
check(path.first == "a")
check(path.next == mapOf("a" to setOf("b", "c"), "b" to setOf("a"), "c" to setOf<String?>(null)))
```

The path starts at `a`. After `a` it goes to `b` or `c`; after `b` it returns to `a`; after `c` it may stop.
