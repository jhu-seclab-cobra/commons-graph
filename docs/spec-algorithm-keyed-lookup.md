# Keyed lookup

Input and output types: [keyed lookup design](design-algorithm-keyed-lookup.md). The function chooses between a
caller-supplied direct per-key lookup and one eager scan indexed by key; it requires no Graph or Storage instance.

## Direct or indexed lookup

### Problem

Given an optional direct lookup `pointRead: ((K) -> E?)?`, a sequence producer `scan: () -> Sequence<E>` and a key
extractor `keyOf: (E) -> K`, construct a lookup function `(K) -> E?` so that callers with a direct lookup read each key
directly without scanning, and callers without one scan once to answer all subsequent lookups.

### Steps

1. If `pointRead` is non-null, return `pointRead` immediately without calling `scan` or `keyOf`.
2. Otherwise call `scan()` once to obtain the element sequence.
3. Read every element `e` of the sequence in order into a hash-backed map `index`, putting `e` under `keyOf(e)` so any
   later element with an equal key replaces an earlier one.
4. Return a lookup function that returns `index[k]` for each queried key `k` (or null when `k` is absent).

### Invariants

- When `pointRead` is non-null, `scan` and `keyOf` are never called, and each lookup invokes `pointRead` once.
- When `pointRead` is null, `scan` is called exactly once during `keyedLookup`, even when the returned sequence is empty
  or zero lookups follow.
- On equal keys in `scan`, the element appearing later in the sequence is retained.
- Looking up a key with no matching element returns null.

### Termination

When `pointRead` is non-null, creation finishes in constant time. When `pointRead` is null, creation visits each
element of the finite sequence from `scan()` once, and each subsequent lookup finishes in one map lookup.

### Complexity

- Direct (`pointRead` non-null): `O(1)` time and `O(1)` auxiliary space at creation; each lookup pays the cost of
  one `pointRead` call.
- Indexed (`pointRead` null): for `m` elements in `scan()` and `d <= m` distinct keys, expected `O(m)` time and
  `O(d)` auxiliary space at creation with constant-time hashing, and expected `O(1)` time per lookup.
