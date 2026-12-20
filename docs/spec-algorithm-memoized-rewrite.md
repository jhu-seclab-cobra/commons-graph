# Rewriting vertices with a cache

## Problem

Given a root in a finite graph, replace leaves with ordered sets and return the ordered set for the root.
Retain a vertex when its children are unchanged unless the caller requires expansion.
Use [Depth-first search](glossary/glossary-algorithm.md#depth-first-search) to decide which visits
encounter an active key. See the [function contract](design-algorithm-memoized-rewrite.md).

## Steps

1. Start with an empty set of active keys and an empty map of completed results. Visit the root.
2. On a leaf visit, return its replacement without consulting either collection.
3. Read the vertex key. Return its completed result if present.
4. If the key is active, return the singleton of the vertex being visited. Leave both collections unchanged.
5. Mark the key active. Collect the children once into a set in first occurrence order.
6. Visit each child in that order. Append each member of its result to an ordered union on first occurrence.
7. Ask whether expansion is required, then remove the key from the active set.
8. If required or if the union and child set differ in membership, choose the union.
   Otherwise choose the singleton of the vertex. Record the choice under its key and return it.

With no children the union is empty. Only required expansion returns that empty set.
A change in order alone leaves membership unchanged.

## Invariants

- An active key has exactly one unfinished expansion and no completed result.
- After each child, the union contains the results so far in first occurrence order.
- Only step 8 adds a completed result, including when a child reached an active key.

## Termination

Each distinct nonleaf key expands at most once. A repeated key returns immediately.
Every expansion consumes finitely many children. Suspended visits use heap space, so the depth
of the thread stack is independent of the path length.

## Complexity

Let V count expanded keys, E supplied child occurrences including duplicates, and M the total sizes
of child results consumed in step 6, including repeated uses of completed results. With constant-time
hashing and equality, expected time is O(1 + V + E + M) excluding callbacks. Each expansion compares
sets at most once, scanning at most its distinct children when their sizes match. Auxiliary space is
O(1 + V + E + M) for active visits, child sets, unions and completed results.
