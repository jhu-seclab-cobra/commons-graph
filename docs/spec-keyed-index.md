# Keyed Index Algorithm

Types and operations: [Keyed index design](design-keyed-index.md). The index holds one entry per key, returns it while
it follows the stored value, and decodes the stored value once otherwise. The slot cache holds the last stored list and
its set per key and slot, and builds a set only for a list the slot does not hold.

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

## Set of a Stored List

### Problem

Given a map `C` from key to an array of `n` slots, each empty or a pair `(list, set)`, and an element mapping `m`,
answer for each call `of(k, j, s)` the set of the list `s`, where `s` is a list or null, building a set only when slot
`j` of `k` does not hold `s`.

### Precondition

Calls come from one thread at a time, or under one lock the caller holds. A stored list is not changed in place after
the call. Require `0 <= j < n` whenever `s` is non-null or `C[k]` exists.

### Steps

State: an empty map `C`.

1. If `s` is null: clear slot `j` of `C[k]` when `C[k]` exists, and return the empty set. No key is created.
2. Otherwise let `row = C[k]`, created with `n` empty slots when absent, and `old = row[j]`.
3. If `old` is present and (`old.list === s` or `old.list == s`): set `old.list = s` and return `old.set`.
4. Otherwise build `set` as an unmodifiable set of `m(x)` for each `x` of `s` in list order, set `row[j] = (s, set)` and
   return `set`.

### Invariants

- A slot holds a list and the set built from an equal list in the same order; the set is unmodifiable.
- The slot's list is the newest list reference seen for it, so a later identical call needs no equality test.
- A slot of one key or of one index never reads or changes another slot.

### Termination

Each call performs at most one equality test of two finite lists and at most one pass over `s`.

### Complexity

With `p` the length of `s`, an identical list costs O(1) and no allocation. An equal distinct list costs O(p) for the
equality test and allocates nothing. A different list costs at most O(p) for the test and O(p) expected for the set,
and allocates one set and one slot record. The space is O(`n` times the number of keys) slots plus the held sets.

### Edge cases

- A null list for a key with no slots answers the empty set and creates nothing.
- An empty non-null list builds an empty set and the slot holds it; a later empty list is equal and keeps it.
- Elements that `m` maps to equal values collapse in the set, keeping the first occurrence order.
