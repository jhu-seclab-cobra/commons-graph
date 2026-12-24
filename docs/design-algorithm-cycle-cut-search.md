# Cycle-Cut Search Design

## Design Overview

- **Classes:** One public class, `CycleCutSearch<K, R>`, in `CycleCutSearch.kt`.
- **Relationships:** The class tracks lowlinks as the strongly connected component search `tarjanScc` of
  [Graph algorithm design](design-algorithm.md) does, but it takes the expansion from the caller and returns the
  caller's results instead of components. It is independent of the
  functions of [Walk](design-algorithm-walk.md): those are iterative and mark a key when reached, while this search
  is recursive and stores a result only when no cut lies above its key.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type; an exception of the expansion reaches the caller of `visit`.
- **Dependency roles:** Two hash maps hold the keys on the stack with their depths and the stored results; the caller
  supplies the expansion of a key and the result a cut child answers.

The class lives in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module. It names no Graph,
Storage or Node ID type: the key type `K` and the result type `R` are type parameters. Steps and bounds:
[Cycle-cut search](spec-algorithm-cycle-cut-search.md).

## Class / Type Specifications

### `CycleCutSearch<K, R : Any>(cut: R)`

Code: `algorithm/CycleCutSearch.kt`

- **Responsibility:** Run one recursive search over keys that may form cycles, and keep the results that no open
  expansion can still change.
- **State:** The keys on the stack with their depth, the stored results by key, and the lowest depth read by the
  expansion running now.
- **Constructor value:** `cut` is the result a read answers for a child that is on the stack. The caller states what
  a cut means for its result; the class does not interpret it.
- **Lifetime:** The stored results stay for the life of the object. The object is not thread-safe.

### `visit(key: K, expand: (key: K, child: (K) -> R) -> R): R`

- **Visibility:** Public member; recursive.
- **Responsibility:** Give the result of `key`, expanding it with `expand`.
- **Behavior:** The depth of `key` is the number of keys on the stack; `key` is pushed with that depth. `expand`
  runs once and receives a read function for its children. The read function answers `cut` for a key on the stack and
  records the depth of that key, answers the stored result for a stored key and records nothing, and otherwise visits
  the child with the same `expand`. When `expand` returns, the lowlink of `key` is the lowest depth recorded during it,
  or the depth of `key` when none is lower, and the result is stored when the lowlink is not below the depth. The
  lowest depth the child recorded also counts for the expansion that read it. The key is popped when `expand`
  returns or throws.
- **Input:** `key` is not on the stack. `expand` calls the read function only during its own run.
- **Output:** The result of `expand`. A top-level call of a stored key expands it again.
- **Cost:** One `expand` and one stack push per visited key; one map lookup per read; recursion depth equal to the
  longest chain of open expansions.
- **Errors:** An exception of `expand` leaves the stack as before the call, stores nothing for its key and reaches the
  caller.
- **Verification:** `CycleCutSearchTest` covers the cut answer, the depth of a cut, the store rule at the boundary,
  a stored read and the pop after a throw.

## Exception / Error Types

The class introduces no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.CycleCutSearch

val supers = mapOf("a" to listOf("b"), "b" to listOf("a"))
val search = CycleCutSearch<String, String>(cut = "*")
val result = search.visit("a") { key, child -> key + supers[key].orEmpty().joinToString("", "(", ")") { child(it) } }
check(result == "a(b(*))")
```
