# Parent Chain Design

## Design Overview

Code: `algorithm/ParentChain.kt`

- **Classes:** None; the functions keep their state in locals of one call.
- **Relationships:** `memoizedParentSearch` has two forms; the form for items that are their own keys calls the form with a key function. `forEachOnChain`, `firstOnChain` and `countOnChain` are independent loops over the same kind of chain; none calls the search.
- **Abstract:** None.
- **Exceptions:** None.
- **Dependency roles:** Kotlin collections hold the cache and the list of walked keys of the search; caller functions supply the key of an item, the decision at an item and the parent step.

The functions live in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, in the files `ParentSearch.kt` and `ParentChain.kt`. They name no Graph, Storage or Node ID type: the item type `N`, the key type `K` and the answer type `A` are type parameters, so a caller whose parent is a graph edge, a poset parent or a field of a record uses them unchanged. The walks take any step that gives one next item, a parent being the usual one. Where an item has several parents, `IGraph.getAncestors` and `IPoset.getAncestors` give the breadth-first sequence; the walks serve a caller that follows one parent. Steps and bounds: [Parent chain](spec-parent-chain.md).

## Function Specifications

### `memoizedParentSearch(start: N, cache: MutableMap<K, A>, keyOf: (N) -> K, decide: (N) -> A?, parent: (N) -> N?, atEnd: (N) -> A): A`

Code: `algorithm/ParentSearch.kt`

- **Visibility:** Public `inline`; it calls only Kotlin standard library declarations, so the explicit API mode accepts it. The four function parameters are inlined into the caller, so a search allocates no lambda object.
- **Responsibility:** Find the answer of the first decisive item on the parent chain of `start` and store it under every key the search walked.
- **Behavior:** For each item from `start` upward: a key found in `cache` ends the search with the cached answer; otherwise the key is remembered, `decide` runs and an answer ends the search; otherwise `parent` runs, and no parent makes the item the chain end, whose answer is `atEnd` of that item. At the end every remembered key, the deciding or last item included, is stored in `cache` under the answer. A negative answer, such as `false`, is stored like any other. A key that was found in `cache` is not written again.
- **Input:** A finite chain; `K` has stable equality and hash code; `cache` is a mutable map the caller owns and may pass to later searches. `decide` runs before `parent` on the same item, and `parent` runs only when `decide` gave no answer, so a caller whose decision and parent step read the same data reads it once in `decide` and keeps it in a local that `parent` reads.
- **Output:** The answer for `start`.
- **Cost:** One `decide` and at most one `parent` call per uncached key, one cache read per walked key and one cache write per remembered key. The list of remembered keys is allocated at the first uncached key; a start key found in `cache` allocates nothing.
- **Errors:** None for the documented input; an exception of a caller function reaches the caller with the cache holding no entry of this search. A chain that returns to a walked item does not end; that is the caller's fault.
- **Verification:** `ParentSearchTest` covers a decisive key, the chain end default, a cached negative answer, a cached key that ends a walk, one decision and one parent call per uncached key, the order of the decision and the parent step, and a cached start.

### `memoizedParentSearch(start: K, cache: MutableMap<K, A>, decide: (K) -> A?, parent: (K) -> K?, atEnd: (K) -> A): A`

- **Visibility:** Public `inline`.
- **Responsibility:** The form for items that are their own keys: `memoizedParentSearch(start, cache, { it }, decide, parent, atEnd)`.
- **Behavior, input, output, cost:** As the form with a key function.
- **Verification:** `ParentSearchTest` calls this form.

### `forEachOnChain(start: N?, next: (N) -> N?, visit: (N) -> Unit)`

- **Visibility:** Public `inline`.
- **Responsibility:** Hand the start and each item after it to `visit`, nearest the start first.
- **Behavior:** `visit` runs on the current item, then `next` gives the following item; null ends the walk. A null `start` is an empty chain and runs nothing.
- **Input:** `N` is non-null; the chain is finite. A chain that returns to a visited item does not end and is the caller's fault; the function keeps no mark to detect it.
- **Cost:** One `visit` and one `next` per item, no sequence, no list and no mark.
- **Errors:** None; an exception of a caller function reaches the caller.
- **Verification:** `ParentChainTest` covers the visit order and the absent start.

### `firstOnChain(start: N?, next: (N) -> N?, accepts: (N) -> Boolean): N?`

- **Visibility:** Public `inline`.
- **Responsibility:** Return the first item of the chain that `accepts` accepts, as a boundary search returns the first item that ends the walk.
- **Behavior:** `accepts` runs on each item from the start; the first accepted item is returned and `next` is not read for it; null when the chain ends first.
- **Input and cost:** As `forEachOnChain`; one `accepts` per item up to the match and one `next` per item before it.
- **Errors:** None.
- **Verification:** `ParentChainTest` covers a match, no match and the parent reads before a match.

### `countOnChain(start: N?, next: (N) -> N?, isBoundary: (N) -> Boolean): Int`

- **Visibility:** Public `inline`.
- **Responsibility:** Count the items before the first boundary item.
- **Behavior:** `isBoundary` runs on each item from the start; the count stops at the first item for which it holds, which is not counted and whose `next` is not read; a chain with no boundary item counts its whole length.
- **Input and cost:** As `forEachOnChain`; one `isBoundary` per item up to the boundary and one `next` per counted item.
- **Errors:** None.
- **Verification:** `ParentChainTest` covers a boundary inside the chain, a chain without one and the empty chain.

## Exception / Error Types

The functions introduce no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.countOnChain
import edu.jhu.cobra.commons.graph.algorithm.memoizedParentSearch

// Whether a node lies below a node marked as a barrier; the walk of one node serves the nodes it passed.
class BelowBarrier(private val parentOf: Map<Int, Int>, private val barriers: Set<Int>) {
    private val known = HashMap<Int, Boolean>()

    fun isBelowBarrier(node: Int): Boolean =
        memoizedParentSearch(
            node,
            known,
            decide = { if (it in barriers) true else null },
            parent = { parentOf[it] },
            atEnd = { false },
        )

    // The number of nodes between a node and its barrier, the barrier excluded.
    fun depthBelowBarrier(node: Int): Int = countOnChain(node, { parentOf[it] }) { it in barriers }
}
```
