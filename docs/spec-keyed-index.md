# Keyed Index Algorithm

Types and operations: [Keyed index design](design-keyed-index.md). The index holds one entry per key, returns it while
it follows the stored value, and decodes the stored value once otherwise.

## Entry for a Stored Value

### Problem

Given a map `E` from key to entry, a decode function `d` and a follow function `f`, answer for each call `of(k, s)` an
entry `e` such that `e` follows `s` and `E[k] = e` after the call, calling `d` at most once.

### Precondition

Calls come from one thread at a time. A stored value passed to `of` is not changed in place after the call. `f` and `d`
do not re-enter the same index.

### Steps

State: an empty map `E`.

1. `of(k, s)`:
   a. Let `known = E[k]`.
   b. If `known` is present and `f(known, s)` is true, return `known`.
   c. Let `built = d(s)`, set `E[k] = built` and return `built`.

### Invariants

- `E` holds at most one entry per key, and an entry replaced by step 1c is no longer reachable through the index.
- `f` is called at most once per `of` call, and not at all when no entry is held for the key.
- `d` is called exactly once on a miss and never on a hit.
- A call for one key neither reads nor changes the entry of another key.

### Termination

`of` performs one map lookup, at most one call of `f` and at most one call of `d`; it ends when those calls end.

### Complexity

Under constant expected hash cost, `of` is O(1) plus the cost of one `f` call on a hit, and O(1) plus the costs of one
`f` call and one `d` call on a miss. The index allocates nothing on a hit; the space is O(number of keys) entries.

### Edge cases

- An absent stored value is a stored value of type `S` that admits null; `d` and `f` receive it as given.
- Two stored values that are equal but not the same object are distinct to an identity-following `f`; the index draws
  no conclusion itself and uses only the answer of `f`.
- When `f` accepts after changing the entry, the changed entry is the one returned and held.
