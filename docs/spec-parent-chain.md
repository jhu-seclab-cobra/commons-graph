# Parent chain

Declarations: [parent chain design](design-parent-chain.md). The functions operate on items linked through a caller function and require no Graph or Storage instance.

## Memoized parent search

### Problem

From a start item, find the answer of the first item up the parent chain that decides, or the chain end default, and remember that answer under every key walked, so that a later search that reaches one of those keys stops there. Start rule: the start item is the first item looked at.

### Steps

1. Take the start item as the current item.
2. Read the cache under the key of the current item. When it holds an answer, take it as the answer and go to step 6.
3. Add the key to the list of walked keys.
4. Ask the decision of the current item. When it gives an answer, take it as the answer and go to step 6.
5. Ask the parent of the current item. When there is a parent, make it the current item and go to step 2. Otherwise take the chain end answer of the current item as the answer.
6. Store the answer in the cache under each key of the list of walked keys, and return the answer.

### Invariants

- The decision and the parent step of an item run at most once per search, the decision first, and never for a key whose answer is cached.
- The answer of every key the search stored equals the answer a search from that key alone would give, because the answer depends on the first decisive item above the key.
- A negative answer is an answer: it ends a later search like a positive one.
- The cache holds no entry of a search that ended by an exception.

### Termination

Each step moves to the parent, and a finite chain ends at an item with no parent or at a cached or decisive item. A chain that returns to a walked item without a decisive or cached key does not end; the caller supplies a finite chain.

### Complexity

Time O(L) for L the number of items walked, with one decision, one parent step and one cache read per item and one cache write per walked key; space O(L) for the list of walked keys, none when the start key is cached. For the chain `4 → 3 → 2 → 1 → 0` with a decisive item `2`, a search from `4` stores the answer under `4`, `3` and `2`; a later search from `3` reads it from the cache.
