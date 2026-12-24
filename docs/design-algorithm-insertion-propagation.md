# Propagating an insertion to readers

## Design Overview

The public function in `commons-graph`, package `edu.jhu.cobra.commons.graph.algorithm`,
owns one queue for the duration of the call. The caller supplies the membership test and update
as one operation and supplies the readers. A caller that needs a separate record for each delivering
reader can use [tagged stops](design-algorithm-tagged-stops.md).

## Function Specifications

### `propagateInsertion(start: S, insertIfAbsent: (S) -> Boolean, readers: (S) -> Sequence<S>): Unit`

Code: `algorithm/InsertionPropagation.kt`

- **Responsibility** — Deliver one member through a finite graph of readers.
- **Behavior** — Attempt insertion at the start and then once per queued reader in first-in first-out order.
  Read the readers once after each successful insertion. See [steps and bounds](spec-algorithm-insertion-propagation.md).
- **Input** — `insertIfAbsent` adds the member when absent and returns true exactly on that change.
  Membership persists during the call. Each `readers` sequence is finite and ordered.
- **Output** — The caller observes the insertions through its own state.
- **Verification** — `InsertionPropagationTest` checks attempt order and reader scans on repeated visits and at the start.

## Exception / Error Types

Callback and iteration exceptions reach the caller. Earlier insertions remain in effect.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.propagateInsertion

val members = mapOf("a" to mutableSetOf<Int>(), "b" to mutableSetOf<Int>())
propagateInsertion(
    start = "a",
    insertIfAbsent = { members.getValue(it).add(7) },
    readers = { if (it == "a") sequenceOf("b") else emptySequence() },
)
check(7 in members.getValue("b"))
```
