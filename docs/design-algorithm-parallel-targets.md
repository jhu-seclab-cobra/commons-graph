# Parallel Targets and Shared Search Design

## Design Overview

- **Classes:** Public `SourcePosition` and `ParallelTarget<V, L>`. The functions `sortedByPosition`, `parallelTargets`
  and `sharedSearch` have no class of their own.
- **Relationships:** `parallelTargets` groups edges by target and delegates ordering to `sortedByPosition`;
  `sharedSearch` caches results per distinct target across requests.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type.
- **Dependency roles:** Kotlin sequences, lists and maps describe the inputs and outputs; caller functions supply
  edge targets, edge labels, vertex resolution, coordinates, tie identifiers and per-target searches.

The declarations live in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, beside
[Neighbor grouping](design-algorithm-neighbor-grouping.md) and
[Loopless path search](design-algorithm-loopless-paths.md). `sharedSearch` sits in its own file rather than in
`LooplessPathSearch.kt` because it depends only on a target selector and a search callback, and leaves the search
class untouched. Algorithm steps and bounds: [Parallel targets and shared search](spec-algorithm-parallel-targets.md).

## Class / Type Specifications

### `SourcePosition(path: String, offset: Int)`

Code: `algorithm/SourcePosition.kt`

- **Visibility:** Public data class implementing `Comparable<SourcePosition>`.
- **Responsibility:** Represent a source coordinate as a file path and an offset within that file.
- **State:** `path: String` and `offset: Int`. Compares `path` lexicographically first, then `offset` numerically;
  `SourcePosition("", 0)` sorts before any non-empty path.
- **Lifetime:** Immutable value type.

### `ParallelTarget<V, L>(vertex: V, labels: Set<L>)`

Code: `algorithm/ParallelTarget.kt`

- **Visibility:** Public data class; `V` and `L` are covariant.
- **Responsibility:** Pair one resolved vertex with the union of labels from every edge targeting it.
- **State:** `vertex: V`, the resolved target vertex; `labels: Set<L>`, the distinct labels across its edges.
- **Lifetime:** Immutable value type.

## Function Specifications

### `Sequence<V>.sortedByPosition(position: (V) -> SourcePosition, tie: (V) -> String): List<V>`

- **Visibility:** Public.
- **Responsibility:** Order elements by `position` then `tie`, preserving encounter order on equal keys.
- **Behavior:** Evaluates `position` and `tie` once per element before sorting, then runs a stable sort.
- **Input:** A finite sequence, read once.
- **Output:** A list of elements ordered by `(position, tie)`.
- **Errors:** An exception of `position` or `tie` reaches the caller unchanged.
- **Verification:** `SourcePositionTest` covers path precedence, offset ties, `("", 0)` ordering, single key evaluation
  per element and stable tie preservation.

### `Sequence<E>.parallelTargets(targetOf, labelsOf, resolve, position, tie): List<ParallelTarget<V, L>>`

- **Visibility:** Public.
- **Responsibility:** Collapse parallel edges to the same target, union their labels, resolve each target once and
  order the resolved vertices by source position then tie identifier.
- **Behavior:** Reads the edge sequence once, calling `targetOf` and `labelsOf` once per edge in encounter order.
  Resolves each distinct target once in first-edge order, then orders via `sortedByPosition`.
- **Input:** A finite edge sequence; `T` has stable equality and hash code.
- **Output:** Resolved targets with unioned label sets, in `(position, tie)` order, keeping first-edge order on ties.
- **Errors:** An exception of any caller function reaches the caller unchanged.
- **Verification:** `ParallelTargetTest` covers label union, single `resolve` and `position` calls per distinct
  target, tie-breaking by identifier and `("", 0)` ordering.

### `Sequence<R>.sharedSearch(targetOf: (R) -> T, search: (T) -> S): List<Pair<R, S>>`

Code: `algorithm/SharedSearch.kt`

- **Visibility:** Public.
- **Responsibility:** Run `search` once per distinct target across requests and pair each request with its result.
- **Behavior:** Evaluates `targetOf` once per request in sequence order; calls `search` once per distinct target at the
  first request that names it, caching the result (including null when `S` is nullable) for later requests.
- **Input:** A finite request sequence; `T` has stable equality and hash code.
- **Output:** Pairs `(request, result)` in request order.
- **Errors:** An exception of `targetOf` or `search` reaches the caller unchanged.
- **Verification:** `SharedSearchTest` covers sharing across repeated targets and first-request search order.

## Exception / Error Types

None of the declarations introduces an exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.SourcePosition
import edu.jhu.cobra.commons.graph.algorithm.parallelTargets
import edu.jhu.cobra.commons.graph.algorithm.sharedSearch

val targets = sequenceOf("t1" to listOf("a"), "t1" to listOf("b")).parallelTargets(
    targetOf = { it.first },
    labelsOf = { it.second },
    resolve = { it },
    position = { SourcePosition("f.php", 1) },
    tie = { it },
)
val results = sequenceOf(1, 2, 1).sharedSearch(targetOf = { it }, search = { it * 10 })
check(targets.single().labels == setOf("a", "b"))
check(results == listOf(1 to 10, 2 to 20, 1 to 10))
```
