# Walking states by key

## Design Overview

The public function in `algorithm/StateWalk.kt` in the core `commons-graph` module takes a
[walk](spec-algorithm-state-walk.md) in caller order. The [closure](design-closures.md) shares
marks across calls and uses a queue. The [terminal search](design-algorithm-terminal-vertices.md)
exhausts each start separately. Here all distinct seeds are pending together and the caller
chooses which end to take from.

## Class / Type Specifications

Each call owns a deque of states and a set of keys. A state can carry data beyond its key.
Equal keys must permit the first state to represent all of them for expansion and goal testing.

## Function Specifications

### `walkStates`

Code: `algorithm/StateWalk.kt`

```kotlin
public fun <S, K> walkStates(
    seeds: Iterable<S>,
    keyOf: (S) -> K,
    take: ArrayDeque<S>.() -> S,
    goal: (S) -> Boolean = { false },
    observe: (S) -> Unit = {},
    expand: (S) -> Iterable<S>,
): Boolean
```

- **Responsibility** — Visit states in queue or stack order until a goal or exhaustion.
- **Input** — Finite seeds, reachable keys and expansions with stable key equality and hash codes.
  Use `{ removeFirst() }` for a queue or `{ removeLast() }` for a stack. Remove and return exactly
  one state from the nonempty deque and keep no reference to it.
- **Behavior** — Keep the first representative per key in input order. Observe each selected state
  before testing it, including seeds. A match ends the walk before expansion. Otherwise append
  new successors in iteration order. The default observer ignores its input and the default goal
  rejects every state.
- **Output** — True for a match and false on exhaustion, including when the caller omits the goal.
- **Errors** — Callback and iteration exceptions propagate unchanged.

## Exception / Error Types

The function introduces no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.walkStates

val edges = mapOf(0 to listOf(1, 2))
val visited = mutableListOf<Int>()
val found = walkStates(
    seeds = listOf(0),
    keyOf = { it },
    take = { removeLast() },
    goal = { it == 2 },
    observe = { visited += it },
) { edges[it].orEmpty() }
check(found && visited == listOf(0, 2))
```
