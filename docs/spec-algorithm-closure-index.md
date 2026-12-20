# Indexing incoming records by predecessor

## Problem

Given starting vertices, incoming records per vertex and predecessors per record, return all
vertices reachable by following predecessors, including the starts. For each predecessor retain
every record that led to it in encounter order. See the [function contract](design-algorithm-closure-index.md).

## Steps

1. Start the [closure](spec-closures.md#closure-with-a-caller-owned-seen-set) with the starting
   vertices in order, an empty insertion-ordered set of reached vertices and an empty index.
2. For each vertex removed from the queue, read its incoming records once, in order.
3. For each record, obtain its predecessors once. For each occurrence in order, append the
   record to that predecessor's list, creating the list on first use. Offer the predecessor
   to the closure, which queues it only on first discovery.
4. When the queue is empty, return the reached set and index.

Empty starts give two empty results. A vertex with no incoming records still belongs to the
reached set. A record with no predecessors adds no entry.

## Invariants

- The reached set lists distinct starts first, followed by new predecessors in discovery order.
- Each reached vertex is pending, undergoing expansion or fully expanded exactly once.
- Each list contains one record per predecessor occurrence consumed so far, even on a cycle
  or when several vertices share a predecessor.

## Termination

With finitely many reachable vertices, each queued once, finite input iterations and terminating
callbacks, the queue empties after one expansion per reached vertex.

## Complexity

For S starting occurrences, V reached vertices, R incoming records read and P predecessor occurrences,
expected work outside callbacks is O(1 + S + V + R + P) with constant expected hashing and equality.
There are V incoming lookups and R projections. The queue occupies O(V) space. The returned set and
index occupy O(V + P) space. The call stack has constant depth.
