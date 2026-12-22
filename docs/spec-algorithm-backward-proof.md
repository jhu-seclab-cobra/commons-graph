# Backward Proof

Declarations: [backward proof design](design-algorithm-backward-proof.md). The function operates on points linked
through a caller function; it requires no Graph or Storage instance.

## Bounded proof over every backward path

### Problem

From a start point, prove that every path backward passes a check at each point, that no path ends at an unknown
predecessor set, and that some path ends at a goal point, while the caller's budget lasts. The budget is a function
that gives one unit per call and refuses when none is left. Start rule: the start is the first point on the stack.

### Steps

1. Push the start on the stack. The seen set is empty and no goal was reached.
2. While the stack is not empty, remove its newest point. When the seen set has the point, repeat step 2.
3. Add the point to the seen set and take one unit of the budget. When the budget refuses, return `false`.
4. Check the point. When the check fails, return `false`.
5. When the point is a goal, mark that a goal was reached and go to step 2.
6. Ask the predecessors of the point. When they are null, return `false`. Push them in order and go to step 2.
7. Return whether a goal was reached.

### Invariants

- A point is spent, checked and expanded at most once.
- A goal point expands nothing, so the proof does not look behind a goal.
- A `true` answer means every point reached was admitted, every non-goal point had known predecessors and at least one
  goal point was reached.
- Failure stops at a refused check or missing predecessor list, or follows exhaustion without a goal.
- The last predecessor in a list is taken first.

### Termination

Each iteration removes a point from the stack and a point expands at most once, so a structure with finitely many
points and finite predecessor lists empties the stack. The budget ends it sooner.

### Complexity

For V distinct points and A predecessor entries, expected time and space are O(V + A) because repeated predecessors can coexist on the stack. Each new point costs one budget request and at most one admission and predecessor call. For `3 → [1, 2]`, `1 → [0]`, `2 → [0]` with goal `0` the points are taken in the
order `3, 2, 0, 1` and the proof holds after four budget calls.
