# Terminal answers design

## Design Overview

The public inline function in `algorithm/TerminalAnswers.kt` belongs to the core `commons-graph` module.
It uses the stack order of [the member walk](design-closures.md). That walk reports every empty list as a leaf.
Here a caller can discard a path by giving an empty list or end it with an answer, including null.
The caller can decide and read the answer from the same state lookup.
The [search specification](spec-algorithm-terminal-answers.md) gives the steps and bounds.

## Class / Type Specifications

There are no new types. Each call owns its stack, visited set and insertion-ordered set of answers.

## Function Specifications

### `collectTerminalAnswers(seeds: Iterable<S>, step: (S, (A) -> Nothing?) -> List<S>?): Set<A>`

Code: `algorithm/TerminalAnswers.kt`

- **Responsibility** — Collect the answers of reachable terminal states.
- **Input** — Finite seeds and predecessor lists over finitely many states. States and answers have stable
  equality and hash codes. For each new state, `step` returns its list or returns `terminal(answer)`.
  The supplied `terminal` records one answer and returns null. Use it only for that step.
- **Behavior** — Read each state once in last-in first-out order. A present list contributes only predecessors.
- **Output** — Distinct answers in first encounter order.
- **Errors** — An exception from the caller ends the search and propagates unchanged.

## Exception / Error Types

The function introduces no exception types.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.collectTerminalAnswers

val prior = mapOf(3 to listOf(1, 2), 2 to emptyList())
val roots = collectTerminalAnswers<Int, Int>(listOf(3)) { state, terminal ->
    prior[state] ?: terminal(state)
}
check(roots == setOf(1))
```
