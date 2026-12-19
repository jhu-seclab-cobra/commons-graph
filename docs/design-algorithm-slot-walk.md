# Slot Walk Design

## Design Overview

- **Classes:** Public class `SlotWalk<V, K, S>` holds the queue and the visited set of one walk; no other class.
- **Relationships:** A `SlotWalk` reads the successors of a [slot path](design-algorithm-slot-path.md) and calls the
  functions the caller passes; the caller owns every read, request and open read.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type.
- **Dependency roles:** `SlotPath` gives the successors of a slot; the caller picks the value type, the key of a
  value and the slot type, and passes the read and the delivery as functions.

The class lives in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, beside the
functions of [Graph algorithm design](design-algorithm.md). It needs no Graph, Storage or Node ID: a value is any
object the caller reads, and a slot is any non-null value with stable equality and hash code. Algorithm steps and
bounds: [Slot walk](spec-algorithm-slot-walk.md).

## Class / Type Specifications

### `SlotWalk<V, K, S : Any>(path: SlotPath<S>, keyOf: (V) -> K)`

- **Visibility:** Public final class; `V` and `K` are any type, `S` is non-null.
- **Responsibility:** Read each distinct pair of a value and a slot once, in first-in first-out order, and split the
  values a read found into those at the end of the path and those that continue.
- **State:** The path, the key function, a queue of pairs not yet removed and the set of pairs read.
- **Invariants:** A pair is read at its first removal and never after; a pair offered again is dropped when it is
  removed. A read can offer pairs while the walk drains.
- **Lifetime:** One walk per call site; the queue and the set are released with the object. Not safe for concurrent
  use.

## Function Specifications

### `offer(value: V, slot: S)`

- **Visibility:** Public.
- **Responsibility:** Put one pair at the end of the queue.
- **Behavior:** Adds the pair without a read and without a visited check; the check happens when the pair is removed.
- **Errors:** None.
- **Verification:** `SlotWalkTest` covers a pair offered twice and the first-in first-out order.

### `advance(values: Iterable<V>, slot: S?, deliver: (V) -> Unit)`

- **Visibility:** Public inline; `deliver` is inlined at the call site. It reads the successors through an internal
  function marked `@PublishedApi`.
- **Responsibility:** Follow the successors of a slot for the values a read found there.
- **Behavior:** For each value in order and for each successor of the slot in the order of its successor set, call
  `deliver(value)` at a null successor and `offer(value, successor)` at another one. A null slot stands for the end of
  an empty path and delivers every value once.
- **Input:** The values and the slot of one read. The caller passes the start slot (`SlotPath.first`) for the values
  of the first read, which it makes before it drains the walk.
- **Output:** None; every effect goes through `deliver` and the queue.
- **Errors:** `NoSuchElementException` for a slot with no entry in the successor map of the path.
- **Verification:** `SlotWalkTest` covers a value delivered at a null successor, a value found at no slot, a position
  with several successors and a slot with no entry.

### `drain(read: (V, S) -> Unit)`

- **Visibility:** Public.
- **Responsibility:** Run the walk until the queue is empty.
- **Behavior:** Remove the first pair, compute the key of its value and, when the pair of that key and its slot was
  not read, mark it and call `read(value, slot)`. `read` is where the caller queries storage, registers open reads and
  calls `advance`.
- **Input:** A read that calls `advance` for each result and changes the walk only through `offer` and `advance`.
- **Output:** None.
- **Errors:** An exception of `read` or of `keyOf` reaches the caller unchanged and leaves the queue as it is.
- **Verification:** `SlotWalkTest` covers an empty queue, a pair offered twice and a read that feeds the queue.

## Exception / Error Types

The class introduces no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.SlotPath
import edu.jhu.cobra.commons.graph.algorithm.SlotWalk

val path = SlotPath("a", mapOf("a" to setOf("b"), "b" to setOf<String?>(null)))
val walk = SlotWalk<String, String, String>(path) { it }
val found = mutableListOf<String>()
walk.advance(listOf("x"), path.first) { found += it }
walk.drain { value, slot -> walk.advance(listOf("$value!"), slot) { found += it } }
check(found == listOf("x!!"))
```

The first `advance` queues `x` at `a`; the read of `x` at `a` finds `x!`, which is queued at `b`; the read of `x!` at
`b` finds `x!!`, which reaches the end edge.
