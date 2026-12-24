# Edge targets and owners

## Design Overview

`EdgeTargets.kt` provides one public extension in `edu.jhu.cobra.commons.graph.algorithm`.
It uses Kotlin collections and a sequence so the input can be prepared one edge at a time.
The three functions supplied by the user determine the endpoint key, targets and owner.
There are no new classes, abstract types or exception types.

[Neighbor grouping](design-algorithm-neighbor-grouping.md) converts each set to a list in
`distinctNeighbors`. Returning sets through that function would require copying those lists back
into sets. Here each target keeps its own `LinkedHashSet` directly through the
[single pass](spec-algorithm-edge-targets.md#steps).

## Function Specifications

### `Sequence<E>.targetsAndOwners(endpoints: (E) -> K, targets: (E) -> Set<T>, owner: (E) -> O)`

Code: `algorithm/EdgeTargets.kt`

- **Responsibility** — Index targets by endpoint key and owners by target.
- **Input** — A finite sequence with finite target sets. Keys, targets and owners have stable equality
  and hash codes. The supplied sets must remain unchanged while the result is in use.
- **Behavior** — Read `targets` and `endpoints` once per edge, then `owner` once if the set is nonempty.
- **Output** — A `Pair<Map<K, Set<T>>, Map<T, Set<O>>`. The first map retains the last set for each key,
  including empty sets. The second retains distinct owners from every edge in first-encounter order
  for each target. Neither map promises key order.
- **Errors** — Exceptions from the input functions propagate unchanged.
- **Verification** — `EdgeTargetsTest` covers repeated keys, empty selections, repeated owners and order.

## Exception / Error Types

The function defines no exceptions.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.targetsAndOwners

val (targets, owners) = sequenceOf(3, 1).targetsAndOwners(
    endpoints = { it % 2 },
    targets = { setOf(it, 0) },
    owner = { it },
)
check(targets[1] == setOf(1, 0))
check(owners.getValue(0).toList() == listOf(3, 1))
```
