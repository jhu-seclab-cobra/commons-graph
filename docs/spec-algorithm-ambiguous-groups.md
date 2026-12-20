# Ambiguous groups

Terms: [graph algorithms](glossary/glossary-algorithm.md). Input and output types:
[ambiguous groups design](design-algorithm-ambiguous-groups.md). The function groups items a caller supplies; it
requires no Graph or Storage instance.

## Members of the ambiguous groups

### Problem

A caller holds items that may stand for one thing under several copies, told apart only by a key. Find the items that
share a key with another eligible item, where the caller's test accepts every item of the group; a group with one
item, a group with an item the test rejects, and an item with no key give nothing.

### Steps

1. Let `kept` be the items for which `eligible` holds, in order.
2. Group `kept` by `keyOf`, in the order of the first item of each key: `keyOf` is called once for each item of `kept`.
3. Let `members` be an empty set. For each group with a non-null key, in group order, when it holds at least two items
   and `accepts` holds for each item in order, add every item of the group to `members`; `accepts` stops at the first
   rejected item of a group.
4. Return `members`.

### Invariants

- `eligible` is called once per item, `keyOf` once per eligible item, and `accepts` only for an item of a group with
  a non-null key and two or more items, at most once per such item.
- An item with a null key adds nothing and is never passed to `accepts`.
- A group is in the result completely or not at all.
- The result holds no item that is ineligible.

### Termination

One pass over the items, one over the groups, and one over the items of each group; the function terminates when the
iterable is finite and the lambdas return.

### Complexity

Expected O(N) time and O(N) auxiliary space for N items, with constant-time hashing, and at most three tests for each
item: one `eligible`, one `keyOf`, one `accepts`. For the items `a1 a2 b1` keyed by their first letter the result is
`{a1, a2}`; with `accepts` rejecting `a2` it is empty, and `accepts` ran on `a1` and `a2`.
