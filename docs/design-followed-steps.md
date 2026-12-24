# Followed Steps Design

## Design Overview

- **Classes:** Public `FollowedSteps<R : Any, L, K>`.
- **Relationships:** None; the class stands alone and depends on no Graph, Storage or Label type.
- **Abstract:** None; the stored value type `R`, the label type `L`, the step key type `K` and the undo function are type
  and constructor parameters.
- **Exceptions:** No exception type of its own; an exception thrown by the caller's undo function propagates to `follow`.
- **Dependency roles:** `FollowedSteps` owns the followed value, the step stack, the identity position map, the label
  order and the undone counter. The caller owns its derived maps or sets, decoding an unfamiliar value, and reversing a
  step's derived state inside the undo function supplied at construction.

The class lives in `edu.jhu.cobra.commons.graph.index` in the core `commons-graph` module. It tracks a sequence of
immutable stored values by reference identity so a derived in-memory index can retain its state on a current value,
undo discarded writes back to an earlier value without rebuilding from scratch, and recognize an unfamiliar value. Its
steps and bounds: [Followed steps](spec-followed-steps.md).

## Class / Type Specifications

### `FollowedSteps<R : Any, L, K>`

Code: `index/FollowedSteps.kt`

- **Responsibility:** Track the currently followed stored value, the steps recorded since construction, the reference
  identity of each value a step replaced mapped to the step count before that step, the distinct labels in recording
  order, and the total count of undone steps.
- **Constructor:** `FollowedSteps(initial: R?, initialLabels: Iterable<L> = emptyList(), onUndo: (K) -> Unit = {})`.
  `initial` is the stored value followed at construction (`null` stands for an absent value). `initialLabels` seeds the
  label set in first-occurrence order; those labels are never removed by undo. `onUndo` is stored once at construction
  and called once per undone step, newest first, with that step's key.
- **State:** The currently followed value (`R?`), the step stack, an `IdentityHashMap<R?, Int>` from each replaced
  value to its pre-step stack size, a `LinkedHashSet<L>` of present labels, and the `undone` counter (`Long`).
- **Properties:**
  - `labels: Set<L>` -- unmodifiable view of the labels currently present, in recording order; reflects later `record`
    and `follow` calls without copying.
  - `undone: Long` -- total number of steps undone since construction; callers keeping derived views can compare this
    counter to detect a rollback.
- **Methods:**
  - `record(label: L, key: K, after: R?)` records one step whose replaced value is the currently followed value, adds
    `label` to `labels` when absent, records whether the step added it, and sets the followed value to `after`.
  - `follow(stored: R?): Boolean` checks whether `stored` is the currently followed value or a value replaced by an
    active step; on a hit it returns `true` after one reference comparison and allocates nothing; on a known replaced
    value it undoes every step after that position newest first, updates the followed value to `stored`, and returns
    `true`; on any other value it changes nothing and returns `false`.
- **Lifetime:** Lives as long as its owner; replaced values stay reachable while their step remains on the stack and
  are removed when undone.
- **Threading:** One owner calls every operation; the class holds no lock.

## Function Specifications

### `record(label: L, key: K, after: R?)`

- **Responsibility:** Append one step advancing the followed value to `after`.
- **Behavior:** Stores the current followed value in the identity position map at the current step count, pushes one
  step carrying the replaced value, `label`, `key`, and whether `label` was newly inserted into `labels`, and sets the
  followed value to `after`.
- **Precondition:** Stored values are never mutated in place, and `after` is not identical by reference (`===`) to the
  currently followed value or to any replaced value still on the stack.
- **Output:** None. **Errors:** None.

### `follow(stored: R?): Boolean`

- **Responsibility:** Synchronize the step log with the stored value `stored` by reference identity.
- **Guarantees after return:**
  - When `follow(stored)` returns `true`, the followed value is identical (`===`) to `stored`. Every step after the
    position of `stored` has been popped newest first, removed from the identity map, counted in `undone`, passed once
    to `onUndo`, and had its label removed from `labels` if and only if that step added it. The restored value remains current. Only values strictly after it cease to be followable.
  - When `follow(stored)` returns `false`, the followed value, step stack, identity map, `labels` and `undone` are
    unchanged and `onUndo` is not called.
- **Cost:** A hit (`stored === current`) performs one reference comparison, zero identity-map lookups, zero undo calls
  and zero allocations. A miss with a known position performs one reference comparison, one identity-map lookup and one
  visit per undone step. A miss with an unfamiliar value performs one reference comparison, one identity-map lookup and
  zero undo calls.

## Exception / Error Types

The class introduces no exception type. Every operation accepts `null` as a stored value. Any exception raised by
`onUndo` propagates directly to the caller of `follow`.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.index.FollowedSteps

val entries = HashSet<Pair<String, Int>>()
val steps = FollowedSteps<Any, String, Pair<String, Int>>(
    initial = null,
    onUndo = entries::remove,
)

val v1 = Any()
val v2 = Any()
entries.add("a" to 1)
steps.record("a", "a" to 1, v1)
entries.add("b" to 2)
steps.record("b", "b" to 2, v2)

check(steps.follow(v2))          // hit: one reference comparison, zero allocations
check(steps.follow(v1))          // undoes ("b" to 2); undone == 1L
check(steps.labels == setOf("a"))
check(!steps.follow(v2))         // forgotten after undo
```
