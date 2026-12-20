# Adopting a frozen row

## Problem

Given the [Frozen layer](glossary/glossary-storage.md#frozen-layer) and
[Active layer](glossary/glossary-storage.md#active-layer) histories of one
[Edge](glossary/glossary-graph.md#edge), a [Label](glossary/glossary-labels.md#label), its count and
its parent, publish a missing own parent and record the matching writers. Report whether either changed the row.
The [visibility rule](model.md) uses the [counted history](spec-label-history.md) supplied by the caller.

## Steps

1. Test whether the first or latest own count of the label equals the input count in the frozen row.
   If so, apply the same test to the active row.
2. If only the frozen row passes and the latest own count of the active parent differs from the current parent
   count, remove the parent from the cuts, write it at its current count and publish the result once.
3. Read the frozen origin chains once, even when step 2 published nothing. Start with an empty set of writers.
4. For each chain entry reaching the input label and count, insert its writer into the set.
   On first insertion, record the writer under the parent. Continue even after a record changes the row.
5. Return true if step 2 published or any recording changed the row. Empty chains contribute no change.

## Invariants

- The write preserves every other own entry and cut. It precedes all recordings.
- The set contains exactly the writers already offered for recording, in order of first encounter in the scan.
- A match through a child counts independently of the frozen row's own labels.

## Termination

The histories are finite. Each chain ends at a cut or missing link. The scan consumes one entry per step.

## Complexity

For n own entries and cuts in the active row, c chain entries and w distinct matching writers,
expected time is O(c + 1) plus O(n) for a write and the cost of the callbacks, including w recordings.
Additional space is O(w) plus the written history and the chain list supplied by the caller.
