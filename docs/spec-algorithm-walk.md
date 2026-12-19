# Walk

Terms: [graph algorithms](glossary/glossary-algorithm.md). Input and output types:
[walk design](design-algorithm-walk.md). The functions operate on items linked through a caller function; they
require no Graph or Storage instance.

## Breadth-first walk

### Problem

From a start key, give every item reachable through the adjacency of the keys, once each, in breadth-first order,
without the start item. The caller functions give the adjacency items of a key, the item an adjacency item reaches
and the key of an item, so the walk has no dependency on the item type. Start rule: the start is excluded.

### Steps

1. Mark the start key and queue it.
2. While the queue is not empty, remove the key at its front and read its adjacency items in the order given.
3. For each adjacency item, resolve it to an item. Skip it when it resolves to nothing.
4. Take the key of the item. Skip the item when its key is marked. Otherwise mark the key, queue it and give the item
   to the consumer (the eager form hands it to `visit`; the lazy form yields it).
5. When the queue is empty, stop.

### Invariants

- A key is marked when it is queued, so each key is queued at most once and the start is never given.
- The adjacency of a key is read once, when the key reaches the front of the queue, and never for a key that is not
  queued.
- Items are given in the order of their keys in the queue, which is the breadth-first order of first reach.
- The lazy form runs steps 2 to 4 only as far as the consumer asks; it stops at the `yield` that gives the item
  the consumer is waiting for.

### Termination

Each key is queued at most once, a finite structure has finitely many keys, and each adjacency is finite.

### Complexity

Time O(V + A) for V reached keys and A adjacency items read; space O(V) for the marks and the queue. One adjacency
call and one mark insertion per queued key. The lazy form allocates one sequence state and no list of results. For
`0 → [1, 2]`, `1 → [3]`, `2 → [3]` the walk from `0` gives `1`, `2`, `3`.

## Filtered reachability

### Problem

From a start item, return the keys of the start and of every item reachable through items that a predicate admits.
Start rule: the start is included, whatever the predicate says. An item the predicate rejects is tested once and is
not expanded.

### Steps

1. Mark the start key, put it in the result and push the start item on a stack.
2. While the stack is not empty, pop the item at its top and read the items it leads to in the order given.
3. For each such item, take its key. Skip the item when its key is marked; otherwise mark the key.
4. Test the item with the predicate. Skip it when it is rejected. Otherwise add its key to the result and push it.
5. When the stack is empty, return the result.

### Invariants

- A key is marked when first reached, so the predicate tests each item at most once, the start never.
- Each item of the result is pushed once and its `next` is called once, so the size of the result is the number of
  items expanded.
- The stack gives last reached, first expanded; the result keeps the order of first reach.

### Termination

Each key is marked at most once, so each item is pushed at most once, and a finite structure has finitely many keys.

### Complexity

Time O(V + A) for V reached keys and A items read; space O(V). For `0 → [1, 2]`, `1 → [3]`, `2 → [4]` with every item
admitted, the result is `0, 1, 2, 4, 3` and the items are expanded as `0, 2, 4, 1, 3`.
