# Parallel Targets and Shared Search

Terms: [graph algorithms](glossary/glossary-algorithm.md). Input and output types:
[parallel targets design](design-algorithm-parallel-targets.md). The declarations operate on caller-supplied edge,
vertex and request sequences; they require no Graph or Storage instance.

## Position order

### Problem

Order a finite sequence of elements by a `SourcePosition` (file path lexicographically first, offset numerically
second) and a string tie identifier, preserving encounter order when both keys match.

### Steps

1. Read the sequence once, evaluating `position` and `tie` once per element and storing each element with its keys.
2. Sort the stored entries stably by `(position, tie)`.
3. Return the ordered elements.

### Invariants

- `position` and `tie` run once per element, never per comparison.
- Equal `(position, tie)` pairs keep their original encounter order.

### Termination

Each element of the finite sequence is read once and sorted in finitely many comparisons.

### Complexity

Time O(V log V) and space O(V) for V elements, plus V calls each to `position` and `tie`.

## Parallel targets

### Problem

Given a finite sequence of edges, group edges that share a target, form the union of their labels, resolve each
distinct target to a vertex once, and return the resolved vertices in `(position, tie)` order.

### Steps

1. Maintain an insertion-ordered map from target keys to insertion-ordered label sets.
2. For each edge in sequence order, evaluate `targetOf` once, create the target's label set if absent and add all
   items returned by `labelsOf`.
3. For each entry in insertion order, evaluate `resolve` once on the target key to build `ParallelTarget(vertex,
   labels)`.
4. Order the resulting sequence with `sortedByPosition` using `position` and `tie`.

### Invariants

- Each distinct target appears once; `resolve`, `position` and `tie` each run once per distinct target.
- A target's `labels` set is the union of `labelsOf(edge)` across all edges with that target.
- Targets with equal `(position, tie)` keep their first-edge encounter order.

### Termination

Step 2 reads each edge of the finite sequence once; steps 3 and 4 process each distinct target once.

### Complexity

For E Edges, V distinct targets, L Label occurrences and U distinct target-Label pairs, expected time is O(E + L + V log V) and space O(V + U), assuming bounded key operations.

## Shared search

### Problem

Given a finite sequence of requests, evaluate a target search once per distinct target and return every request paired
with its target's result in request order.

### Steps

1. Maintain an empty map from target keys to search results.
2. For each request in sequence order, compute its target key once with `targetOf`.
3. If the target key is already present in the map, read its stored result; otherwise run `search(target)` once, store
   the result in the map and pair it with the request.
4. Return the pairs in request order.

### Invariants

- `search` runs once per distinct target, at the first request that names that target.
- Every request appears in the output in its original sequence order with the result computed for its target.

### Termination

Each request of the finite sequence is processed once.

### Complexity

Expected O(R) time and O(T) cache space (plus O(R) output pairs) for R requests and T distinct targets, assuming
constant-time map hashing, plus one `search` invocation per distinct target.
