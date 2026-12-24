# Closures Design

## Design Overview

- **Classes:** None; each function keeps its state in locals of one call, except the seen set and the cache, which the caller owns.
- **Relationships:** `forEachClosure` has two forms; the form for items that are their own keys calls the form with a key function. `forEachMemberLeaf` and `memoizedBackwardSearch` are independent of it and of each other.
- **Abstract:** None.
- **Exceptions:** None; an exception of a caller function reaches the caller.
- **Dependency roles:** Kotlin collections hold the queue, the stack, the marks and the parent map; caller functions supply the key of an item, the items an item leads to, the check that stops a closure, and the test that decides a match or a leaf.

The functions live in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, in the files `Closure.kt`, `MemberLeaves.kt` and `BackwardSearch.kt`. They name no Graph, Storage or Node ID type: the item type `N`, the vertex type `V` and the key type `K` are type parameters, so a caller whose items are graph nodes, identifiers or pairs uses them unchanged. The items an item leads to are an `Iterable`, which a caller holding a list or a set passes without a wrapper; a caller holding a `Sequence` passes `asIterable()`. Steps and bounds: [Closures](spec-closures.md).

[Walk](design-algorithm-walk.md) hands out the items reachable from one start of one graph, with marks it owns and the start excluded; `forEachClosure` takes several seeds and a seen set the caller owns, and hands the seeds over too. A caller that needs the lazy sequence, or that must not see its start, uses the walk; a caller whose later calls share the seen set, or whose result is the seen set, uses the closure. [Parent chain](design-parent-chain.md) follows one parent per item; `memoizedBackwardSearch` follows every predecessor of a key.

## Function Specifications

### `forEachClosure(seeds: Iterable<N>, seen: MutableSet<K>, keyOf: (N) -> K, cancel: () -> Unit, neighbors: (N) -> Iterable<N>, visit: (N) -> Unit)` <a id="foreachclosure"></a>

Code: `algorithm/Closure.kt`

- **Visibility:** Public `inline`; it calls only Kotlin standard library declarations, so the explicit API mode accepts it. `keyOf`, `cancel`, `neighbors` and `visit` are inlined into the caller. `cancel` and `visit` default to a function that does nothing.
- **Responsibility:** Hand each item of the breadth-first closure of the seeds to `visit` once, in the order it was first reached, and add its key to `seen`.
- **Behavior:** Each seed is tried in order: an item whose key `seen` accepts as new goes to `visit` and the queue. Then, while the queue is not empty, `cancel` runs, the oldest item leaves the queue and `neighbors` of it is tried item by item the same way.
- **Input:** A finite structure; `K` has stable equality and hash code; `seen` is a mutable set the caller owns and may share among calls.
- **Output:** None; `visit` receives the items, and `seen` holds their keys and every key it held before.
- **Cost:** One queue insertion, one `visit`, one `cancel` and one `neighbors` call per new item, and one `seen` insertion per tried item. No list of the items and no copy of `seen` is made.
- **Errors:** None for the documented input. The exception of `cancel` ends the closure; `seen` then holds the keys of the items reached before it, and the queued items are not expanded.
- **Verification:** `ClosureTest` covers a repeated seed and a shared neighbor, the order of `visit` and `neighbors`, a shared seen set, a cycle, the check and its exception, and a key function.

### `forEachClosure(seeds: Iterable<K>, seen: MutableSet<K>, cancel: () -> Unit, neighbors: (K) -> Iterable<K>, visit: (K) -> Unit)`

- **Visibility:** Public `inline`.
- **Responsibility:** The form for items that are their own keys: `forEachClosure(seeds, seen, { it }, cancel, neighbors, visit)`.
- **Behavior, input, output, cost:** As the form with a key function.
- **Verification:** `ClosureTest` calls this form.

### `forEachMemberLeaf(roots: Iterable<V>, keyOf: (V) -> K, members: (V) -> List<V>, leaf: (V) -> Unit)`

Code: `algorithm/MemberLeaves.kt`

- **Visibility:** Public `inline`.
- **Responsibility:** Walk the members of each vertex depth first and hand each leaf to `leaf`.
- **Behavior:** The roots are pushed in order. A popped vertex whose key is visited is skipped; otherwise its key is marked and `members` runs once. An empty answer makes the vertex a leaf; otherwise the answer is pushed in the order given, so its last item is walked next.
- **Input:** A finite structure; `K` has stable equality and hash code. A caller that wants its members walked in the order it lists them returns them reversed. A vertex that is replaced by another vertex returns that vertex alone.
- **Output:** None; `leaf` receives each leaf of a distinct key once. The identity of the values the leaves stand for belongs to `leaf`: a caller that keeps one leaf per value holds its own set there.
- **Cost:** Allocate a stack and a mark set. Push, pop and attempt to mark each root and member occurrence once. Read members once per distinct key.
- **Errors:** None for the documented input.
- **Verification:** `MemberLeavesTest` covers the push order, a caller that reverses it, a vertex reached by two paths, a cycle, a root without members, leaves that share an identity, and a step to another vertex.

### `memoizedBackwardSearch(start: K, cache: MutableMap<K, Boolean>, predecessors: (K) -> Iterable<K>, matches: (K) -> Boolean): Boolean` <a id="memoizedbackwardsearch"></a>

Code: `algorithm/BackwardSearch.kt`

- **Visibility:** Public `inline`; `K` is non-null.
- **Responsibility:** Answer whether a match lies backward from the start, and keep the answer of every key the search reached.
- **Behavior:** A cached start ends the call with its answer. Otherwise the predecessors are walked breadth first, each key once; a predecessor with a cached answer takes it, any other goes to `matches`. The first match ends the walk: the keys on the path from the match to the start are cached under `true`. A walk that ends with no match caches every reached key under `false`.
- **Input:** A finite structure; `K` has stable equality and hash code; `cache` is a map the caller owns and may share among the searches of one query.
- **Output:** The answer for the start.
- **Cost:** One `predecessors` call per expanded key, at most one `matches` call per new predecessor, one parent-map entry per reached key and one cache write per cached key.
- **Errors:** None for the documented input; an exception of a caller function leaves `cache` without an entry of this search.
- **Verification:** `BackwardSearchTest` covers the path of `true`, `false` for every reached key, a later search that stops at a cached key, a cached start, and the test count.

## Exception / Error Types

The functions introduce no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.forEachClosure
import edu.jhu.cobra.commons.graph.algorithm.memoizedBackwardSearch

// The callers of a function, transitively, in the order they were first reached.
fun callersOf(function: Int, calls: Map<Int, Set<Int>>): List<Int> {
    val reached = ArrayList<Int>()
    forEachClosure(calls[function].orEmpty(), HashSet(), neighbors = { calls[it].orEmpty() }, visit = { reached += it })
    return reached
}

// Whether a node follows a marked node; the answers of one search serve the next.
class FollowsMark(private val before: Map<Int, List<Int>>, private val marked: Set<Int>) {
    private val known = HashMap<Int, Boolean>()

    fun follows(node: Int): Boolean =
        memoizedBackwardSearch(node, known, { before[it].orEmpty() }) { it in marked }
}
```
