# Expansion walks design

## Design Overview

Code: `algorithm/ExpansionWalks.kt`

- **Classes** — Three public functions in `ExpansionWalks.kt` (package `edu.jhu.cobra.commons.graph.algorithm`)
  in the core `commons-graph` module introduce no classes.
- **Relationships** — Each function takes its relation from the caller. The
  [sequence walk](design-algorithm-depth-first-walk.md) yields vertices. The two inline functions
  here return a set or a Boolean directly, without allocating a sequence for the walk.
- **Abstract types** — None.
- **Exceptions** — Caller exceptions propagate unchanged.
- **Dependency roles** — Kotlin collections hold pending vertices and distinct results.
  The [specification](spec-algorithm-expansion-walks.md) gives the steps and bounds.

## Function Specifications

### `expandedLeaves(root: N, acquire: (N) -> N, children: (N) -> List<N>?): Sequence<N>`

Expand a finite acyclic relation into distinct leaves with stable equality and hash codes.
The call acquires the root and asks for its children. Null yields the acquired root and an empty list
yields nothing. Iteration expands children on demand in list order, including repeated occurrences.
Each level retains only the first occurrence of each leaf.

### `projectionsOfReached(start: V, keyOf: (V) -> K, project: (V) -> R?, successorsOrNull: (V) -> Iterable<V>?): Set<R>?`

Collect non-null projections from a finite graph. Keys and projections must have stable equality and
hash codes. The first vertex popped for a key supplies the projection before its successors are read.
The last successor is visited first. A null successor list ends the call with null, even after earlier
projections. Otherwise the set iterates in order of first projection.

### `isEveryNodeAllowed(root: N, children: (N) -> Sequence<N>, allowed: (N) -> Boolean): Boolean`

Validate a finite acyclic expansion, testing each occurrence before reading its children.
The last child is tested first. Rejection returns false without expanding that node or testing pending
nodes. Exhaustion returns true. `ExpansionWalksTest` checks all three contracts.

## Exception / Error Types

No walk defines an exception. A null successor list is an ordinary input.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.expandedLeaves
import edu.jhu.cobra.commons.graph.algorithm.isEveryNodeAllowed
import edu.jhu.cobra.commons.graph.algorithm.projectionsOfReached

val edges = mapOf(1 to listOf(2, 3, 2))
check(expandedLeaves(1, { it }, edges::get).toList() == listOf(2, 3))
check(projectionsOfReached(1, { it }, { it }) { edges[it].orEmpty() }?.toList() == listOf(1, 2, 3))
check(isEveryNodeAllowed(1, { edges[it].orEmpty().asSequence() }) { it > 0 })
```
