# Three-Valued Reachability Design

## Design Overview

- **Classes:** None; the function keeps its state in locals of one call.
- **Relationships:** Built on `hasPositivePathTo` of [Positive-length search](design-positive-search.md): the search, its order and its start rule are that function's; this function adds the third answer.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type.
- **Dependency roles:** `hasPositivePathTo` holds the queue and the marks; caller functions supply the neighbors, the goal test and the incompleteness test.

The function lives in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, in the file `ThreeValuedReach.kt`. It names no Graph, Storage or Node ID type: the state type `N` is a type parameter and serves as its own key. Steps and bounds: [Three-valued reachability](spec-algorithm-three-valued-reach.md).

## Function Specifications

### `reachesOrUnknown(start: N, neighbors: (N) -> Iterable<N>, isGoal: (N) -> Boolean, isIncomplete: (N) -> Boolean): Boolean?` <a id="reachesorunknown"></a>

Code: `algorithm/ThreeValuedReach.kt`

- **Visibility:** Public `inline`; it calls only Kotlin standard library declarations and a public function of the package. The three function parameters are inlined into the caller.
- **Responsibility:** Answer `true` when a path of at least one step reaches a goal, and otherwise tell a definite miss (`false`) from a miss that an incomplete state leaves open (`null`).
- **Behavior:** `isIncomplete(start)` is asked first. The search then is `hasPositivePathTo(start, neighbors)` with the match test `isGoal(next) || (isIncomplete(next) marks the search open and gives false)`. A found goal returns `true`; otherwise an open search returns `null` and any other returns `false`.
- **Input:** A finite structure; `N` has stable equality and hash code. `isGoal` and `isIncomplete` return the same answer for a state whenever they are asked.
- **Output:** `true`, `null` or `false` as above. The start is a goal only when a path of positive length returns to it.
- **Cost:** As `hasPositivePathTo`, plus one `isIncomplete` call for the start and one per distinct neighbor that is not a goal.
- **Errors:** None for the documented input; an exception of a caller function reaches the caller unchanged.
- **Verification:** `ThreeValuedReachTest` covers a reached goal, a goal behind an incomplete state, an open miss through an incomplete start and an incomplete neighbor, a definite miss and a cycle.

## Exception / Error Types

The function introduces no exception type.

## Caller Example

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.reachesOrUnknown

val next = mapOf(0 to listOf(1), 1 to listOf(2))
check(reachesOrUnknown(0, { next[it].orEmpty() }, { it == 2 }, { false }) == true)
check(reachesOrUnknown(0, { next[it].orEmpty() }, { it == 7 }, { it == 2 }) == null)
check(reachesOrUnknown(0, { next[it].orEmpty() }, { it == 7 }, { false }) == false)
```
