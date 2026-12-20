# Visible entries in breadth-first order

## Problem

Given an ordered list of starts with blocked key sets, emit the visible entries of each reachable
vertex in breadth-first order. The first path to a vertex determines its blocked keys.
See the [function contract](design-algorithm-visible-entries.md).

## Steps

1. Start with an empty queue and an empty set of seen vertices. In order, enqueue each start
   with its initial blocked set, marking the vertex and skipping repeats.
2. While the queue is nonempty, remove its first vertex and blocked set.
3. Begin an empty list of keys. Scan the entries of the vertex in order.
   1. Emit each always-visible entry without reading its key.
   2. For each other entry, append its key to the list and emit the entry if its key is absent
      from the incoming blocked set.
4. Read the predecessors in order. If there are any, make one copy of the incoming blocked set
   extended with the listed keys. Enqueue each unseen predecessor with that set, marking it on enqueue.
5. Resume at step 2.

Empty starts emit nothing. Equal keys at one vertex do not block each other. An always-visible
entry leaves earlier blocks in place and introduces none.

## Invariants

- Each queued vertex carries the initial blocks and all keys contributed along its first path,
  excluding the vertex itself.
- Every vertex enters the queue at most once, even if a later path would expose more entries.
- Each predecessor of one vertex receives the same set. Extending it leaves sibling paths unchanged.

## Termination

On a finite graph each vertex consumes its finite entry and predecessor iterables at most once.
A cycle adds no previously seen vertex.

## Complexity

Let S count starts, V reached vertices, E predecessor occurrences and N entry occurrences.
Let B sum incoming blocked set sizes over vertices with predecessors. With constant-time equality
and hashing and constant-time incoming membership tests, expected time is O(1 + S + V + E + N + B)
excluding callbacks. Each vertex reads entries and predecessors once. Each entry needs at most
one visibility test, one key read and one emission. Each expansion copies its incoming set once.
Auxiliary space is O(1 + V + N + B) for marks, queue, keys and sets, with constant thread stack depth.
