# Recursive Reachability Design

## Design Overview

- **Classes:** One public class, `RecursiveReachability<N, K>`. It owns the answer cache, the set of keys being solved and the assumption counter; a search keeps its own visited map in locals.
- **Relationships:** None to other functions of the package. `memoizedBackwardSearch` ([closures](design-closures.md)) caches the answers of a search over a fixed predecessor function and never meets a recursive request; this class serves a predecessor function that asks the same object again.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type; an exception of a caller function reaches the caller and leaves the key in the set of keys being solved.
- **Dependency roles:** Kotlin collections hold the cache, the running set and the visited map; the caller supplies the start test and the predecessor function.

The class lives in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, file `RecursiveReachability.kt`. It names no Graph, Storage or Node ID type: the node type `N` and the key type `K` are type parameters. The key is part of a question, so a caller whose answer depends on a kind, a label or a mode of the predecessor function puts that value in `K`. Steps and bounds: [Recursive reachability](spec-algorithm-reachability.md).

## Class Specifications

### `RecursiveReachability<N, K>(isStart: (N) -> Boolean, predecessors: (N, K) -> Iterable<N>)`

Code: `algorithm/RecursiveReachability.kt`

- **Visibility:** Public final class; the constructor is public.
- **Responsibility:** Answer whether a start node reaches a node, with the answers kept across questions and with a predecessor function that may ask again.
- **State:** `known` maps a (node, key) pair to its decided answer; `running` holds the pairs being solved; `assumptions` counts the requests answered for a running pair. All three belong to the object and live as long as it.
- **Thread safety:** None; one thread uses an object at a time.
- **Lifetime:** The cache is never cleared. A caller whose predecessor function changes with the graph builds a new object.

### `reached(node: N, key: K): Boolean`

- **Visibility:** Public.
- **Responsibility:** Return the answer for the pair, searching only when no answer is cached.
- **Behavior:** A cached answer is returned. A pair that is being solved answers `false` and adds one to the assumption count. Any other pair is marked as running and solved by one depth-first search over `predecessors(node, key)`; the search ends at the first node that is a start node or has a cached `true`, skips a node with a cached `false`, and expands every other node once. A successful search caches `true` for each node on the path it followed. A search that ends with no start caches `false` for every node it visited when the assumption count is the same as before the search. The pair leaves the running set when its search ends, and its result is cached when it is `true` or when no assumption was made during the search.
- **Input:** A finite structure; `N` and `K` have stable equality and hash code; `predecessors` returns the same nodes for the same node and key while the object lives, apart from nodes it answers by asking `reached`.
- **Output:** Whether a start node reaches `node`. A pair whose search failed after an assumption has no cache entry, so the next question for it searches again.
- **Cost:** One `predecessors` call per node expanded per search, one hash lookup per visited node, one pair allocated per lookup; a failed search that made an assumption is searched again by the next request, as the specification states. No copy of the cache is made.
- **Errors:** None for the documented input.
- **Verification:** `RecursiveReachabilityTest` covers a path marked as reached, a failed search cached, a running key answered `false` and searched again by the next question, a recursive request inside a successful search, and a key that separates two questions.

## Exception / Error Types

The class introduces no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.RecursiveReachability

val leads = mapOf(3 to listOf(2), 2 to listOf(1), 1 to listOf(0))
val reachability = RecursiveReachability<Int, String>(
    isStart = { it == 0 },
    predecessors = { node, _ -> leads[node].orEmpty() },
)
check(reachability.reached(3, "normal"))
check(!reachability.reached(7, "normal"))
```

A predecessor function that asks for another key calls `reachability.reached(other, key)` from inside the lambda;
the lambda refers to the object through a `lateinit` property or a member that holds it.
