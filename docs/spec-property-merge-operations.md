# Property Merge Operations Specifications

Types: [Property merge operations design](design-property-merge-operations.md). The merge laws: [Merge law specifications](spec-graph-merge.md).

Both operations take the base value and each writer's before-image and after-image; null is an absent key.

## Member Merge

### Problem

Given the base value of a set-valued property and the changes of several writers, find the merged value, or the member whose changes oppose. Correct when each writer's change is read against its own before-image, a member no writer changes keeps its base state, and the result does not depend on the order of the writers or on repeated writers.

### Precondition

`read` returns the members of a stored value and `write` returns a stored value of given members; `read(write(S))` equals `S`. `options` states the four flags of `MemberMergeOptions`.

### Steps

1. Let `creates` be true when a writer's before-image is absent and its after-image is present, and `deletes` when a writer's before-image is present and its after-image is absent. When `failOnCreateAndDelete` holds and both are true, fail the whole set.
2. Read the members of the base, and of each before-image and after-image; an absent key has no member.
3. For each writer, its additions are `after - before`. Collect their union `A`.
4. When `applyRemovals` holds, each writer's removals are `before - after`; collect their union `R`. If `A` and `R` share a member, fail the whole set. Without `applyRemovals`, `R` is empty.
5. The merged members are `(base + A) - R`.
6. Return the result of the first case that holds:
   1. `deleteDropsEmptyKey` holds, `deletes` is true and no member is left: the absent key.
   2. The merged members equal the base members, and either the base is present or no created key is to stay (`createdEmptyKeyStays` is false or `creates` is false): the base object.
   3. Otherwise `write` of the merged members.

### Invariants

- A member no writer changes keeps its base state, whatever the writers' before-images held.
- Two writers adding one member, or removing one member, give the same result as one writer.
- With `applyRemovals` false, no member is removed and no conflict is raised for a member.
- `write` runs only for a result that differs from the base members, or from the base key presence.

### Termination

One finite pass over W writers and their finite member sets.

### Complexity

Expected O((W + 1) * (1 + S)) time and space for at most S members per image, the base included, assuming constant-time member hashing, plus the cost of `read` for the 2W + 1 images and of `write` once. A caller whose `read` serves repeated images from a cache decodes each distinct value once.

### Edge cases

- With no change, the result is the base object, absent for an absent base.
- A writer creating an empty set over an absent base gives the empty value when `createdEmptyKeyStays` holds, and the absent key otherwise.
- One writer deleting and no member left gives the absent key under `deleteDropsEmptyKey`; with the flag false and a base that is not empty, the empty value is written.

## Equal-Result Merge

### Problem

Given the base value of a property and the changes of several writers, find the result all changing writers agree on, or the writers whose results differ. Correct when "agree" is the supplied equality `same`, the base keeps its own object when the result equals it, and the least after-value under the supplied order is kept so the result does not depend on the order of the writers.

### Precondition

`same` is an equivalence on values and absent keys, and an absent key equals only an absent key. `order` is a total order on present values that gives equal values an order, so the least is one of them.

### Steps

1. Keep the writers whose before-image `same` calls different from their after-image. With none, return the base.
2. Let `v` be the after-value of the first kept writer. If `same(v, after)` fails for some kept writer, fail the whole set.
3. If `same(v, base)` holds, return the base object.
4. If `same(before, base)` fails for some kept writer, fail the whole set: the base moved away from that writer's read.
5. If `v` is absent or one writer is kept, return `v`. Otherwise return the least of the kept after-values under `order`.

### Invariants

- The calls of `same` run in the order of the steps: each writer's before-image against its after-image, then `v` against each after-value (the first against itself included), then `v` against the base, then each before-image against the base, in the order of `changes`.
- A writer that changes nothing never fails the merge, even against a moved base.
- An absent before-image equals only an absent base, so a writer that read an absent key fails against a present base, even a base with no content.

### Termination

At most `3W + 1` calls of `same` and one pass of `order` over W writers.

### Complexity

O(W) calls of `same` and O(W) comparisons of `order`, plus one list of the kept writers. The cost of one `same` is the caller's; a caller that decodes a value for `same` keeps a per-call cache and decodes each distinct value once.

### Edge cases

- A sole writer on the base returns its after-value; a caller that tests identity before the call skips the calls of `same` for it.
- Writers that all delete the key give the absent key; a deletion against a present result is a different result and fails.
