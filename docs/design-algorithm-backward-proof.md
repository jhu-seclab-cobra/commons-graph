# Backward Proof Design

## Design Overview

- **Classes:** None; the function keeps its state in locals of one call.
- **Relationships:** Independent of the searches of [Closures](design-closures.md) and [Positive-length search](design-positive-search.md). Those answer whether a match exists and may stop at the first; this function proves a condition on every path and stops at the first failure. It keeps no cache: a caller that proves the same start more than once memoizes the answer itself.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type.
- **Dependency roles:** Kotlin collections hold the stack and the seen set; caller functions supply the goal test, the point check, the predecessors and the budget.

The function lives in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, in the file `BackwardProof.kt`. It names no Graph, Storage or Node ID type: the point type `P` is a type parameter and serves as its own key. Steps and bounds: [Backward proof](spec-algorithm-backward-proof.md).

## Function Specifications

### `provesBackwardToGoal(start: P, isGoal: (P) -> Boolean, admit: (P) -> Boolean, predecessors: (P) -> List<P>?, spend: () -> Boolean): Boolean` <a id="provesbackwardtogoal"></a>

Code: `algorithm/BackwardProof.kt`

- **Visibility:** Public `inline`; it calls only Kotlin standard library declarations, so the explicit API mode accepts it. The four function parameters are inlined into the caller.
- **Responsibility:** Prove that every point reachable backward from `start` passes the caller's check, that no path ends open, and that a goal point was reached, within the budget `spend` meters.
- **Behavior:** A stack starts with `start` and gives its newest point first. A point seen before is skipped. A new point is marked, then `spend` runs, then `admit`; a `false` from either returns `false`. A point that `isGoal` accepts ends its path and its predecessors are not asked. Any other point gets `predecessors`: null returns `false`, otherwise the list is pushed in order, so its last point is taken first. An empty list ends the path without a goal. An empty stack returns whether a goal point was reached.
- **Input:** A finite structure; `P` has stable equality and hash code. `predecessors` returns null for an open end; a caller whose open end is an empty list or a rejected predecessor returns null itself.
- **Output:** The Boolean.
- **Cost:** At most one `spend` and one `admit` per distinct point, one `predecessors` call per admitted point that is not a goal, one insertion into the seen set per distinct point, and one push per predecessor returned.
- **Errors:** None for the documented input; an exception of a caller function reaches the caller unchanged.
- **Verification:** `BackwardProofTest` covers a holding proof, a point that fails the check, an open end, a proof without a goal, a goal that expands nothing, a point reached twice that is spent once and an exhausted budget.

## Exception / Error Types

The function introduces no exception type.

## Caller Example

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.provesBackwardToGoal

val before = mapOf(3 to listOf(1, 2), 1 to listOf(0), 2 to listOf(0))
var budget = 10
check(provesBackwardToGoal(3, { it == 0 }, { true }, { before[it] }, { budget-- > 0 }))
check(!provesBackwardToGoal(3, { it == 0 }, { it != 2 }, { before[it] }, { true }))
```
