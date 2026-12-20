# Agreed Value

Declaration: [Agreed value design](design-agreed-value.md). The function gives the value that every element of a collection projects to, and null when no such value exists.

## Agreement of a Projection

### Problem

For a collection `E` and a projection `p`, return `v` when `E` is nonempty and `p(e) == v` for every `e` in `E`; otherwise return null.

### Steps

1. Let `agreed` be null.
2. For each element `e` in iteration order: let `value = p(e)`. If `agreed` is null, set `agreed = value`; otherwise, if `agreed != value`, return null.
3. Return `agreed`.

### Invariants

- The result is null exactly when `E` is empty or two elements project to different values, because `p` gives no null.
- The result does not depend on the iteration order of `E`, except for which projections run before a disagreement stops the loop.
- `p` runs once per element read, and no collection is allocated.

### Termination

One loop over `E`; it ends with `E` or at the first disagreement.

### Complexity

`O(|E|)` calls of `p` and of `equals`, and `O(1)` space.
