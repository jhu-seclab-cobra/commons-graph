# Control Dependence Design

## Design Overview

- **Classes:** Private `ControlDependenceWalk`; it is not part of the public interface.
- **Relationships:** One `controlDependence` call creates one walk whose state belongs to that call. The walk calls
  [`tarjanScc` and `immediateDominators`](design-algorithm.md) and keeps no state after the call.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type.
- **Dependency roles:** Kotlin collections describe the flow graph; `NodeID` identifies nodes. The caller supplies a
  projection of a node and a choice of the exit representative of a component. No function names a graph object,
  label or storage type.

The function lives in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, beside
`tarjanScc` and `immediateDominators`. It accepts the successor lists of a flow graph as `Map<NodeID, List<NodeID>>`
in which every node is a key. A language-specific caller keeps the choice of the successors, the node a copy stands
for and the node that stands for a component on its side. Algorithm steps and bounds:
[Control dependence](spec-algorithm-control-dependence.md).

## Class / Type Specifications

### `ControlDependenceWalk` (private)

- **Responsibility:** Own the state of one `controlDependence` call.
- **State:** The input successor lists, the exit, the projection and the exit representative callback.
- **Methods:** `run` returns the pairs; private methods add the edges into the exit, walk the post-dominator tree from
  a target up to a stop node, reverse a graph and collect the nodes reachable from a start.
- **Lifetime:** The graph with the added edges belongs to the call and is not retained by the returned list.

## Function Specifications

### `controlDependence(successors: Map<NodeID, List<NodeID>>, exit: NodeID, project: (NodeID) -> NodeID, exitRepresentative: (Set<NodeID>) -> NodeID): List<Pair<NodeID, NodeID>>` <a id="controldependence"></a>

Code: `algorithm/ControlDependence.kt`

- **Visibility:** Public.
- **Responsibility:** Compute control dependence using the Dominator tree of the reversed graph rooted at exit.
- **Behavior:** Adds an edge into `exit` from each node other than `exit` with no successor, and from the node
  `exitRepresentative` chooses in each strongly connected component that reaches no exit and that no edge leaves.
  Computes `immediateDominators(exit, reverse)` of the result. For each decision with at least two targets, builds one
  path per target up to the immediate post-dominator of the decision (excluded), drops the projected nodes that every
  path holds, and keeps the others without repeats.
- **Input:** A finite flow graph in which every node, `exit` included, is a key; `exit`; a pure `project`;
  and a callback that returns a node of the component it receives, or any node of the graph. The caller does not
  mutate the map or the lists during the call.
- **Output:** The pairs of the projected decision and the projected dependent, decisions in the iteration order of
  `successors`, and the dependents of one decision in the order of its target paths. A decision with one target or
  none gives no pair.
- **Errors:** `IllegalArgumentException` with the message "`<target>` does not reach `<stop>` in the post-dominator
  tree" when a target has no parent in the tree before it reaches `<stop>`; `NoSuchElementException` for a node that
  is not a key. A failure of `exitRepresentative` or `project` reaches the caller unchanged.
- **Verification:** `ControlDependenceTest` covers a branch whose successors rejoin, a loop, a node with no
  successor, a component rooted at the chosen representative, two copies of one node dropped by the projection, a
  decision with one target and a target that does not reach the stop node.

## Exception / Error Types

The declaration introduces no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.controlDependence

val successors = mapOf(
    "d" to listOf("a", "b"),
    "a" to listOf("j"),
    "b" to listOf("j"),
    "j" to listOf("exit"),
    "exit" to emptyList(),
)
val pairs = controlDependence(successors, "exit", project = { it }, exitRepresentative = { it.first() })
check(pairs == listOf("d" to "a", "d" to "b"))
```
