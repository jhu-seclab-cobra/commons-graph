# Component Order Design

## Design Overview

- **Classes:** Public `NodeRanking`. The two functions `scheduleComponents` and `dependentClosure` have no class of their own.
- **Relationships:** Each function and each `NodeRanking.rebuild` runs one [`tarjanScc`](design-algorithm.md) on the graph it receives and keeps no state after the call. `NodeRanking` keeps the last ranked graph, its ranks, the required nodes, the build count and the dirty flag.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type.
- **Dependency roles:** Kotlin collections describe the graph; the caller supplies a comparator for `scheduleComponents`, a predicate for `dependentClosure` and the required nodes for `NodeRanking`. No function names a graph object, label or storage type.

The declarations live in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, beside `tarjanScc`. They accept the same adjacency map as `tarjanScc` (`Map<K, Collection<K>>`, a neighbor without an entry has none) and any node type with stable equality and hash codes. An edge from `a` to `b` means `a` depends on `b`; a language-specific caller keeps its node types, its tie rule and its seeds on its side. Algorithm steps and bounds: [Component order](spec-algorithm-component-order.md).

## Class / Type Specifications

### `NodeRanking<K>` (public)

Code: `algorithm/NodeRanking.kt`

- **Responsibility:** Hold the ranking of one graph and tell when new edges make it stale.
- **State:** The last ranked graph (kept by reference), `required`, `ranks`, `builds` and `isDirty`. `required` is writable by the caller; the other three change only through `rebuild` and `observeEdge`.
- **Methods:** `rebuild(graph)` ranks a graph and returns the ranks; `observeEdge(from, to)` records one edge the caller met.
- **Lifetime:** The holder lives as long as its caller; each `rebuild` replaces the ranked graph and the ranks. It takes no thread-safety measure.

## Function Specifications

### `scheduleComponents(graph: Map<K, Collection<K>>, readyOrder: Comparator<Set<K>>): List<Set<K>>`

Code: `algorithm/ComponentSchedule.kt`

- **Visibility:** Public.
- **Responsibility:** Return the components of `graph` in an order where each component follows every distinct component it depends on, choosing among the components that may come next by `readyOrder`.
- **Behavior:** A component is ready when every distinct component it depends on is placed. Ready components wait in a priority queue ordered by `readyOrder`; the lowest is placed next. A dependency cycle is one component.
- **Input:** `graph` as for `tarjanScc`; `readyOrder` is a total preorder over the components `tarjanScc` returns and is pure for the duration of the call. The caller does not mutate the inputs during the call.
- **Output:** Every component once, in placement order. The order within a component is the iteration order of its set. Two ready components that compare equal are placed in the queue's order.
- **Errors:** None for the documented input; an exception of `readyOrder` passes through.
- **Verification:** `ComponentScheduleTest`.

### `dependentClosure(graph: Map<K, Collection<K>>, joins: (Set<K>) -> Boolean): Set<K>`

Code: `algorithm/DependentClosure.kt`

- **Visibility:** Public.
- **Responsibility:** Return the nodes of the components `joins` accepts and of every component that depends on a returned component.
- **Behavior:** Visit the components in the order `tarjanScc` returns them. For each, call `joins` once; the component is returned when `joins` accepts it or one of its nodes has an edge to a node already returned.
- **Input:** `graph` as for `tarjanScc`; `joins` receives a component and may keep state, since it is called once per component in the order above.
- **Output:** The returned nodes; the iteration order is unspecified.
- **Errors:** None for the documented input; an exception of `joins` passes through.
- **Verification:** `DependentClosureTest`.

### `NodeRanking.observeEdge(from: K, to: K)`

- **Visibility:** Public.
- **Responsibility:** Mark the ranking dirty exactly when `to` is in `required` and the last ranked graph has no edge from `from` to `to`.
- **Behavior:** A `from` without an entry in the ranked graph has no neighbors, so the edge is new. Before the first `rebuild` the ranked graph is empty. Every other call changes nothing.
- **Verification:** `NodeRankingTest`.

### `NodeRanking.rebuild(graph: Map<K, Collection<K>>): Map<K, Int>`

- **Visibility:** Public.
- **Responsibility:** Rank `graph`, remember it and clear the dirty flag.
- **Behavior:** The rank of a node is its position in the flattened result of `tarjanScc`, so a node ranks below every node of a component that reaches its component. `builds` rises by one.
- **Output:** The new `ranks`.
- **Verification:** `NodeRankingTest`.

## Exception / Error Types

None of the declarations introduces an exception type or rejects a missing adjacency entry.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.scheduleComponents

val graph = mapOf("a" to setOf("z"), "b" to setOf("z"), "z" to emptySet())
val order = scheduleComponents(graph, compareBy { it.min() })
check(order == listOf(setOf("z"), setOf("a"), setOf("b")))
```

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.dependentClosure

val graph = mapOf("a" to setOf("b"), "b" to setOf("c"), "c" to emptySet(), "d" to emptySet())
check(dependentClosure(graph) { "c" in it } == setOf("a", "b", "c"))
```

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.NodeRanking

val chain = mapOf("a" to setOf("b"), "b" to setOf("c"), "c" to emptySet())
val ranking = NodeRanking<String>().apply { required = setOf("c") }
ranking.rebuild(chain)
ranking.observeEdge("a", "c")
check(ranking.isDirty)
```
