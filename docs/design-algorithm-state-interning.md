# State Interning Design

## Design Overview

- **Classes:** `IndexedStateGraph<S, P>`, the result: the states by index and the transitions leaving each. The
  function `indexStates` keeps its other state in locals of one call.
- **Relationships:** A transition is the `RankedEdge` that `LooplessPathSearch` reads, so `out` of the result can be
  given to that search as it is.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type.
- **Dependency roles:** Kotlin collections hold the states, the transition lists and the key index; caller functions
  supply the key of a state and the transitions of a state.

The function and the class live in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module,
beside the functions of [Graph algorithm design](design-algorithm.md). The state type `S`, the key type `K` and the
payload type `P` are type parameters. Steps and bounds: [State interning](spec-algorithm-state-interning.md).

## Class / Type Specifications

### `IndexedStateGraph<S, P>`

Code: `algorithm/IndexedStateGraph.kt`

- **Responsibility:** Hold what one `indexStates` call reached.
- **State:** `states: List<S>`, the first state reached for each key by index; `out: List<List<RankedEdge<P>>>`, the
  transitions leaving each state in emission order. The two lists have one size.
- **Lifetime:** The lists are the ones the search built; the search keeps no reference after it returns.

## Function Specifications

### `indexStates(roots: Iterable<S>, keyOf: (S) -> K, expand: (S, (P, S) -> Unit) -> Unit): IndexedStateGraph<S, P>`

Code: `algorithm/StateIndexing.kt`

- **Visibility:** Public; not `inline`.
- **Responsibility:** Number the states reachable from the roots in first-discovery order and record each transition
  in the order the caller's expansion emits it.
- **Behavior:** Each root is numbered in order; a root whose key is already numbered adds nothing. Then each state is
  expanded once, in index order, on the state reached first for its key. `expand` calls `emit(payload, target)` once
  per transition; the target is numbered when emitted, if its key is new, and the transition is appended to the list
  of the state being expanded with the next rank of that list. Two equal emissions are two transitions.
- **Input:** A finite set of keys; `K` has stable equality and hash code. A caller that needs a start state before
  the roots gives it as the only root and emits the roots from its expansion, which numbers the start first.
- **Output:** The states by index and the transitions leaving each. A caller that needs the incoming lists transposes
  `out` once.
- **Errors:** None for the documented input; an exception of a caller function reaches the caller unchanged.
- **Verification:** `StateIndexingTest` covers first-discovery order and ranks, a state reached twice with the
  expansion and key calls counted against a hand count, a repeated transition, equal keys with different states
  and no root.

## Exception / Error Types

The function introduces no exception type.

## Caller Example

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.indexStates

val next = mapOf("a" to listOf("c", "b"), "b" to listOf("c"))
val graph = indexStates<String, String, String>(
    roots = listOf("a"),
    keyOf = { it },
    expand = { state, emit -> next[state].orEmpty().forEach { emit("to $it", it) } },
)
check(graph.states == listOf("a", "c", "b"))
check(graph.out[0].map { it.target } == listOf(1, 2))
check(graph.out[2].map { it.target } == listOf(1))
```
