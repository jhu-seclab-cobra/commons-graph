# Neighbor Grouping Design

## Design Overview

Code: `algorithm/NeighborGrouping.kt`

- **Classes:** None; three public extension functions and one private helper in `NeighborGrouping.kt`.
- **Relationships:** `distinctNeighbors` in both forms builds the same insertion-ordered neighbor sets through the
  private helper; `distinctNeighborPairs` is independent of it.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type.
- **Dependency roles:** Kotlin sequences and maps describe the input and output; the caller functions supply the
  neighbors of a source and the category of a neighbor.

The functions live in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, beside the
functions of [Graph algorithm design](design-algorithm.md). They need no Graph, Storage, Node ID or map of nodes:
sources, neighbors and categories are any types, and a pair of a source and a neighbor stands for any relation a
caller found. Algorithm steps and bounds: [Neighbor grouping](spec-algorithm-neighbor-grouping.md).

## Function Specifications

### `Sequence<Pair<S, N?>>.distinctNeighbors(): Map<S, List<N>>`

- **Visibility:** Public; `S` is any type with stable equality and hash code, `N` is non-null with the same.
- **Responsibility:** Reduce pairs of a source and an optional neighbor to the distinct neighbors of each source.
- **Behavior:** A pair whose neighbor is null adds nothing, so a source that occurs only with null has no entry.
- **Input:** A finite sequence, read once.
- **Output:** Sources in the order of their first pair with a neighbor; neighbors of a source in the order of their
  first pair, each once.
- **Errors:** None.
- **Verification:** `NeighborGroupingTest` covers null neighbors, a source with only null, repeated pairs and order.

### `Sequence<Pair<S, N?>>.distinctNeighbors(category: (N) -> C): Map<S, Map<C, List<N>>>`

- **Visibility:** Public; `C` is any type with stable equality and hash code.
- **Responsibility:** The same reduction, with the neighbors of each source split by a caller key.
- **Behavior:** `category` is called once per distinct neighbor of a source, in the order of the neighbors.
- **Output:** The sources of the form above; the categories of a source in the order of its first neighbor of each
  category; each category keeps its neighbors in the order of their first pair.
- **Errors:** An exception of `category` reaches the caller unchanged.
- **Verification:** `NeighborGroupingTest` covers the split, the category order and the calls of `category`.

### `Sequence<S>.distinctNeighborPairs(neighbors: (S) -> Sequence<N>): Sequence<Pair<N, S>>`

- **Visibility:** Public; `N` and `S` are any types with stable equality and hash code.
- **Responsibility:** Enumerate each pair of a neighbor and the source it was found from, once.
- **Behavior:** Lazy: `neighbors` is called once per source when the result is read, in the order of the sources.
- **Output:** Pairs in the order of the sources and then of their neighbors, each at its first occurrence.
- **Errors:** An exception of `neighbors` reaches the caller unchanged.
- **Verification:** `NeighborGroupingTest` covers a repeated pair and the calls of `neighbors`.

## Exception / Error Types

The functions introduce no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.distinctNeighborPairs
import edu.jhu.cobra.commons.graph.algorithm.distinctNeighbors

val pairs = sequenceOf<Pair<String, Int?>>("a" to 1, "a" to null, "b" to null, "a" to 1, "a" to 2)
check(pairs.distinctNeighbors() == mapOf("a" to listOf(1, 2)))
check(pairs.distinctNeighbors { it % 2 == 0 } == mapOf("a" to mapOf(false to listOf(1), true to listOf(2))))

val found = mapOf("x" to listOf(1, 2), "y" to listOf(2))
check(sequenceOf("x", "y").distinctNeighborPairs { found.getValue(it).asSequence() }.toList() ==
    listOf(1 to "x", 2 to "x", 2 to "y"))
```
