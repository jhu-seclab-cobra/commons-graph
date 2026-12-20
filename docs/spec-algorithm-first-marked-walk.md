# Keeping the first marker for each key

## Problem

Given a start vertex and marker, a vertex key, ordered incoming pairs of vertices and markers,
and a test on the current and incoming vertices, return one pair per reached key.
The result keeps both the vertex and the marker of the first pair removed for that key.
The [function contract](design-algorithm-first-marked-walk.md) defines the input.

## Steps

1. Start with an empty insertion-ordered map. Queue the start vertex with its marker.
2. While the queue has a pair, remove the oldest pair and compute its vertex key.
3. Insert the pair under that key if absent. If the key was present, continue at step 2.
4. Read the incoming pairs of the inserted vertex in order. For each pair, test the inserted
   vertex and the incoming vertex. Append the pair exactly when the test succeeds.
5. Repeat from step 2. When the queue is empty, return the map values in insertion order.

With no accepted incoming pair at the start, the result contains only the start pair.
A rejected pair leaves its key available to a later accepted pair.

## Invariants

- The map contains the first pair removed for each key seen so far, in order of first removal.
- The queue contains all admitted pairs awaiting removal in the order they were admitted.
- Only the first pair removed for a key supplies incoming pairs. A cycle cannot replace its marker.

## Termination

Each of the finitely many reached keys supplies one finite sequence.
Every entry is removed once, even when several entries have the same key.

## Complexity

Let V count reached keys, E count incoming pairs read, A count accepted pairs and Q be the
largest queue size. There are V sequence requests, E tests and 1 + A key computations and
map insertion attempts. With constant cost per callback and iterator step and expected constant
cost per map operation, time is O(V + E). Space is O(V + Q), including the V returned pairs.
