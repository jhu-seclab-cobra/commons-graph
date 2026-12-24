# Backward Targets Design

## Design Overview

- **Classes:** None; `backwardTargets` is a standalone function.
- **Relationships:** Function in `edu.jhu.cobra.commons.graph.algorithm`, file `BackwardTargets.kt`, beside the functions of [Graph algorithm design](design-algorithm.md). It reads no graph or storage and calls only the key and start functions of the caller.
- **Abstract:** None.
- **Exceptions:** None of its own; an exception of a caller function propagates.
- **Dependency roles:** A hash map from key to the largest jump start holds the one pass over the jumps.

A body has jumps (statements that name a target by a key) and targets (statements a jump names). A target is backward when a jump with its key starts after the target does, so control that follows the jump returns to it. The function decides this for every target of one body without comparing any two statements. Steps and bounds: [Backward targets](spec-algorithm-backward-targets.md).

## Function Specifications

### `backwardTargets(jumps: Iterable<S>, targets: Iterable<S>, jumpKey: (S) -> K, targetKey: (S) -> K, offset: (S) -> Long): List<Boolean>` <a id="backwardtargets"></a>

Code: `algorithm/BackwardTargets.kt`

- **Visibility:** Public; `K` has stable equality and hash code.
- **Responsibility:** Mark each target for which the largest start of the jumps of its key is greater than its start.
- **Behavior:** Reads the jumps once into the largest start of each key, then answers each target in the order of `targets`. The comparison is strict, a start equal to the target's start does not mark it, and a key no jump has gives false.
- **Parameters:** `jumpKey`, the key a jump names; `targetKey`, the key a target answers to; `offset`, the start of a jump or a target.
- **Output:** One Boolean for each target, in the order of `targets`.
- **Cost:** Call `jumpKey` and `offset` once per jump and `targetKey` once per target. Call `offset` on a target only if its key occurs among the jumps. Keep one map entry per distinct jump key.
- **Errors:** None of its own.
- **Verification:** `BackwardTargetsTest` covers a target before, after and at the start of a jump, a key with no jump, several jumps of one key, several targets of one key, and a body of 5,000 targets and 5,000 jumps.

## Caller Examples

```kotlin
val marks = backwardTargets(gotos, labels, jumpKey = ::labelName, targetKey = ::labelName, offset = ::codeStart)
val backwardLabels = labels.filterIndexed { index, _ -> marks[index] }
```
