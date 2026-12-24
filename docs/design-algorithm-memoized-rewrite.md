# Rewriting vertices with a cache

## Design Overview

The public function in `algorithm/MemoizedRewrite.kt` belongs to the core `commons-graph` module.
The caller supplies the graph and replacement rules. The [rewrite](spec-algorithm-memoized-rewrite.md)
retains each completed expansion, including one that encountered a back edge.
The [cycle cut search](design-algorithm-cycle-cut-search.md) can discard such a result.

## Class / Type Specifications

Vertex equality determines set membership. Key equality determines which nonleaf visits share work.
Each call owns its active keys, completed results and suspended visits.

## Function Specifications

### `memoizedRewrite`

Code: `algorithm/MemoizedRewrite.kt`

```kotlin
public fun <N, K> memoizedRewrite(
    root: N,
    keyOf: (N) -> K,
    isLeaf: (N) -> Boolean,
    mapLeaf: (N) -> Set<N>,
    children: (N) -> Iterable<N>,
    forceExpansion: (N) -> Boolean,
): Set<N>
```

- **Responsibility** — Compute the replacement of one root.
- **Input** — Finite reachable graph, finite child iterables and stable vertex and key equality and hash codes.
  Keep returned sets stable. Supply leaves through `isLeaf` even when a nonleaf has no children.
- **Behavior** — Map leaves on each visit. Reuse a completed key and retain the current vertex at an active key.
  Test `forceExpansion` once after visiting the distinct children of each expanded key.
- **Output** — The leaf replacement, the ordered union of child results for a forced or changed expansion,
  or the original vertex alone for an unchanged expansion.
- **Errors** — Exceptions from callbacks and iteration propagate unchanged.

## Exception / Error Types

The function declares no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.memoizedRewrite

val result = memoizedRewrite(
    root = "root",
    keyOf = { it },
    isLeaf = { it != "root" },
    mapLeaf = { setOf(it.uppercase()) },
    children = { listOf("b", "a") },
    forceExpansion = { false },
)
check(result.toList() == listOf("B", "A"))
```
