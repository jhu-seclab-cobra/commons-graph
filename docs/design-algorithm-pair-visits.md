# Pair Visits Design

## Design Overview

- **Classes:** None; one public function in `PairVisits.kt`.
- **Relationships:** Independent of the other functions of `edu.jhu.cobra.commons.graph.algorithm`. [Neighbor grouping](design-algorithm-neighbor-grouping.md) pairs a source with the neighbors a caller found; this function pairs the items of one list with each other.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type.
- **Dependency roles:** Kotlin lists hold the two parts of the split; caller functions supply the eligibility of an item and the visit of a pair.

The function lives in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module. It names no Graph, Storage or Node type: the item type `A` is a type parameter, so a caller whose items are node IDs, locations or pairs uses it unchanged. The question asked of a pair, and the decision to stop, belong to the caller's visit. Steps and bounds: [Pair visits](spec-algorithm-pair-visits.md).

## Function Specifications

### `visitPairs(items: List<A>, eligible: (A) -> Boolean, visit: (A, A) -> Boolean): Boolean`

Code: `algorithm/PairVisits.kt`

- **Visibility:** Public `inline`; it calls only Kotlin standard library declarations, so the explicit API mode accepts it. `eligible` and `visit` are inlined into the caller.
- **Responsibility:** Visit each unordered pair of items once, except a pair of two items that are not eligible, and stop at the first visit that answers false.
- **Behavior:** `eligible` runs once for each item and splits the list into the eligible items and the others, each in list order. Each eligible item in order is visited with every later eligible item, then with every other item. A visit that answers false ends the call.
- **Input:** A finite list; with fewer than two items no visit happens. A caller that wants every pair makes every item eligible.
- **Output:** True when every visit answered true, or when no visit happened; false when a visit answered false.
- **Cost:** At most `n * (n - 1) / 2` visits for `n` items, one `eligible` call per item, and two lists holding the items once.
- **Errors:** None for the documented input. An exception of a caller function reaches the caller unchanged.
- **Verification:** `PairVisitsTest` covers the visit order with mixed items, every item eligible, no item eligible, a visit that answers false, and fewer than two items.

## Exception / Error Types

The function introduces no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.visitPairs

// Every pair of a list, each once; one pair that sums to 10 ends the check.
fun noPairSumsToTen(numbers: List<Int>): Boolean = visitPairs(numbers, { true }) { a, b -> a + b != 10 }

check(noPairSumsToTen(listOf(1, 2, 3)))
check(!noPairSumsToTen(listOf(4, 5, 6)))

// Odd numbers are paired with every number; two even numbers are never paired.
val seen = ArrayList<Pair<Int, Int>>()
visitPairs(listOf(1, 2, 3, 4), { it % 2 == 1 }) { a, b -> seen.add(a to b) }
check(seen == listOf(1 to 3, 1 to 2, 1 to 4, 3 to 2, 3 to 4))
```
