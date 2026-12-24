# Label Group Membership Design

## Design Overview

- **Classes:** None. One top-level function `groupMembership` in `edu.jhu.cobra.commons.graph.poset` (file `GroupMembership.kt`).
- **Relationships:** The function wraps a caller's group projection `(Label) -> G` and a target group `G` with one `HashMap<Label, Boolean>` and returns a memoized predicate `(Label) -> Boolean`. It reads no `IPoset`, Graph or Storage directly; the caller supplies any poset walk inside `groupOf`.
- **Abstract:** None. Group type `G` is a type parameter (may be nullable); labels are [`Label`](glossary/glossary-labels.md#label).
- **Exceptions:** None of its own; an exception from `groupOf` propagates.
- **Dependency roles:** Memoized predicate builder; callers supply the selected group and projection function.

The function holds no name from a caller's domain. It does not call `derivedLabel`, `IPoset.claimChild` or `IPoset.inheritanceOrder` because projecting a label to its group is a caller rule supplied in `groupOf`, independent of label naming or ancestor ordering. Steps and bounds: [Label group membership](spec-label-group-membership.md).

## Function Specifications

### `groupMembership(group: G, groupOf: (Label) -> G): (Label) -> Boolean`

Code: `poset/GroupMembership.kt`

- **Visibility:** Public.
- **Responsibility:** Build a memoized predicate over labels that holds when `groupOf(label) == group`.
- **Behavior:** Holds one `HashMap<Label, Boolean>` for the lifetime of the returned predicate. On each call with `label`, returns the cached answer if present; otherwise evaluates `groupOf(label) == group`, stores the result (whether `true` or `false`), and returns it.
- **Input:** `group: G` (the selected group value), `groupOf: (Label) -> G`. **Output:** `(Label) -> Boolean`. **Errors:** None.
- **Cost:** One `groupOf` call and one map insertion per distinct label queried; expected O(1) lookup on repeated queries.
- **Verification:** `GroupMembershipTest` checks matching, non-matching and null-projected labels, and verifies that `groupOf` runs once per distinct label for both `true` and `false` answers.

## Exception / Error Types

The declaration introduces no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.poset.Label
import edu.jhu.cobra.commons.graph.poset.groupMembership

val selected = Label("group_a")
val inSelected = groupMembership(selected) { label -> label.takeIf { it.core.startsWith("group_") } }
check(inSelected(Label("group_a")))
check(!inSelected(Label("group_b")))
```
