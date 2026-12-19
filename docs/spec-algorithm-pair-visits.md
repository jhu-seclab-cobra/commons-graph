# Pair visits

Terms: [graph algorithms](glossary/glossary-algorithm.md). Input and output types:
[pair visits design](design-algorithm-pair-visits.md). The function pairs items a caller holds; it requires no Graph
or Storage instance.

## Pairs with at least one eligible item

### Problem

A caller holds a list of items and asks a question of each unordered pair, such as whether two locations share. Some
items are never worth asking about with each other, so the caller marks the others as eligible and wants every pair
that holds at least one eligible item, once, in one fixed order, with the option to stop at the first pair whose
answer ends the work.

### Steps

1. Split the list by the eligibility function, called once for each item, into the eligible items and the others,
   each in list order.
2. For each eligible item in order, at position `i` of the eligible items:
   1. Visit it with each later eligible item, in order.
   2. Then visit it with each other item, in order.
3. When a visit answers false, stop and answer false. When the loop ends, answer true.

### Invariants

- Each unordered pair of two eligible items is visited once, the earlier item first; each pair of an eligible item
  and another item is visited once, the eligible item first; a pair of two other items is never visited.
- With every item eligible the pairs are `(i, j)` with `i < j` in row order.
- No visit follows a visit that answered false.

### Termination

The loops read the finite lists at most once for each eligible item.

### Complexity

O(n) time for the split, at most `n * (n - 1) / 2` visits for `n` items, and O(n) auxiliary space for the two lists.
For the items `1, 2, 3, 4` with the odd ones eligible the visits are `(1,3) (1,2) (1,4) (3,2) (3,4)`.
