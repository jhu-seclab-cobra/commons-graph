# Version fold design

## Design Overview

The public inline function in `algorithm/VersionFold.kt` belongs to the core `commons-graph` module.
The [terminal search](design-algorithm-terminal-answers.md) collects distinct results at path ends.
The [version fold](spec-algorithm-version-fold.md) combines even equal values as they arrive and can
continue past a value. A single visitor lets the caller distinguish version kinds in one expression.

## Class / Type Specifications

Each invocation owns its stack and seen set. A null version represents the start of the history.
A null visitor result denotes expansion. Both version type `V` and result type `R` exclude null.

## Function Specifications

### `foldVersions`

Code: `algorithm/VersionFold.kt`

```kotlin
public inline fun <V : Any, R : Any> foldVersions(
    start: V?,
    initial: R,
    combine: (R, R) -> R,
    prior: () -> R,
    visit: (V, expand: (List<V?>) -> Nothing?, follow: (V?) -> Unit) -> R?,
): R
```

- **Responsibility** — Fold each reached version once in last-in first-out order.
- **Input** — Finite reachable versions with stable equality and hash codes and finite arrival lists.
  Use the supplied functions only during the visit. For a join, return `expand(arrivals)`.
  Otherwise return a value and optionally invoke `follow(previous)` once.
- **Behavior** — Visit a present version at its first pop, last arrival first. Omitting `follow` ends
  that path. A null start, a null arrival or `follow(null)` requests `prior` once after all visits.
- **Output** — The left fold from `initial` using `combine`, including the prior result last if requested.
- **Errors** — Exceptions from the supplied functions propagate unchanged.

## Exception / Error Types

The fold defines no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.foldVersions

val result = foldVersions(start = "join", initial = "", combine = String::plus, prior = { "P" }) {
    version, expand, follow ->
    when (version) {
        "join" -> expand(listOf("a", "b"))
        "b" -> {
            follow(null)
            version
        }
        else -> version
    }
}
check(result == "baP")
```
