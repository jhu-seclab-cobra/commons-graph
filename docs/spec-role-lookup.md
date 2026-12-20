# Role lookup

Declarations: [role lookup design](design-role-lookup.md).

## Look up a position

### Problem

Given the position of a construct in some role, find the construct and the role. Positions of a construct are written once and an absent position can still appear later, so a negative answer holds only for a position that exists.

### Steps

1. Return null when the position is in the set of remembered positions.
2. Read the owner of the position. When it exists, read the position of each role for that owner in the order of the roles and stop at the first that equals the position; return the owner and that role.
3. Otherwise (no owner or no matching role) test whether the position exists. When it does, add it to the set of remembered positions. Return null.

### Invariants

- A remembered position is an existing position that matched no role, and it answers null without any call of the caller.
- A position that does not exist at the time of a null answer is not remembered, so a later lookup reads the owner and the roles again and finds the role once the position is emitted.
- A non-null answer is never remembered.
- The caller guarantees that the owner and the role of an existing position do not change; the lookup does not check it.

### Termination

The loop tries each role once.

### Complexity

O(r) time for r roles on the first lookup of a position, with one owner call and one existence call; O(1) expected for a remembered position. Space O(n) for n remembered positions.
