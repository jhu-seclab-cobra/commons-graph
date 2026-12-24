# Reverse Propagation Design

## Design Overview

- **Classes:** Public interface `ReverseSearchCounters`; private `ReverseSearch`, with its private data holder `Held`.
- **Relationships:** `propagateToRoots` creates one `ReverseSearch` per iteration of the returned sequence; the search owns all its state and reports work to the caller's `ReverseSearchCounters`.
- **Abstract:** `ReverseSearchCounters` (implemented by the caller; every method has an empty default).
- **Exceptions:** No algorithm-specific exception type.
- **Dependency roles:** Caller functions supply the parents and declarations of a node and the key of a declaration; Kotlin collections hold the state. The function names no graph, label or storage type.

The function lives in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, beside the functions of [Graph algorithm design](design-algorithm.md). It runs over any node type, declaration type and key type, so a language-specific caller keeps its node, declaration and key types on its side. Algorithm steps and bounds: [Reverse propagation](spec-algorithm-reverse-propagation.md).

## Class / Type Specifications

### `ReverseSearchCounters` (public)

Code: `algorithm/ReverseSearchCounters.kt`

- **Responsibility:** Receive the work of one search for a caller that bounds or reports it.
- **State:** None; the implementing caller holds the counts.
- **Methods:** `nodeRead(declarations)` once per node with its declaration count, `parentEdgeRead()` once per parent edge, `reverseEdgeExamined()` once per examined reverse edge, `resultYielded()` once per returned pair and `visitedSize(size)` once per popped node with the number of nodes marked so far.
- **Lifetime:** The search calls it only while the returned sequence is iterated.

### `ReverseSearch<N, D, K>` (private)

- **Responsibility:** Own the state of one iteration of the sequence `propagateToRoots` returns.
- **State:** The roots and caller functions; held nodes in read order, each with its declarations and key set (`Held`); the reverse edge lists. The marks and stacks of the propagation steps are locals of the sequence.
- **Methods:** `results` returns the sequence; private methods collect the reachable nodes and propagate one declaration.
- **Lifetime:** Search state is released with the sequence iterator.

## Function Specifications

### `propagateToRoots(roots: Set<N>, parents: (N) -> Iterable<N>, declarations: (N) -> List<D>, keyOf: (D) -> K, counters: ReverseSearchCounters): Sequence<Pair<N, D>>` <a id="propagatetoroots"></a>

Code: `algorithm/ReversePropagation.kt`

- **Visibility:** Public.
- **Responsibility:** Return each root with each declaration that reaches it over reverse parent edges until a node holding a declaration with an equal key blocks it.
- **Behavior:** Read each node reachable from the roots once for its parents and once for its declarations. Reuse the marks of a search for the next one by a new generation tag, with no clearing. The search is lazy: the first iteration reads the nodes and each later pair comes from a continued search.
- **Input:** `roots` is read in its iteration order. `parents` and `declarations` are pure for the duration of the call, `keyOf` is pure, and keys have stable equality and hash codes. The caller does not mutate the inputs during iteration.
- **Output:** Pairs of a root and a declaration. Pairs follow the nodes in read order, a node's declarations in their order, and for one declaration the roots in the last-in first-out order of the stack walk; a root with several paths to the declaration is returned once.
- **Errors:** None for the documented input. An exception of a caller function passes through the iteration.
- **Verification:** `ReversePropagationTest` covers a blocking node, a diamond, a cycle, a second declaration of one node and the order of roots with the counters.

## Exception / Error Types

The function introduces no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.ReverseSearchCounters
import edu.jhu.cobra.commons.graph.algorithm.propagateToRoots

class Method(val owner: String, val name: String)

val parents = mapOf("Child" to listOf("Base"), "Base" to listOf("Root"))
val methods = mapOf("Root" to listOf(Method("Root", "run")), "Base" to listOf(Method("Base", "run")))
val reached = propagateToRoots(
    roots = setOf("Child"),
    parents = { parents[it].orEmpty() },
    declarations = { methods[it].orEmpty() },
    keyOf = Method::name,
    counters = object : ReverseSearchCounters {},
).map { (root, method) -> root to method.owner }.toList()
check(reached == listOf("Child" to "Base"))
```
