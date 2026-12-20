# Finding incomplete components

## Problem

Given a finite map of components, a local test and dependencies for each component, return the least
set of keys containing all locally incomplete components and all components with a null dependency,
closed under taking dependents. See the [function contract](design-algorithm-incomplete-components.md).

## Steps

1. Begin with an empty reverse index, result set and queue.
2. For each map entry, test its component once and read its dependencies once.
   1. A null dependency marks the component incomplete. For each other dependency, index the current
      key as a dependent of that dependency.
   2. If the local test succeeded or any dependency was null, add the key to the result and queue.
3. Use the [closure](spec-closures.md) to process the queue. Remove the oldest key and add each of its
   indexed dependents to the result, queuing only newly added keys. Repeat until the queue is empty.
4. Return the result.

An empty map gives an empty set. A cycle with no path to an incomplete component adds no keys.
A non-null key absent from the map has no entry that could mark it incomplete.

## Invariants

- Before the first removal, the index contains all reverse dependencies and the queue holds all initial keys.
- Every added key has a path of zero or more dependencies to an initial key.
- Each removed key has all its dependents in the result by the end of that step.

## Termination

Each result key enters the queue once, and each indexed set is finite.
At exhaustion the result contains all dependents of every member, so it is the required least set.

## Complexity

For N components and E dependency occurrences, expected time and auxiliary space are O(N + E) with
constant-time hashing and equality, excluding projection costs. The scan indexes each occurrence once.
Propagation examines each distinct reverse edge at most once and uses no component projections.
