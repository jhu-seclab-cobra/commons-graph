# Neighbor grouping

Terms: [graph algorithms](glossary/glossary-algorithm.md). Input and output types:
[neighbor grouping design](design-algorithm-neighbor-grouping.md). The functions group pairs a caller found; they
require no Graph or Storage instance.

## Distinct neighbors of each source

### Problem

Pairs of a source and an optional neighbor come from a search of a caller. Reduce them to the neighbors of each
source, each once, in the order the pairs were met, and optionally split the neighbors of a source by a key the
caller supplies. A pair without a neighbor says that the source was reached and found nothing; it adds nothing.

### Steps

1. Keep an empty insertion-ordered map from a source to an insertion-ordered set of neighbors.
2. For each pair in order, skip it when its neighbor is null. Otherwise add the neighbor to the set of its source,
   creating the entry of the source when it is missing.
3. Without a category, return each source with the list of its set.
4. With a category, return each source with its set grouped by the category in the order of the set: the first
   neighbor of a category creates the category, and later neighbors of it follow in set order.

### Invariants

- A source has an entry if and only if some pair held it with a neighbor.
- Order sources by their first pair with a non-null neighbor. Keep neighbors in first occurrence order per source.
- `category` is read once for each neighbor of each source, never for a null.

### Termination

Each step reads one pair of a finite sequence once.

### Complexity

Expected O(P) time and O(P) auxiliary space for P pairs, with constant-time hashing, and one call of `category` per
distinct neighbor of each source. For the pairs `a→1`, `a→null`, `b→null`, `a→1`, `a→2` the result is
`a: [1, 2]` with no entry for `b`.

## Distinct neighbor pairs of a sequence of sources

### Problem

For each source of a sequence, a caller function gives its neighbors. Enumerate the pairs of a neighbor and its
source, so that a pair found from two repeated neighbors or a repeated source appears once.

### Steps

1. For each source in order, call the neighbor function once and pair each neighbor with that source, in the order
   of the neighbors.
2. Pass the pairs through a first-occurrence filter that keeps a pair when no equal pair came before.

### Invariants

- The result holds each equal pair once, at its first occurrence.
- The neighbor function is called once per source occurrence, and only when the result is read.

### Termination

The result ends when the finite sequence of sources and each finite neighbor sequence end.

### Complexity

For S source occurrences, P pairs and D distinct pairs, expected time is O(S + P) and auxiliary space O(D). For sources `x`, `y` with
neighbors `x: [1, 2]`, `y: [2, 1, 2]` the result is `(1,x) (2,x) (2,y) (1,y)`.
