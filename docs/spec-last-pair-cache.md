# Last Pair Cache Algorithm

Types and operations: [Last pair cache design](design-last-pair-cache.md). The cache memoizes values by key pair
`(first, second)` using a per-instance last-pair fast path in front of a shared nested map.

## Get and Sibling

### Problem

Maintain a shared partial map `rows: (A, B) -> V` and per-instance state `(hasLast, lastFirst, lastSecond, lastValue)`.
For each `get(first, second, load)`:

- If `hasLast` is true and `first == lastFirst && second == lastSecond`, return `lastValue` without consulting `rows` or
  calling `load`.
- Otherwise return `rows[first, second]` if present, or compute `v = load(first, second)` once, store `rows[first,
  second] = v`, set the instance's last pair to `(first, second, v)` with `hasLast = true`, and return `v`.
- If `load` throws, leave `rows` and `(hasLast, lastFirst, lastSecond, lastValue)` unchanged.

### Precondition

Calls on an instance and its siblings come from one thread at a time. Keys `A` and `B` have stable `equals` and
`hashCode`. `load` does not re-enter the same `rows` family.

### Steps

State: `rows = HashMap<A, HashMap<B, V>>()`, `hasLast = false`, `lastFirst = null`, `lastSecond = null`,
`lastValue = null`.

1. `get(first, second, load)`:
   a. If `hasLast && first == lastFirst && second == lastSecond`, return `lastValue`.
   b. Look up `row = rows[first]`.
   c. If `row` is null: call `v = load(first, second)`, create a new `HashMap` holding `(second, v)`, store it at
      `rows[first]`, and proceed to step 1e.
   d. Otherwise look up `second` in `row`: if present, let `v` be the stored value; else call `v = load(first, second)`
      and store `row[second] = v`.
   e. Set `lastFirst = first`, `lastSecond = second`, `lastValue = v`, `hasLast = true`, and return `v`.
2. `sibling()`: return a new instance sharing `rows` with `hasLast = false`.

### Invariants

- Each distinct `(first, second)` pair invokes `load` at most once across the root cache and all its siblings, unless an
  earlier `load` for that pair threw.
- Whenever `hasLast` is true, `(lastFirst, lastSecond)` is present in `rows` with value `lastValue`.
- A `sibling()` call never reads or mutates the parent's last-pair fields, and queries on a sibling leave the parent's
  last-pair fields unchanged.

### Termination

Each operation runs at most two hash lookups and at most one call to `load`.

### Complexity

Under constant expected hash cost and `O(1)` key equality:

- Repeated last pair: `O(1)` time, zero map lookups, zero allocations.
- Other cached pair: `O(1)` time (two hash map lookups), zero allocations.
- Unseen pair (miss): `O(1)` map work plus one `load` call, with zero pair wrapper allocations.
- For P pairs and F live cache instances, shared rows and per-instance fields use O(P + F) space.

### Edge Cases

- Non-identical keys that compare equal by `==` hit both the last-pair slot and the nested map.
- Nullable `A`, `B` and `V` are supported: `hasLast` prevents an uninitialized cache from matching `null` keys, and
  `second in row` distinguishes a cached `null` value from an absent entry.
- A failing `load` leaves `rows` without an empty inner map for an unseen `first` key.
