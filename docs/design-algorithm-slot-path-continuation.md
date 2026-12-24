# Slot Path Continuation Design

## Design Overview

- **Classes:** No new class; `remaining` is a public inline extension on [SlotPath](design-algorithm-slot-path.md).
- **Relationships:** `remaining` builds slots with `position`, prepends them with `prependSlots`, advances along
  `SlotPath.next`, or validates the first slot's step with `step`.
- **Abstract:** None.
- **Exceptions:** Raises `IllegalStateException` on a mismatched step, `IllegalArgumentException` when more than one
  step is owed on a non-empty path, and `NoSuchElementException` when a first slot lacks an entry in `next`.
- **Dependency roles:** Kotlin collections and `SlotPath` only; slot and step types belong to the call site.

The function lives in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, beside
[Slot Path Design](design-algorithm-slot-path.md). Algorithm steps and bounds:
[Slot path continuation](spec-algorithm-slot-path-continuation.md).

## Function Specifications

### `SlotPath<T>.remaining(owed: List<S>, position: (Int, S) -> T, step: (T) -> S): List<SlotPath<T>>`

Code: `algorithm/SlotPathContinuation.kt`

- **Visibility:** Public inline extension; `T` is non-null, `S` is any type.
- **Responsibility:** Compute the slot paths that remain after consuming `owed` along a `SlotPath`.
- **Behavior:** Tests three cases in order:
  1. When `first` is null (including an empty `owed`), maps each step in `owed` with `position(index, item)` and
     returns `listOf(prependSlots(slots, this))`.
  2. When `owed` is empty, maps each successor of `first` in `next` to `copy(first = successor)` (a null successor
     yields the empty-start path).
  3. Otherwise, evaluates `owed.single()` and checks equality against `step(first)`, returning `listOf(this)`.
- **Input:** A finite slot path, a finite list of owed steps, a slot builder `position`, and a step reader `step`.
- **Output:** A list of remaining `SlotPath<T>` values.
- **Errors:** `IllegalArgumentException` when `first` is non-null and `owed` holds more than one step;
  `IllegalStateException` when `first` is non-null and the single owed step differs from `step(first)`;
  `NoSuchElementException` when `owed` is empty and a non-null `first` has no entry in `next`.
- **Verification:** `SlotPathContinuationTest` covers an empty start with two owed steps, an empty start with no owed
  step, advancing across two successors including null, matching one owed step, a mismatched step, and multiple owed
  steps on a non-empty start.

## Exception / Error Types

The declaration introduces no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.SlotPath
import edu.jhu.cobra.commons.graph.algorithm.remaining

data class StepSlot(val step: String, val index: Int)

val initial = SlotPath<StepSlot>().remaining(listOf("a", "b"), { i, s -> StepSlot(s, i) }, StepSlot::step)
check(initial.single().first == StepSlot("a", 0))
```
