# Walking states by key

## Problem

Given ordered seeds, a key function and ordered expansions, visit one state per reachable key.
Use the caller's queue or stack order and report whether a goal is reached.
The [function contract](design-algorithm-state-walk.md) specifies the callbacks.

## Steps

1. Start with an empty deque and an empty set of marked keys.
2. Take each seed in order. Compute its key once. Skip a marked key, otherwise mark it and
   append the state at the back of the deque.
3. While the deque has a state, take the front state for a queue or the back state for a stack.
4. Give this state to the observer. Return true immediately if it satisfies the goal.
5. Otherwise expand the state once. Apply step 2 to its successors in order and resume step 3.
6. Return false when the deque is empty.

Empty seeds give false. Without a goal the observer receives every reached state once per key.
A matching state at the top of the initial stack gives true before any expansion.

## Invariants

- A key is marked exactly when its first representative enters the deque.
- Each marked key has one pending or visited representative. Revisiting a key cannot reorder it.
- The queue takes the earliest pending representative and the stack takes the latest.
- Every state expanded so far has failed the goal test.

## Termination

With finitely many reachable keys, finite input iterables and terminating callbacks,
each expansion permanently removes one key from pending work. Each key enters at most once.

## Complexity

For C seed and successor occurrences read and V distinct keys, expected time excluding callbacks
is O(1 + C) with constant-time hashing and equality. Each occurrence needs one key computation.
Each visited key needs one observation, one goal test and at most one expansion.
The deque and marks use O(1 + V) space and the walk has constant call stack depth.
