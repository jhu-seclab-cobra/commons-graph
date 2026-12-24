# Replaying inputs over a set of states

## Design Overview

The public inline function in `edu.jhu.cobra.commons.graph.algorithm` uses Kotlin collections.
The caller supplies the step and owns its side effects. The function keeps no state between calls.

## Function Specifications

### `replayInputs(starting: Set<S>, inputs: List<I>, step: (S, I) -> Iterable<S>): Set<S>`

Code: `algorithm/StateReplay.kt`

Return the states reached from `starting` after applying `inputs` in list order.
For each input, call `step` once per current state in iteration order and consume its entire result
before the next call. A fresh `LinkedHashSet` preserves the first occurrence of each returned state
for the next input. Empty inputs return `starting` itself.

Use states with stable equality and hash codes. Leave the collections being iterated unchanged and
return a finite iterable from each call. See [steps and bounds](spec-algorithm-state-replay.md).

## Exception / Error Types

Exceptions from the step or iteration propagate to the caller. The function defines no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.replayInputs

val reached = replayInputs(setOf(0), listOf(1, 2)) { state, distance ->
    listOf(state + distance, state - distance)
}
check(reached.toList() == listOf(3, -1, 1, -3))
```
