# Null-Keeping Map Read

Declaration: [Null-keeping map read design](design-nullable-get-or-put.md). The function reads a map whose values may be null so that a null result counts as an answer, not as a missing one.

## Read and Store

### Problem

For a mutable map `M` from keys to nullable values and a key `k`, return `M[k]` when `M` holds an entry for `k`; otherwise compute `v`, store `M[k] = v` and return `v`, so that `v` is computed once per key even when it is null.

### Steps

1. If `M.containsKey(k)`, return `M.get(k)`.
2. Let `v = compute()`; put `(k, v)` into `M`.
3. Return `v`.

### Invariants

- After a call, `M` holds an entry for `k`.
- `compute` runs at most once per key while the entry stays, null results included.
- A `compute` that throws leaves `M` unchanged.

### Termination

Straight-line code; `compute` is the caller's.

### Complexity

One `containsKey` and one `get` on a hit; one `containsKey` and one `put` on a miss. No allocation of its own.
