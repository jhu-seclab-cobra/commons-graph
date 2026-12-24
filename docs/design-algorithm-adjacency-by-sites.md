# Adjacency by Sites Design

## Design Overview

- **Classes:** None; one public top-level function `adjacencyBySites` in `AdjacencyBySites.kt`.
- **Relationships:** Standalone function in `edu.jhu.cobra.commons.graph.algorithm`; projects vertices through
  caller-supplied intermediate sites and target keys without referencing `tarjanScc` or `NeighborGrouping.kt`.
- **Abstract:** None.
- **Exceptions:** None of its own; any exception from `cancel`, `idOf`, `sites` or `targets` reaches the caller.
- **Dependency roles:** Kotlin sequences, `LinkedHashMap` and sets hold the input and output; no Graph, Storage,
  Label or Node identifier type is referenced.

The function lives in `AdjacencyBySites.kt` in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph`
module, beside the functions of [Graph algorithm design](design-algorithm.md) and
[Neighbor grouping design](design-algorithm-neighbor-grouping.md). Callers with a two-step relation from outer
vertices through intermediate sites to target keys pass their domain predicates and queries as function arguments so
the projection loop stays independent of any graph schema. Steps and bounds:
[Adjacency by sites](spec-algorithm-adjacency-by-sites.md).

## Function Specifications

### `adjacencyBySites(vertices: Sequence<V>, idOf: (V) -> K, sites: (V) -> Sequence<S>, targets: (S) -> Sequence<K>, cancel: () -> Unit = {}): Map<K, Set<K>>` <a id="adjacencybysites"></a>

Code: `algorithm/AdjacencyBySites.kt`

- **Visibility:** Public; `K` is any type with stable equality and hash code.
- **Responsibility:** Map every vertex key in `vertices` to the distinct target keys of all its intermediate sites.
- **Behavior:** For each vertex in `vertices`, invokes `cancel()` once before `sites(vertex)`, reads `sites(vertex)`
  lazily once, calls `targets(site)` once per site in encounter order and collects the target keys into a set in
  first-encounter order. Every vertex receives an entry, including vertices with no sites or no targets (empty set).
  A target key that is not any vertex key stays in the set and receives no map entry. Keys are expected to be
  distinct; an equal key met later replaces the earlier entry while keeping the first key position.
- **Parameters:** `vertices`, outer vertices in encounter order; `idOf`, vertex key extractor; `sites`, intermediate
  sites of a vertex; `targets`, target keys of a site; `cancel`, per-vertex cancellation callback (defaults to a no-op).
- **Input:** A finite sequence of vertices and finite site/target sequences, each read once.
- **Output:** A `LinkedHashMap` (typed as `Map<K, Set<K>>`) in vertex encounter order with each vertex key mapped to
  its set of distinct target keys in first-seen order.
- **Cost:** One `cancel` and `sites` call per vertex, one `targets` call per site and one set insertion per target;
  space is the returned map and target sets with no intermediate site list or map copy.
- **Errors:** None; exceptions from `cancel`, `idOf`, `sites` or `targets` propagate immediately with no partial
  result returned.
- **Verification:** `AdjacencyBySitesTest` covers a chain, a vertex with no site, a site with no target, shared
  targets across sites, a non-vertex target, key and target order, lazy single-pass call counts, `cancel` order and
  exception propagation, and a 100,000-vertex growth check.

## Exception / Error Types

The function introduces no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.adjacencyBySites

val vertexSites = mapOf("a" to listOf("s1", "s2"), "b" to emptyList())
val siteTargets = mapOf("s1" to listOf("b", "ext"), "s2" to listOf("b"))
val adjacency = adjacencyBySites(
    vertices = sequenceOf("a", "b"),
    idOf = { it },
    sites = { vertexSites.getValue(it).asSequence() },
    targets = { siteTargets.getValue(it).asSequence() },
)
check(adjacency == mapOf("a" to setOf("b", "ext"), "b" to emptySet()))
```
