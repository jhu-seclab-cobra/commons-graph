# Scanning reachable groups

## Design Overview

The public function in `commons-graph` package `edu.jhu.cobra.commons.graph.algorithm` alternates
between scanning members and looking up groups. The [walk](spec-algorithm-reachable-groups.md)
checks cancellation even for repeated keys. The [closure](design-closures.md) queues only new keys.

## Class / Type Specifications

The function owns a queue of keys and separate sets for keys and groups for one call.
The caller supplies all three types and the scan that recognizes keys in a sequence.

## Function Specifications

### `scanReachableGroups`

Code: `algorithm/ReachableGroups.kt`

```kotlin
public fun <N, K, G> scanReachableGroups(
    seed: Sequence<N>,
    groupsAt: (K) -> Iterable<G>,
    members: (G) -> Sequence<N>,
    cancel: () -> Unit,
    scan: (Sequence<N>, (K) -> Unit) -> Boolean,
): Boolean
```

- **Responsibility** — Check the seed and all reachable groups, requiring at least one group.
- **Input** — Finite sequences, group lists and reachable keys with stable key and group equality
  and hash codes. During each scan, read the sequence once in order and report keys synchronously.
  Return false at the first rejected member or true after consuming the sequence.
- **Behavior** — Scan the seed first. Check cancellation before taking each queued key in order.
  For each distinct key, scan the members of its still unvisited groups as one lazy sequence.
- **Output** — True exactly when all scans succeed and at least one group was visited.
- **Errors** — Propagate callback and iteration exceptions, including cancellation.

## Exception / Error Types

The function introduces no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.scanReachableGroups

val groups = mapOf(1 to listOf("a"))
val accepted = scanReachableGroups(sequenceOf(1), { groups[it].orEmpty() }, { sequenceOf(2) }, {}) { items, add ->
    items.all { item ->
        add(item)
        item > 0
    }
}
check(accepted)
```
