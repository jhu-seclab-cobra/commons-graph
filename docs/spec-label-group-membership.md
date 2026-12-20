# Label group membership

Declaration: [label group membership design](design-label-group-membership.md). The function memoizes a caller's group projection over labels and requires no Graph or Storage instance.

## Testing cached group membership

### Problem

Given a selected group value `group` and a projection `groupOf: (Label) -> G`, return a predicate `(Label) -> Boolean` that holds when `groupOf(label) == group` and computes `groupOf` at most once per distinct label for the lifetime of the predicate.

### Steps

1. Allocate an empty `HashMap<Label, Boolean>` owned by the returned predicate.
2. When the predicate is called with `label`, look up `label` in the map.
3. If present, return the stored boolean without calling `groupOf`.
4. Otherwise compute `groupOf(label) == group`, store the boolean under `label` in the map, and return it.

### Invariants

- Each distinct label queried triggers `groupOf` exactly once across all calls to the predicate, whether the result is `true` or `false`.
- The map is owned by one predicate instance; separate calls to `groupMembership` share no state.
- Equality follows Kotlin `==`, so a `null` projection matches a `null` target group and does not match a non-null target group.

### Termination

Each call performs one hash lookup and, on a miss, one call to `groupOf` and one insertion.

### Complexity

Expected O(1) time per repeated label, and one `groupOf` call plus expected O(1) time per newly seen label. Space is O(U) for U distinct labels queried during the predicate's lifetime.
