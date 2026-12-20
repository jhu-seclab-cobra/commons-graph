# Expansion walks

The [function contracts](design-algorithm-expansion-walks.md) use
[depth-first search](glossary/glossary-algorithm.md#depth-first-search).
Bounds assume constant time for each callback and expected constant time for each hash operation.
They exclude storage supplied by the caller.

## Distinct leaves

### Problem

Given a root, an acquisition function and finite acyclic child lists, yield each acquired leaf once
in order of first occurrence. An absent child list identifies a leaf. An empty list contributes nothing.

### Steps

1. Acquire the root and read the acquired node's child list immediately.
2. If the list is absent, return a sequence containing the acquired node alone.
3. Otherwise return a sequence with its own initially empty set of leaves per iteration.
4. On demand, expand each child in list order by steps 1–4. For each leaf yielded by that expansion,
   yield it only if inserting it into this sequence's set succeeds.

### Invariants

Each active set contains exactly the leaves already yielded at its level.
A shared child starts a separate expansion at each occurrence.

### Termination

Each descent shortens the longest remaining path. Each list has finitely many positions.

### Complexity

For a full iteration let n count occurrences, h count levels and d count distinct leaves.
Time is O(nh) because each leaf occurrence can pass through h sets. Active space is O(h(1 + d)).
Sharing can make n exponential in the number of distinct nodes.

## Projections of reached vertices

### Problem

Given a start vertex, a key, an optional projection and a possibly absent successor list per vertex,
collect distinct non-null projections in discovery order. An absent list makes the whole result unknown.

### Steps

1. Push the start onto an empty stack. Start with empty sets of keys and ordered results.
2. While the stack has items, pop one and compute its key. Skip it if the key is already present.
3. Insert the key and project the vertex. Insert a non-null projection into the result.
4. Read the successors. If absent, return null immediately. Otherwise push them in supplied order
   and repeat from step 2.
5. Return the result when the stack empties. An isolated start still contributes its projection.

### Invariants

The first vertex popped for each key supplies its only projection and successor list.
The result contains each non-null projection so far at its first insertion position.

### Termination

Finitely many keys each supply at most one finite list, so the stack receives finitely many pushes.

### Complexity

For k discovered keys and e successor occurrences read, time and space are O(k + e).
Repeated pending keys can occupy separate stack positions.

## Tree validation

### Problem

Given a root, finite acyclic children and a predicate, decide whether every occurrence passes.

### Steps

1. Push the root onto an empty stack.
2. Pop and test the last item. On rejection return false immediately, even at the root.
3. Push the accepted item's children in supplied order. Repeat step 2 while the stack has items.
4. Return true.

### Invariants

Only accepted items have supplied children. Each pending occurrence still needs its own test.

### Termination

Each occurrence in the finite expansion enters the stack once.

### Complexity

For n occurrences pushed and p maximum pending occurrences, time is O(n) and space is O(p).
