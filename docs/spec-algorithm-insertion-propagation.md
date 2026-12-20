# Propagating an insertion to readers

## Problem

Given a start vertex, an insertion that reports whether it added a member at a vertex,
and the ordered readers of each vertex, deliver that member to each reader of each vertex
where the insertion succeeds. A reader is a vertex that receives the same member.
The caller owns the membership state described in the [function contract](design-algorithm-insertion-propagation.md).

## Steps

1. Put the start vertex in an empty queue.
2. While the queue is nonempty, remove its oldest vertex and attempt the insertion there.
3. If the member was present, continue at step 2 without reading that vertex's readers.
4. Otherwise append every reader in the supplied order, including repeats. Continue at step 2.

An existing member at the start ends the walk after one attempt.
A vertex with no readers adds no work, even when the insertion succeeds.

## Invariants

- Each queue entry represents one pending attempt, either the start or one reader occurrence.
- Attempts follow queue order. All readers of a successful insertion enter the queue before the next attempt.
- A vertex whose membership changed keeps the member for the rest of the call.

## Termination

Only finitely many vertices can gain the member and each can gain it once.
Each gain appends finitely many readers. A cycle, including a self loop, therefore runs out of work.

## Complexity

Let V count successful insertions, R count reader occurrences from those insertions and Q be the
largest queue size. There are 1 + R attempts and V reader scans. With constant work per callback
and per iterator step, time is O(1 + R) and auxiliary space is O(Q), excluding caller state.
