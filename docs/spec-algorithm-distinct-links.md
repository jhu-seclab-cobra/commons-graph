# Linking distinct sources

[Function contract](design-algorithm-distinct-links.md)

## Problem

Given a finite ordered input, a key function, a target key and a set of keys already linked,
invoke an action on the first source of each new key except the target key. Preserve encounter order.

## Steps

1. Read the next source. Stop when the input ends.
2. Compute its key once. If the key equals the target key, resume at step 1.
3. Insert the key into the set. If it was already present, resume at step 1.
4. Invoke the action on this source before requesting the next source. Resume at step 1.

An empty input leaves the set unchanged. A skipped key remains available for a later
target if it was absent on entry.

## Invariants

- After each iteration the set contains the initial keys and exactly the keys linked so far.
- Each action receives the first eligible occurrence of its key.

## Termination

Each iteration consumes one source. The key function and action must terminate.

## Complexity

For n sources and d new eligible keys, there are n key calls and d actions.
With constant-time callbacks and expected constant-time set operations, time is O(n)
and the set grows by O(d). The walk uses O(1) space outside the set.
