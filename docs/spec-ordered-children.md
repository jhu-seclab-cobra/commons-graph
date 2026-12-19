# Ordered children

Declarations: [ordered children design](design-ordered-children.md). The functions select Edges from a caller sequence,
order them by a caller-supplied integer ordinal and resolve their endpoints without taking a lock or reading storage
adjacency on their own.

## Ordered child endpoint read

### Problem

Given a sequence of Edges `edges`, a predicate `accept`, an integer ordinal function `ordinal` and an endpoint resolver
`resolve`, return the non-null resolved endpoints of the accepted Edges in ascending `ordinal` order, preserving the
order of `edges` for Edges with equal ordinals, optionally paired with each Edge's own ordinal.

### Steps

1. Collect into a list `selected` every Edge `e` of `edges`, in arrival order, for which `accept(e)` is true.
2. When `selected` holds more than one Edge, sort `selected` in place with a stable sort comparing `ordinal(a)` to
   `ordinal(b)`.
3. When `selected` is empty, return `emptyList()`.
4. For each Edge `e` of `selected` in sorted order:
   - Call `n = resolve(e)` once.
   - Skip `e` when `n` is null.
   - For `orderedChildren`, append `n` to the result list.
   - For `orderedIndexedChildren`, append `Pair(ordinal(e), n)` to the result list.
5. Return the result list.

### Invariants

- `edges` is consumed once; `accept` runs once per Edge in `edges`.
- An Edge rejected by `accept` is neither sorted nor passed to `resolve`.
- The sort is stable: two accepted Edges with equal `ordinal` appear in the same relative order as in `edges`.
- `resolve` runs exactly once per accepted Edge, in ascending `ordinal` order.
- A null result from `resolve` is dropped; in `orderedIndexedChildren`, the remaining entries retain the `ordinal` of
  their own Edges without renumbering.
- The returned list is owned by the caller; mutating the underlying graph afterwards leaves it unchanged when the
  caller ran the call inside its storage critical section.

### Termination

One linear pass over a finite `edges` sequence, one bounded comparison sort over `selected` and one linear pass over
`selected`. A non-terminating sequence or caller lambda is the caller's fault.

### Complexity

For `m` Edges in `edges` and `k` accepted Edges (`k <= m`):

- Time: `O(m + k log k)` plus the cost of `m` calls to `accept`, `O(k log k)` `Int` comparisons (zero when `k <= 1`),
  and `k` calls to `resolve` (plus at most `k` additional `ordinal` reads for `orderedIndexedChildren`).
- Space: `O(k)` for `selected` and the result list; no extra sequence wrapper and no result list when `k == 0`.
