# Matching an ancestor with its child

## Design Overview

The public function in `algorithm/MatchingAncestor.kt` in the core `commons-graph` module uses
[the parent chain walk](design-parent-chain.md). A caller of `firstOnChain` tests one item.
This [search](spec-algorithm-matching-ancestor.md) supplies both the parent and its immediate
child and lets the caller exclude a boundary before testing the pair.

## Class / Type Specifications

The start, parents and children have the same non-null type `N`. The caller represents the end
of the chain with a null parent.

## Function Specifications

### `firstMatchingAncestor`

Code: `algorithm/MatchingAncestor.kt`

```kotlin
public inline fun <N : Any> firstMatchingAncestor(
    start: N,
    parent: (N) -> N?,
    boundary: (N) -> Boolean,
    matches: (parent: N, child: N) -> Boolean,
): N?
```

- **Responsibility** — Find the nearest ancestor whose pair with its child matches.
- **Input** — A start, a parent lookup defining a finite chain, a boundary test on a parent
  and a match test on a parent and child.
- **Behavior** — Start with the parent of the supplied item. Stop before testing a pair at a
  boundary. Make no further lookup after a boundary or match.
- **Output** — The first matching parent or null when the search ends without a match.
- **Errors** — Callback exceptions propagate.

## Exception / Error Types

The function defines no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.firstMatchingAncestor

val parents = mapOf("leaf" to "branch", "branch" to "root")
val found = firstMatchingAncestor("leaf", parents::get, boundary = { it == "root" }) { parent, child ->
    parent == "branch" && child == "leaf"
}
check(found == "branch")
```
