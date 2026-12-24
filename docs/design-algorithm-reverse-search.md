# Bounded Backward Search Design

## Design Overview

Code: `algorithm/BoundedReach.kt`

- **Classes:** One public class, `BoundedReach<K>`, the result of one search; it holds two sets and is not changed after construction.
- **Relationships:** `memoizedBackwardSearch` ([closures](design-closures.md)) answers whether one match is reachable and caches answers by key; this search returns the whole set of keys reached backward and the set of keys it stopped at, and keeps no cache. `reachableKeys` ([walk](design-algorithm-walk.md)) walks forward from an item and always includes the start; this search takes no item type, tells a stopped key from a rejected key, and leaves the start out unless a cycle reaches it.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type; an exception of a caller function reaches the caller.
- **Dependency roles:** Kotlin collections hold the two sets and the pending keys; the caller supplies the predecessors of a key, the stop test and the admit test.

The declarations live in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, file `BoundedReach.kt`. They name no Graph, Storage or Node ID type: the key type `K` is a type parameter. Steps and bounds: [Bounded backward search](spec-algorithm-reverse-search.md).

## Function Specifications

### `boundedBackwardSearch(start: K, predecessors: (K) -> Sequence<K>, stop: (K) -> Boolean = { false }, admit: (K) -> Boolean = { true }): BoundedReach<K>`

- **Visibility:** Public; not `inline`.
- **Responsibility:** Walk backward from a start key and return the keys it admitted and the keys it stopped at.
- **Behavior:** The start is expanded first. The predecessors of a key are read once per expansion. For each predecessor, `stop` is asked first; a stopped key joins the stopped set and is not expanded. Otherwise a key not yet visited that `admit` accepts joins the visited set and is expanded once. A key that is already visited is not given to `admit` again; a key that `admit` rejects is not remembered, so `admit` sees it again at its next occurrence. The start is in the visited set only when a cycle leads back to it through admitted keys, and then it is expanded a second time.
- **Input:** A finite structure; `K` has stable equality and hash code. `predecessors` is read at the time of the call.
- **Output:** A `BoundedReach` with the visited set and the stopped set. Neither set depends on the order the pending keys are taken in.
- **Cost:** One `predecessors` call per expansion, at most one `stop` call and one `admit` call per predecessor read, one insertion per new key; the two sets and the pending stack are the only collections allocated.
- **Errors:** None for the documented input.
- **Verification:** `BoundedBackwardSearchTest` covers no boundary, a stop, the order of `stop` and `admit` with the call counts, an admit boundary, a cycle through the start and a start with no cycle.

### `BoundedReach<K>`

- **Visibility:** Public class with two public properties.
- **Responsibility:** Carry the two sets of one search.
- **State:** `visited: Set<K>` and `stopped: Set<K>`.
- **Lifetime:** Created at the end of the search; the sets belong to the result.

## Exception / Error Types

The declarations introduce no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.boundedBackwardSearch

val before = mapOf(1 to listOf(2, 3), 2 to listOf(4), 3 to listOf(4))
val nearest = boundedBackwardSearch(1, { before[it].orEmpty().asSequence() }, stop = { it == 3 })
check(nearest.visited == setOf(2, 4) && nearest.stopped == setOf(3))
val region = boundedBackwardSearch(1, { before[it].orEmpty().asSequence() }, admit = { it != 4 })
check(region.visited == setOf(2, 3))
```
