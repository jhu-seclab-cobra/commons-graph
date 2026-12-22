# Slot path

Terms: [graph algorithms](glossary/glossary-algorithm.md). Input and output types:
[slot path design](design-algorithm-slot-path.md). The operations work on finite values chosen by the caller; they
require no Graph or Storage instance.

## Meaning of a slot path

A slot is a value the caller chooses; two slots are the same when they are equal. A slot path is a start and a map
from each slot to the set of slots that may follow it. The empty path has no start. A null successor is the end
edge: after that slot the path may stop. Because equal slots share one successor set, a slot that can be reached
again closes a cycle, so one finite value stands for a possibly infinite set of walks. The empty path has one
position, the end, and its set of walks holds only the empty walk.

## Prepending slots

### Problem

Given a list of slots and a path, return the path that takes the slots in order and then continues as the given
path. A slot that the given path already holds keeps its successors.

### Steps

1. Copy the successor map of the given path and take its start as the current start.
2. For each slot from the last to the first, set its successor set to the union of its present set, empty when it has
   none, and the current start; then make the slot the current start.
3. Return the path with the current start and the copied map.

### Invariants

- After each slot, the current start is that slot, and its successors include the start that preceded it.
- No successor of the given path is removed.

### Termination

The loop takes each slot of a finite list once.

### Complexity

For M map entries and S slots, expected time is O(M + S + C), where C sums the sizes of the successor sets copied at each update. Repeated slots can make C quadratic. Each update replaces a set without mutating it. An empty list returns the given start
and a copy of the map. For `a, b` before the empty path, the start is `a`, `a` leads to `b`, and `b` has the end
edge.

## Concatenating paths

### Problem

Given a prefix and a suffix, return the path that follows the prefix and, wherever the prefix may stop, continues as
the suffix. Slots equal in both paths are one slot with the union of their successors.

### Steps

1. If the prefix is empty, return the suffix.
2. Copy the successor map of the prefix, replacing in each successor set every end edge by the start of the suffix.
   When the suffix is empty that start is the end edge, so the set is unchanged.
3. For each slot of the suffix map, set its successor set to the union of its present set, empty when it has none,
   and its successor set in the suffix.
4. Return the path with the start of the prefix and the resulting map.

### Invariants

- Each end edge of the prefix leads to the start of the suffix and to nothing else.
- Every successor set of the suffix is contained in the result for the same slot.
- A slot only in the prefix keeps its successors apart from the replaced end edges.

### Termination

Steps 2 and 3 each pass over a finite map once.

### Complexity

O(P + Q) expected time and space for P successor occurrences in the prefix and Q in the suffix, with constant-time
hashing of slots. The work grows with the sizes of both maps, not with the number of walks they stand for. For a
prefix `a → b → end` and a suffix `a → c → end`, the result starts at `a`, `a` leads to `b` or `c`, `b` leads to `a`
and `c` has the end edge, so the path loops through `a` and `b` before it may stop at `c`.
