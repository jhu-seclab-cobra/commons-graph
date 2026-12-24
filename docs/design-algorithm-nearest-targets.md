# Nearest Targets Design

## Design Overview

- **Classes:** One public class, `NearestTargets<N>`, built only by `nearestTargets`; it holds the successor map and the distance map and is not changed after construction.
- **Relationships:** `nearestTargets` is independent of the other functions of the package. `forEachBreadthFirst` ([walk](design-algorithm-walk.md)) starts from one key and gives each item once; the search here starts from many targets at once, follows edges backward and keeps a distance and a first successor per node, which the walk does not keep.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type; an exception of a caller function reaches the caller.
- **Dependency roles:** Kotlin collections hold the queue and the two maps; the caller supplies the targets, the nodes that lead to a node, and the projection of a node and of a target into a step.

The declarations live in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, file `NearestTargets.kt`. They name no Graph, Storage or Node ID type: the node type `N` and the step type `S` are type parameters. The step type is the caller's, so a caller that reports a path of source locations, labels or nodes gives its own projection and equality. Steps and bounds: [Nearest targets](spec-algorithm-nearest-targets.md).

## Function Specifications

### `nearestTargets(targets: Iterable<N>, incoming: (N) -> Iterable<N>): NearestTargets<N>`

Code: `algorithm/NearestTargets.kt`

- **Visibility:** Public.
- **Responsibility:** Compute the distance and the first shortest successor of every node that reaches a target.
- **Behavior:** Each target is stored as its own successor at distance 0 and queued in the order given. The queue is read from its front; for each node, each node of `incoming(node)` that has no successor yet gets the node as its successor and the node's distance plus one, and is queued.
- **Input:** A finite structure; `N` has stable equality and hash code. The caller filters the targets to the nodes of its own node set, since a target that has no entry in `incoming` is still a target.
- **Output:** A `NearestTargets` object. Distances are the smallest number of edges to any target; the successor of a node is the node of the queue that reached it first, so among shortest paths the one through the earlier node of the queue and the earlier entry of `incoming` wins.
- **Cost:** Allocate two maps and a queue. For non-null nodes, enqueue each target occurrence and each newly discovered non-target once and call `incoming` once per removal.
- **Errors:** None for the documented input.
- **Verification:** `NearestTargetsTest` covers a diamond with two shortest paths and a second target, and the number and order of `incoming` calls against a hand count.

### `NearestTargets<N>.contains(node: N): Boolean` and `distanceOf(node: N): Int?`

- **Visibility:** Public; `contains` is an operator.
- **Responsibility:** Tell whether a node reaches a target, and how far its nearest target is.
- **Behavior:** `contains` is true for a target and for each node the search reached. `distanceOf` returns its distance, or null for a node the search did not reach.
- **Verification:** `NearestTargetsTest` covers a reached node, a target and a node that reaches none.

### `NearestTargets<N>.steps(from: N, head: S?, project: (N) -> S?, terminal: (N) -> S?): List<S>`

- **Visibility:** Public; `S` is non-null.
- **Responsibility:** Follow the successors from a node to its target and return the projected steps.
- **Behavior:** A node that reaches no target gives an empty list, `head` included. Otherwise `head` is appended, then for each node on the path from `from` to the target `project(node)` is appended, and `terminal(target)` is appended after the target. A null step is skipped, and a step equal to the last step already in the list is dropped, whatever step it was.
- **Input:** `project` and `terminal` are called once per node on the path and once for the target; `S` has an equality that tells which neighbouring steps are one.
- **Output:** The steps in path order.
- **Cost:** One successor lookup per node on the path; the list is the only collection allocated.
- **Errors:** None for the documented input.
- **Verification:** `NearestTargetsTest` covers a path, a target that is the start, a node that reaches no target, and a head, projection and terminal that equal their neighbours.

## Exception / Error Types

The declarations introduce no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.nearestTargets

val incoming = mapOf(3 to listOf(1, 2), 1 to listOf(0), 2 to listOf(0))
val nearest = nearestTargets(listOf(3)) { incoming[it].orEmpty() }
check(nearest.distanceOf(0) == 2)
check(nearest.steps(0, head = null, project = { "n$it" }, terminal = { null }) == listOf("n0", "n1", "n3"))
```
