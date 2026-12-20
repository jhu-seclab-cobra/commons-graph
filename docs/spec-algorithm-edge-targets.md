# Edge targets and owners

## Problem

Given a finite sequence of [edges](glossary/glossary-graph.md#edge), retain the last set of targets
for each endpoint key. For each target, retain the distinct owners of all edges that selected it,
in first-encounter order. The [design](design-algorithm-edge-targets.md) defines the three input functions.

## Steps

1. Start with empty maps from endpoint keys to target sets and from targets to ordered owner sets.
2. For each edge in sequence order, obtain its targets once and assign that set to its endpoint key.
3. If the set is empty, advance to the next edge. Otherwise obtain the owner once.
4. For each target in the set, insert the owner into its ordered set, creating the set if absent.
   Continue with the next edge. Return both maps when the sequence ends.

## Invariants

- After each edge, each key maps to the target set of the last edge with that key so far.
- Each target retains every owner seen for it so far, even when a later edge replaces an earlier set.
- Inserting an owner already present leaves its position unchanged.

## Termination

Each iteration consumes one edge and traverses its finite target set at most once.
An empty sequence yields two empty maps.

## Complexity

For E edges and P pairs of an edge and a selected target, expected time is O(E + P) plus the cost
of the input functions, assuming constant expected hash operations and constant-time emptiness checks.
For K distinct keys and D distinct target and owner pairs, the maps use O(K + D) space excluding
the supplied target sets. The traversal uses O(1) additional space.
