# Three-Valued Reachability

Declarations: [three-valued reachability design](design-algorithm-three-valued-reach.md). The function operates on
states linked through a caller function; it requires no Graph or Storage instance.

## Reachability with an open miss

### Problem

From a start state, answer whether a goal state is reached by a path of at least one step. A miss is definite only when
every state the search reached has fully known neighbors; a miss with an incomplete state is open and answers `null`.
A goal reached through an incomplete state is still `true`. Start rule: the start is asked for incompleteness and is
tested as a goal only when a path returns to it.

### Steps

1. Ask whether the start is incomplete and keep the answer as the open mark.
2. Search breadth first as [positive-length search](spec-positive-search.md) does. Test each distinct neighbor: when it
   is a goal, return `true`.
3. A neighbor that is not a goal is asked for incompleteness; when it is incomplete, set the open mark.
4. When the search ends with no goal, return `null` when the open mark is set and `false` otherwise.

### Invariants

- The answer is `true` exactly when some state reachable by a path of at least one step is a goal.
- The answer is `null` only when no goal is reachable and the start or a reached state is incomplete.
- Test each distinct neighbor once. A non-goal start reached again gets a second incompleteness check.
- A goal neighbor is not asked for incompleteness.

### Termination

As [positive-length search](spec-positive-search.md): each state is queued at most once and the structure is finite.

### Complexity

For D distinct neighbors among A entries read, make D goal tests and at most D + 1 incompleteness checks. Expected time is O(1 + A) and space O(1 + D). For `0 → 1 → 2` with goal `7` and `2` incomplete the search tests `1` and `2`, finds no goal and answers
`null`; with no incomplete state it answers `false`.
