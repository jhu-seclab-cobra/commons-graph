# Finding terminal vertices on demand

## Problem

Given ordered starts, vertex keys, a stopping test and ordered predecessors, yield the first matching
vertices along predecessor paths. Share visits across starts and suspend at each match.
See the [function contract](design-algorithm-terminal-vertices.md).

## Steps

1. On first demand, create an empty stack and an empty set of seen keys.
2. Take the next start in input order. End if none remains.
3. If the start has a new key, mark it and push the start.
4. While the stack has entries, pop its last vertex.
   1. If the vertex matches, yield it. Resume at step 4 only on further demand.
   2. Otherwise read its predecessors once in input order. For each new key, mark it and push its vertex.
5. Return to step 2.

Empty starts yield nothing. A vertex without predecessors ends its path even if it fails the test.
When two pending vertices lead to the same key, the first push determines which vertex represents it.

## Invariants

- Each seen key belongs to exactly one pending or previously popped vertex.
- The stack holds work from only one start. The most recently pushed vertex is next.
- Every pop runs the test once. A match yields once with no predecessor read.

## Termination

For finitely many starts and reachable keys with finite predecessor lists, each key causes at most
one push and one pop. Cycles add no repeated key. A consumer can stop at any yield.

## Complexity

For S starts consumed, V keys discovered and E predecessor occurrences read, expected time is
O(1 + S + V + E) apart from callbacks with constant-time hashing and equality. Auxiliary space is
O(1 + V) per iteration. The explicit stack keeps thread stack depth independent of path length.
