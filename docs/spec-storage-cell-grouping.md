# Cell Grouping Algorithm

Types and operations: [Cell grouping design](design-storage-cell-grouping.md). One row is scanned once; rejected cells
do not decode or unwrap their payloads, and group keys and members keep encounter order.

## Group Indexed Cells by Derived Keys

### Problem

Given a row `R` (`ContentMap`), an indexed family key `F` (`IndexedPropertyKey<T>`), an address predicate
`accept(first, second)` and a key-derivation function `keysOf(first, cell)`, return a map sending each derived key `k` to
the set of second address components of accepted cells that derive `k`.

### Steps

1. Initialize an empty insertion-ordered map `G` from `K` to insertion-ordered sets of `String`.
2. For each `(name, value)` in `R` in iteration order:
   a. Compute `addr = F.indexedCodec.cellAddress(name)`. If `addr` is `null`, continue to the next entry.
   b. Let `(first, second) = addr`. If `!accept(first, second)`, continue to the next entry.
   c. Read `cell = value.get(F)`.
   d. For each `k` in `keysOf(first, cell)`:
      i. Obtain the set `S = G.getOrPut(k, ::LinkedHashSet)`.
      ii. Add `second` to `S`.
3. Return `G`.

### Invariants

- Every entry in `R` is visited once, and `cellAddress` is called once per entry.
- `value.get(F)` and `keysOf` are never called for a name outside the family (`cellAddress` returns `null`) or for a
  cell rejected by `accept`.
- Each accepted cell has `value.get(F)` and `keysOf` called once.
- Keys in `G` appear in order of their first occurrence across accepted cells, and members of each `G[k]` appear in
  encounter order without duplicates.
- Any exception thrown by `cellAddress`, `accept`, `value.get` or `keysOf` propagates directly without being caught.

### Termination

`R` is finite and each cell's `keysOf(first, cell)` iterable is finite; every step consumes one element of `R` or one
key of `keysOf(first, cell)`.

### Complexity

For a row of `r` entries with `c <= r` cells in the family, `a <= c` accepted cells, and `d` total key emissions across
accepted cells: `r` address parses, `c` acceptance checks, `a` payload reads and `keysOf` evaluations, and `d` map/set
insertions. Auxiliary space is `O(u + m)` for `u` distinct group keys and `m` total `(key, second)` pairs retained.

### Edge cases

- An empty row or a row with no accepted cells returns an empty map.
- If `keysOf(first, cell)` yields no keys for an accepted cell, no entry is added to `G`.
- If `keysOf(first, cell)` yields the same key more than once for one cell, `second` is inserted into `G[k]` once.
