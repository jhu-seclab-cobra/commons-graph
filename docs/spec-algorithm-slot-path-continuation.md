# Slot path continuation

Terms: [graph algorithms](glossary/glossary-algorithm.md). Input and output types:
[slot path continuation design](design-algorithm-slot-path-continuation.md),
[slot path design](design-algorithm-slot-path.md). The operation works on finite slot and step values; it requires
no Graph or Storage instance.

## Computing remaining slot paths

### Problem

Given a `SlotPath<T>`, a list of owed steps `owed`, a slot builder `position(index, step)`, and a step reader
`step(slot)`, return the list of slot paths that remain after consuming `owed`.

### Steps

1. Read `first` of the path. If `first` is null (even when `owed` is empty), project each `(index, item)` in `owed`
   through `position(index, item)`, call `prependSlots(slots, path)`, and return a singleton list holding that result.
2. Otherwise, if `owed` is empty, read `next.getValue(first)` and return one copy of the path with `first` replaced by
   each successor (a null successor produces the path at its end edge).
3. Otherwise, take the single element of `owed` via `owed.single()`, verify it equals `step(first)` with `check`, and
   return a singleton list holding the unchanged path.

### Invariants

- Case 1 runs before case 2, so an empty `owed` on a null `first` yields one empty-start path rather than reading
  `next`.
- Each resulting path shares the successor map of the input path unless case 1 prepends new slots.
- A non-null `first` with one matching owed step retains its exact `first` slot and successor map.

### Termination

Case 1 traverses a finite `owed` list once. Case 2 traverses a finite successor set once. Case 3 runs in constant time.

### Complexity

- Case 1: O(K + M) expected time for K owed steps and M entries in `next` (one `position` call per owed step plus one
  `prependSlots` copy of `next`).
- Case 2: O(D) time and space for D successors of `first`, making one shallow copy of the path per successor while
  sharing `next`.
- Case 3: O(1) time and space for one `single()` check and one step comparison.
