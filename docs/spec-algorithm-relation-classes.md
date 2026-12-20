# Relation classes

Terms: [graph algorithms](glossary/glossary-algorithm.md). Input and output types:
[relation classes design](design-algorithm-relation-classes.md). The function groups elements a caller holds; it
requires no Graph or Storage instance.

## Classes joined by a relation

### Problem

A caller holds a list of distinct elements and a question it can ask of two elements, such as whether two positions
pass one variable. The answer may be costly, and it need not be transitive. The caller wants the groups of elements
that a chain of related pairs connects, without asking about a pair whose two elements are already known to be in one
group, and wants only the groups of two or more elements.

### Steps

1. Make one class for each element, holding that element.
2. For each pair of elements `(first, second)` with `first` before `second` in the list, in the order of
   [pair visits](spec-algorithm-pair-visits.md) with every element eligible:
   1. Find the class of `first` and the class of `second`.
   2. When they are one class, go on to the next pair without asking the relation.
   3. Otherwise ask the relation about `(first, second)`; when it answers true, add the members of the class of
      `second` to the class of `first` and remove the class of `second`.
3. Return the classes that hold two or more elements.

### Invariants

- The classes partition the elements at every step: each element is in exactly one class.
- The relation is asked at most once for each unordered pair, with the earlier element first, in list order.
- The relation is never asked about a pair whose elements share a class.
- When the relation answered true for a pair, its two elements share a class at the end; two elements share a class
  at the end only when a chain of pairs that answered true joins them.
- The result holds no class of one element.

### Termination

The pairs are finite, each pair is handled once, and a merge reduces the number of classes by one.

### Complexity

At most `n * (n - 1) / 2` relation calls for `n` elements. Finding the two classes of a pair scans the classes, so
the scans take O(n) time for each pair and O(n^3) in the worst case; the space is O(n) for the classes plus the list
copy of the pair visits.
For the elements `1, 2, 3` with `(1,2)` and `(1,3)` related the calls are `(1,2)` and `(1,3)`; the pair `(2,3)` is
skipped because `2` and `3` are already in one class, and the result is `{1, 2, 3}`.
