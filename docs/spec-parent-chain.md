# Parent chain

Declarations: [parent chain design](design-parent-chain.md). The functions operate on items linked through a caller function and require no Graph or Storage instance.

A chain is the start item followed by the item `next` gives, and so on until `next` gives null; for a parent chain `next` is the parent. Both parts below require a finite chain.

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

## Walks along a chain

### Problem

From a start item, visit each item of the chain, find the first item a test accepts, or count the items before a boundary item. A caller that follows one parent uses these where it would otherwise build a sequence of the chain. Start rule: the start item is the first item of the chain, and a null start is an empty chain.

### Steps

1. Take the start item as the current item. When it is null, stop with an empty result.
2. Visit: give the current item to the visit function. Search: stop with the current item when the test accepts it. Count: stop with the count when the boundary test holds for the current item, otherwise add one.
3. Ask `next` of the current item. When it is null, stop: a visit has ended, a search has no match (null) and a count is the length of the chain.
4. Make that item the current item and go to step 2.

### Invariants

- Items are handled nearest the start first, each at most once.
- `next` of an item runs only after the item was handled and not stopped on, so a search reads no parent of its match and a count reads none of its boundary item.
- The walks keep no mark of the visited items and allocate no list or sequence; the chain must therefore be finite.

### Termination

A finite chain gives each item once and ends at the first item whose `next` is null or at the item that stops the walk. A chain that returns to a visited item does not end; the caller supplies a finite chain.

### Complexity

Time O(L) for L the items handled, with one call of the visit, test or boundary function and at most one `next` call per item; space O(1). For the chain `3 → 2 → 1 → 0`, the count before the boundary item `1` is `2`, and a search that accepts an item below `3` gives `2`.
