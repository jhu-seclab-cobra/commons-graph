# Labeled sources

The [function](design-labeled-sources.md) pairs each incoming [Edge](glossary/glossary-graph.md#edge) source with each of its Labels. Resolve the source once per incoming Edge, even when several Edges share that source.

## Pairs of a source and a label

### Problem

Given the incoming Edges of one Node, a step that resolves the source of an Edge and a step that reads the labels of an
Edge, list each source with each label of its Edge, in the order of the Edges, as a list.

### Steps

`labeledSources(edges, resolve, labels)`:

1. Let `pairs` be an empty list.
2. For each Edge `e` of `edges` in order, let `s = resolve(e)`; then for each label `l` of `labels(e)` in order,
   append `(s, l)` to `pairs`.
3. Return `pairs`.

### Invariants

- `resolve` is called once per Edge and `labels` once per Edge, after its `resolve`, in the order of `edges`.
- The result holds one pair for each label of each Edge, and none for an Edge with no label.
- The order is the order of the Edges, and within one Edge the order of its labels.
- The result is a list that holds no reference to `edges`, so no read of `edges` happens after the call returns.

### Termination

One pass over `edges` and one pass over the labels of each Edge; the function terminates when they are finite and the
lambdas return.

### Complexity

O(E + P) time and O(P) space for E Edges and P pairs, with one `resolve` and one `labels` per Edge. For the Edges
`e1` (source `s1`, labels `a`, `b`) and `e2` (source `s2`, label `c`) the result is `(s1, a) (s1, b) (s2, c)` and
`resolve` ran twice.
