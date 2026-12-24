# Single-Parent Chain Design

## Design Overview

- **Classes:** `SingleParentChain<S, K>` with the nested enum `SingleParentChain.End`.
- **Relationships:** Independent of [Parent chain](design-parent-chain.md): `forEachOnChain` and its siblings follow a step that gives one item or null, with no key and no end reason, over a finite chain; this class follows a parents list, detects a key met before and reports why the walk ended. A caller whose parent is one item and whose chain is finite uses the parent chain functions.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type.
- **Dependency roles:** A Kotlin `HashSet` holds the met keys; caller functions supply the parents of a state and its key.

The class lives in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, in the file `SingleParentChain.kt`. It names no Graph, Storage or Node ID type: the state type `S` and the key type `K` are type parameters. Steps and bounds: [Single-parent chain](spec-algorithm-single-parent-chain.md).

## Class / Type Specifications

### `SingleParentChain<S, K>(start: S, keyOf: (S) -> K, countsStart: Boolean = true, parents: (S) -> List<S>?)`

Code: `algorithm/SingleParentChain.kt`

- **Responsibility:** Own one walk from `start` along the only parent of each state.
- **State:** The met keys and the current state, held inside the sequence of `states`; the end reason `end`.
- **Members:** `states: Sequence<S>`, lazy and iterable once, gives `start` and then each next state. `end: End?` is null until `states` was iterated to its last state and then holds the reason.
- **Lifetime:** One walk; a second iteration of `states` throws `IllegalStateException`, which `Sequence.constrainOnce` raises.

### `SingleParentChain.End`

- **Values:** `ROOT` (the last state has no parents), `REPEATED` (its only parent has a key met before), `FORKED` (it has more than one parent), `UNAVAILABLE` (`parents` gave null).

## Function Specifications

### `states`

- **Visibility:** Public property of a public class.
- **Responsibility:** Give the states of the walk, nearest `start` first.
- **Behavior:** `start` is given first. After a state is given and the consumer asks for the next one, `parents` runs on that state once: null ends the walk with `UNAVAILABLE`, an empty list with `ROOT`, a list of two or more with `FORKED`. With one parent, `keyOf` of the parent is added to the met keys; a key already met ends the walk with `REPEATED` and the parent is not given, otherwise the parent is given. The key of `start` is added before the walk leaves `start` when `countsStart` is true; when it is false it is added only if a later state has it, so a walk that returns to `start` gives it again and continues.
- **Input:** `K` has stable equality and hash code; `parents` returns the same list for a state whenever it is asked, and the caller does not change the list during the walk.
- **Output:** The states in walk order. A consumer that stops at a state, as `any` does, causes no `parents` call on that state.
- **Cost:** One `parents` call and one `keyOf` call per given state after the first, one hash insertion per step; no list of the states is kept. The sequence builder allocates one continuation for the walk.
- **Errors:** None for the documented input; an exception of a caller function reaches the consumer unchanged and leaves `end` null.
- **Verification:** `SingleParentChainTest` covers each end, the lazy parent request, the uncounted start and the unknown end.

## Exception / Error Types

The class introduces no exception type.

## Caller Example

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.SingleParentChain

val parent = mapOf("c" to "b", "b" to "a")
val chain = SingleParentChain("c", keyOf = { it }) { listOfNotNull(parent[it]) }
check(chain.states.toList() == listOf("c", "b", "a"))
check(chain.end == SingleParentChain.End.ROOT)
```
