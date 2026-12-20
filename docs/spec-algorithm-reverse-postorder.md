# Reverse postorder

## Problem

Return all keys reachable from one root in reverse finish order of a
[Depth-first search](glossary/glossary-algorithm.md#depth-first-search).
The caller supplies successors in traversal order under the
[function contract](design-algorithm-reverse-postorder.md).

## Steps

1. Mark the root and push it with its successor iterator. Start an empty list.
2. While the stack has a frame, inspect its iterator.
3. If a successor remains, take it. If it is new, mark it and push it with its own successor
   iterator. Resume step 2, including when the successor was already marked.
4. Otherwise pop the frame, append its key to the list and resume step 2.
5. Return a reversed view of the list.

An isolated root gives a singleton list. With successors a then b at the root and no other edges,
the result is root, b, a. A self-loop leaves the result unchanged.

## Invariants

- The marked keys are exactly the keys on the stack or in the finish list, each in one place.
- Each iterator resumes after the successor that caused the push above it.
- Each key finishes after all keys discovered from its frame. The root finishes last.

## Termination

A finite graph permits one push and one pop per reachable key. Each iterator advances once
per successor occurrence, including edges to keys still on the stack.

## Complexity

For V reachable keys and E successor occurrences, expected work is O(V + E) with constant-time
hashing, equality and iterator steps, excluding the caller's successor computation.
Each key needs one successor request. The set and list use O(V) space and the explicit stack
uses O(D) frames for maximum search depth D, apart from data retained by the iterators.
Call stack depth is constant.
