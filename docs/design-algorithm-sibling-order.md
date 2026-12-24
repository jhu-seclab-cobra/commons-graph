# Paths and sibling order design

## Design Overview

Code: `algorithm/SiblingOrder.kt`

Two public inline functions in `SiblingOrder.kt` in the package `edu.jhu.cobra.commons.graph.algorithm` use Kotlin lists
and caller-supplied functions. The caller selects the parent edge, identifies equal steps and decides
whether the first two differing edges belong to one ordered list of siblings. Neither function
requires a graph object or retains state. See the [steps and bounds](spec-algorithm-sibling-order.md).

## Function Specifications

### `pathFromTop(start: N, parentEdge: (N) -> E?, source: (E) -> N?): List<E>`

Follow a finite chain with `forEachOnChain`, starting at the parent edge of `start`.
Each edge contributes one element, even when its source is absent. A missing source ends the walk
without another parent read. A missing parent edge also ends the walk. Return the collected edges
in reverse order of discovery, or an empty list when the start has no parent edge.

### `firstDivergence(one: List<E>, two: List<E>, key: (E) -> K): Pair<E, E>?`

Compare corresponding elements from the beginning of two stable lists. Call `key` once per element
compared. Return the original elements at the first unequal keys, left then right. Return null
when either list ends before a difference. Indexed access avoids building pairs for equal keys.
`SiblingOrderTest` checks both functions.

## Exception / Error Types

Absent edges, sources and differences are ordinary results. Exceptions from the caller propagate.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.firstDivergence
import edu.jhu.cobra.commons.graph.algorithm.pathFromTop

val incoming = mapOf(1 to (0 to 1), 2 to (1 to 2), 3 to (1 to 3))
val left = pathFromTop(2, incoming::get) { it.first }
val right = pathFromTop(3, incoming::get) { it.first }
check(firstDivergence(left, right) { it.second } == ((1 to 2) to (1 to 3)))
```
