# Followed Steps Algorithm

Types and operations: [Followed steps design](design-followed-steps.md). The log follows immutable stored values by
reference identity, retains steps on a hit, undoes a known suffix on rollback, and rejects unfamiliar values without
changing state.

## Record and Follow

### Problem

Maintain a sequence of recorded steps starting from an initial stored value `v_0` and initial label set `L_0`, where
step `i` (`0 <= i < n`) advances the stored value from `v_i` to `v_{i+1}` with label `l_i` and step key `k_i`. After
any sequence of `record` and `follow` calls:

- `labels` contains the union of `L_0` and `{l_0, ..., l_{n-1}}` in first-occurrence order.
- `follow(stored)` returns `true` if and only if `stored === v_j` for some `0 <= j <= n`, leaving the step sequence
  truncated to length `j`, `current === v_j`, every undone step `n-1` down to `j` reversed once through `onUndo`, and
  `undone` increased by `n - j`.
- `follow(stored)` returns `false` and changes no state when `stored` is not identical by reference to any `v_0..v_n`.

### Precondition

Calls come from one thread at a time. Stored values are immutable after being passed to the constructor or `record`.
Each `after` passed to `record` is distinct by reference identity from `current` and from every `v_i` still on the
stack. `onUndo` does not re-enter `record` or `follow` on the same instance.

### Steps

State: `current = initial`, `labelOrder = LinkedHashSet(initialLabels)`, empty stack `steps`, empty `IdentityHashMap`
`positions`, and `undone = 0L`.

1. `record(label, key, after)`:
   a. Set `positions[current] = steps.size`.
   b. Set `added = labelOrder.add(label)`.
   c. Push `Step(before = current, label = label, key = key, labelAdded = added)` onto `steps`.
   d. Set `current = after`.
2. `follow(stored)`:
   a. If `stored === current`, return `true`.
   b. Look up `position = positions[stored]`. If absent, return `false`.
   c. While `steps.size > position`:
      - Pop `step` from the top of `steps`.
      - Increment `undone`.
      - If `step.labelAdded`, remove `step.label` from `labelOrder`.
      - Remove `step.before` from `positions`.
      - Call `onUndo(step.key)`.
   d. Set `current = stored` and return `true`.

### Invariants

- `steps` has length `n`, and `positions` holds exactly the `n` entries `steps[i].before -> i` by reference identity.
- `current` is absent from `positions`.
- For every label `l` in `labelOrder`, either `l` was in `initialLabels` (and no step in `steps` has `labelAdded = true`
  for `l`) or exactly one step in `steps` has `label == l` and `labelAdded = true`, namely the earliest active step with
  label `l`.
- `undone` equals the total number of steps popped since construction.

### Termination

`record` performs a fixed sequence of four operations. `follow` pops at most `steps.size` entries, strictly decreasing
`steps.size` on each iteration of the loop.

### Complexity

With `m` undone steps and constant expected hash cost for `IdentityHashMap` and `LinkedHashSet`:

- `record` takes O(1) expected time and allocates one `Step` record.
- `follow` on a hit (`stored === current`) performs one reference comparison, zero map lookups, zero `onUndo` calls and
  zero allocations (O(1) time, O(0) allocation).
- `follow` on a known replaced value performs one reference comparison, one `positions` lookup and `m` loop iterations
  (O(1 + m) expected time plus `m` calls to `onUndo`).
- `follow` on an unfamiliar value performs one reference comparison, one `positions` lookup and zero `onUndo` calls
  (O(1) expected time).
- Space is O(`n` + `|labels|`), where `n` is the number of active steps on the stack.

### Edge cases

- `initial = null` and `after = null` are valid stored values; `IdentityHashMap` stores `null` by reference identity,
  so rolling back to an absent property restores `current = null`.
- Duplicate elements in `initialLabels` are deduplicated in first-occurrence order; recording an initial label sets
  `labelAdded = false`, so undoing that step leaves the label in `labels`.
- Two distinct objects that compare equal by `equals` are distinct to `follow`; only reference identity matches.
- Undoing steps removes their replaced values from `positions`, so a later `follow` of any value from the undone suffix
  returns `false`.
