# Node interning

Declaration: [node interning design](design-node-interning.md). The function coordinates lookup, hit validation and miss
creation for one [Node](glossary/glossary-graph.md#node) key without holding state or acquiring a lock.

## Stable-key node interning

### Problem

Given a stable [`NodeID`](design-entity.md#nodeid) `key`, a lookup `lookup: (NodeID) -> N?`, a hit validator
`validate: (N) -> Unit` and a creator `create: (NodeID) -> N`, return the existing Node under `key` after checking it,
or create and initialize a new Node under `key` when none is stored, without allocating a Node on a hit or validating on
a miss.

### Steps

1. Evaluate `existing = lookup(key)`.
2. When `existing` is non-null:
   1. Call `validate(existing)`.
   2. Return `existing`.
3. Otherwise call `create(key)` and return its result.

### Invariants

- `lookup` is called once, with `key`.
- When `lookup(key)` returns a non-null Node: `validate` is called once with that Node, `create` is never called, and the
  returned value is that exact Node unless `validate` throws.
- When `validate` throws, its exception propagates and `create` is never called.
- When `lookup(key)` returns `null`: `validate` is never called, `create` is called once with `key`, and its result is
  returned.
- The function acquires no lock and mutates no state of its own; atomicity across `lookup` and `create` is supplied by
  the caller's enclosing critical section.

### Termination

One call to `lookup` followed by either one call to `validate` or one call to `create`. Termination depends only on the
caller's lambdas returning.

### Complexity

O(1) overhead beyond the caller's `lookup` plus either `validate` or `create`. Because `internNode` is `inline`, no
lambda object is allocated at the call site and no Node is created on a hit.
