# Label partition descendants

Declaration: [label partition descendants design](design-label-partition-descendants.md). The function filters a sequence of labeled items using caller functions and requires no Graph or Storage instance.

## Selecting strict descendants in one partition

### Problem

Given a sequence of items, a start label, a label extractor `labelOf`, a partition projection `partitionOf`, and a lazy ancestor supplier `ancestors`, return the items in input order whose label differs from `start`, maps to the same partition as `start`, and has `start` among its ancestors.

### Steps

1. Compute `partition = partitionOf(start)`.
2. Iterate over `items` in order.
3. For each item, compute `label = labelOf(item)`.
4. If `label == start`, skip the item without calling `partitionOf(label)` or `ancestors(label)`.
5. If `partitionOf(label) != partition`, skip the item without calling `ancestors(label)`.
6. Scan `ancestors(label)` until `start` is found or the sequence ends; if `start` is found, append the item to the result list.
7. Return the collected items, or `emptyList()` when none matched.

### Invariants

- The three tests always run in order: inequality to `start`, partition equality, and ancestor membership.
- `ancestors` is never called for an item whose label equals `start` or lies in another partition.
- Matching items keep their exact order from `items`.
- `start` itself is never selected, even if `ancestors(start)` were to yield `start`.

### Termination

The input sequence and each `ancestors(label)` sequence are finite; scanning `ancestors(label)` stops on the first occurrence of `start` or at the end of the sequence.

### Complexity

For N items, M items with `label != start`, and K items in the same partition with `label != start`: N calls to `labelOf`, `1 + M` calls to `partitionOf`, and K calls to `ancestors` (each scanned at most to the position of `start`). Space is O(R) for R matching items, and O(1) when R is zero.
