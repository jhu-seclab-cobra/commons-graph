# Walk Design

## Design Overview

Code: `algorithm/Walk.kt`

- **Classes:** None; the three functions keep their state in locals of one call.
- **Relationships:** `breadthFirstSequence` wraps `forEachBreadthFirst` in a sequence builder, so the library has one
  breadth-first mechanism. `reachableKeys` is independent of both.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type.
- **Dependency roles:** Kotlin collections hold the queue, the stack and the marks; caller functions supply the
  adjacency of an item, the item an adjacency item reaches and the key of an item.

The functions live in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, beside the
functions of [Graph algorithm design](design-algorithm.md). They name no Graph, Storage or Node ID type: the key type
`K`, the adjacency item type `A` and the item type `N` are type parameters, so a caller whose adjacency is a typed
edge query, a snapshot taken in its own read scope, or a plain map uses them unchanged. Steps and bounds:
[Walk](spec-algorithm-walk.md).

## Function Specifications

### `forEachBreadthFirst(start: K, adjacent: (K) -> Sequence<A>, resolve: (A) -> N?, keyOf: (N) -> K, visit: (N) -> Unit)`

- **Visibility:** Public `inline`; it calls only Kotlin standard library declarations, so the explicit API mode
  accepts it. The four function parameters are inlined into the caller, so the walk allocates no sequence.
- **Responsibility:** Hand each item reachable from the start key to `visit`, breadth first, the start excluded.
- **Behavior:** The start key is marked. The adjacency of a key is read when that key reaches the front of the queue,
  once per expanded key. Each adjacency item goes through `resolve`; null is skipped. A resolved item whose key is
  already marked is skipped; otherwise its key is marked and queued and the item is handed to `visit`. The start
  never reaches `visit`, also when a cycle leads back to it.
- **Input:** A finite structure; `K` has stable equality and hash code. `adjacent` is read at the time of the call,
  so a caller that needs one snapshot takes it inside `adjacent`.
- **Output:** None; `visit` receives each reached item once, in breadth-first order.
- **Errors:** None for the documented input; an exception of a caller function reaches the caller unchanged.
- **Verification:** `WalkTest` covers a diamond, a parallel adjacency item, a cycle through the start, an adjacency
  item that resolves to nothing and the equality of the eager and the lazy form.

### `breadthFirstSequence(start: K, adjacent: (K) -> Sequence<A>, resolve: (A) -> N?, keyOf: (N) -> K): Sequence<N>`

- **Visibility:** Public.
- **Responsibility:** The lazy form of `forEachBreadthFirst`: `sequence { forEachBreadthFirst(...) { yield(it) } }`.
- **Behavior:** Nothing is read until the sequence is consumed. The adjacency of a key is read only when the consumer
  asks for an item beyond the items of the keys before it, so a consumer that stops early (`first`, `firstOrNull`,
  `any`) leaves the remaining adjacencies unread. Each iteration is a new walk with its own marks and queue; no
  list of the reached items is built.
- **Input and output:** As `forEachBreadthFirst`; the output is each reached item once, start excluded.
- **Errors:** None for the documented input.
- **Verification:** `WalkTest` covers an early stop with the adjacency reads counted, and the order and
  uniqueness cases above through the lazy form.

### `reachableKeys(start: N, next: (N) -> Sequence<N>, keyOf: (N) -> K, admits: (N) -> Boolean): Set<K>`

- **Visibility:** Public; not `inline`.
- **Responsibility:** Return the keys of the start and of every item reachable from it through items that `admits`
  accepts.
- **Behavior:** The start is in the result whatever `admits` says of it. An item is marked when first reached, so
  `admits` tests it once; a rejected item stays marked, is not in the result and is not expanded. Expansion takes the
  last reached item first. `next` is called once per item of the result, in that order.
- **Input:** A finite structure; `K` has stable equality and hash code.
- **Output:** The keys in a `LinkedHashSet`, each at the position of its first reach; its size is the number of
  items expanded, so a caller that counts visits reads the size.
- **Errors:** None for the documented input.
- **Verification:** `WalkTest` covers a rejected start, a rejected item reached by two paths, a cycle and the
  expansion order.

## Exception / Error Types

The functions introduce no exception type.

## Difference from the Snapshot Walk

`AbcMultipleGraph` descendants and ancestors collect the whole result in one critical section
([BFS traversal](spec-graph.md#bfs-traversal-descendants--ancestors)); these functions read the adjacency at
consumption, so a caller that needs per-step read scopes keeps its own scope inside `adjacent`.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.breadthFirstSequence
import edu.jhu.cobra.commons.graph.algorithm.reachableKeys

val edges = mapOf(0 to listOf(1, 2), 1 to listOf(3), 2 to listOf(3))
val walked = breadthFirstSequence(0, { edges[it].orEmpty().asSequence() }, { it }, { it }).toList()
check(walked == listOf(1, 2, 3))
val reached = reachableKeys(0, { edges[it].orEmpty().asSequence() }, { it }) { it != 3 }
check(reached == setOf(0, 1, 2))
```
