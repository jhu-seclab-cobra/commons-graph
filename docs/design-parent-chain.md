# Parent Chain Design

## Design Overview

- **Classes:** None; the functions keep their state in locals of one call.
- **Relationships:** `memoizedParentSearch` has two forms; the form for items that are their own keys calls the form with a key function.
- **Abstract:** None.
- **Exceptions:** None.
- **Dependency roles:** Kotlin collections hold the cache and the list of walked keys; caller functions supply the key of an item, the decision at an item and the parent step.

The functions live in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, in the file `ParentSearch.kt`. They name no Graph, Storage or Node ID type: the item type `N`, the key type `K` and the answer type `A` are type parameters, so a caller whose parent is a graph edge, a poset parent or a field of a record uses them unchanged. Steps and bounds: [Parent chain](spec-parent-chain.md).

## Function Specifications

### `memoizedParentSearch(start: N, cache: MutableMap<K, A>, keyOf: (N) -> K, decide: (N) -> A?, parent: (N) -> N?, atEnd: (N) -> A): A`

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

## Exception / Error Types

The functions introduce no exception type.

## Caller Examples

```kotlin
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
}
```
