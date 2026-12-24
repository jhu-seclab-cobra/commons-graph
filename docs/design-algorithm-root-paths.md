# Root Paths Design

## Design Overview

Code: `algorithm/RootPath.kt`

- **Classes:** Public data class `RootPath<R, T>` holds one result; internal `RootVisit` holds one path in progress
  and is `@PublishedApi` because the inline function builds it.
- **Relationships:** `rootPaths` owns the stack and result and calls four caller functions.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type.
- **Dependency roles:** Kotlin collections hold the stack and the result; the caller picks the value, key, root and
  step types and decides which values are eligible, which are roots and what the predecessors of a value are.

The declarations live in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, beside the
functions of [Graph algorithm design](design-algorithm.md). They need no Graph, Storage or Node ID. The enumeration
differs from a search for paths between two endpoints: it starts at one value, ends at any value the caller selects
as a root and returns every such path, without ranking them. Algorithm steps and bounds:
[Root paths](spec-algorithm-root-paths.md).

## Class / Type Specifications

### `RootPath<R, T>(root: R, steps: List<T>)`

- **Visibility:** Public data class; `R` and `T` are any type.
- **Responsibility:** Hold a root and the steps from it toward the start value. The caller's root function also
  returns one, with the steps the root brings by itself.
- **State:** The root and the step list, which the class does not change.
- **Invariants:** None are checked. The steps of a result are the steps of the root followed by one step for each
  predecessor on the path, the predecessor nearest the root first.
- **Lifetime:** Created for each result; shares nothing with the walk.

### `RootVisit<V, K, T>` (internal)

Code: `algorithm/RootVisit.kt`

- **Responsibility:** Hold one entry of the stack: the value, the steps of the path so far and the keys of the values
  before it on the path.
- **State:** Immutable; each extension of a path creates a new step list and a new key set.

## Function Specifications

### `rootPaths(start, keyOf, eligible, root, predecessors): Set<RootPath<R, T>>`

- **Visibility:** Public inline with four function parameters.
- **Responsibility:** Return every finite path from `start` along predecessors to a root.
- **Behavior:** Walk depth first with a stack. A value that is not eligible, or whose key is among the keys of the
  values before it on its path, ends its path without a result. A value for which `root` returns a result ends its
  path with `RootPath(root, rootSteps + pathSteps)`. For any other value, each predecessor is pushed in the order
  `predecessors` returns it, with its step put before the steps of the path so far; the last pushed is taken first.
- **Input:** A finite predecessor relation whose functions return the same answer for the same value during the
  call, and `keyOf` that gives equal keys exactly to the values the caller counts as one value.
- **Output:** The distinct paths in a `LinkedHashSet`, in the order they were found.
- **Errors:** None for the documented input; an exception of a caller function reaches the caller unchanged.
- **Verification:** `RootPathTest` covers a start that is a root, the steps of a path, a root without steps, the
  order of the result, two paths to one root, a repeated key, a value that is not eligible and no root.

## Exception / Error Types

The declarations introduce no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.RootPath
import edu.jhu.cobra.commons.graph.algorithm.rootPaths

val leads = mapOf("a" to listOf("b" to "ab"), "b" to listOf("a" to "ba", "r" to "br"))
val paths = rootPaths(
    start = "a",
    keyOf = { it },
    eligible = { true },
    root = { if (it == "r") RootPath(it, emptyList<String>()) else null },
    predecessors = { leads[it].orEmpty().asSequence() },
)
check(paths.toList() == listOf(RootPath("r", listOf("br", "ab"))))
```

The path `a`, `b`, `a` ends at the second `a`, whose key is already on the path; the path `a`, `b`, `r` ends at the
root and carries the step `br` of the predecessor nearest the root before the step `ab`.
