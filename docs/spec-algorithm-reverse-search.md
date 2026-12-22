# Bounded backward search

Terms: [graph algorithms](glossary/glossary-algorithm.md). Input and output types: [bounded backward search design](design-algorithm-reverse-search.md). The algorithm takes the predecessors of a key from a caller function; it requires no Graph or Storage instance.

## Problem

Input: a start key, a function giving the predecessors of a key, a stop test and an admit test. Output: the set of keys the search admitted and the set of keys the search stopped at.

A predecessor that the stop test accepts ends its path: it belongs to the stopped set and its own predecessors are not read. Any other predecessor that the admit test accepts is visited and expanded. A predecessor that neither test accepts is dropped. The start is not tested; it is in the visited set only when a path of admitted keys leads from it back to itself.

## Steps

1. Create an empty visited set, an empty stopped set and a pending stack holding the start.
2. While the stack is not empty, pop a key and read its predecessors in the order given.
3. For each predecessor, ask the stop test. When it accepts, add the predecessor to the stopped set and take the next predecessor.
4. Otherwise skip the predecessor when it is in the visited set. Ask the admit test; skip the predecessor when it rejects.
5. Add the predecessor to the visited set and push it.
6. When the stack is empty, return the two sets.

## Invariants

- A key enters the visited set once, when it is pushed, so each key is pushed at most once; the start is pushed once by step 1 and once more only when a cycle admits it.
- The predecessors of a key are read once per push, so an adjacency read happens once per expansion.
- The stop test runs once per predecessor read; the admit test runs once per predecessor read that is not stopped and not yet visited.
- The stop test is a function of the key, so a stopped key is never visited, and a key is not pushed after the stop test accepted it.
- The two sets do not depend on the order the pending keys are taken in: a key is visited when a path of admitted keys leads to it from the start, and stopped when the stop test accepts it and it is a predecessor of the start or of a visited key.

## Termination

Each key is pushed at most once besides the start, a finite structure has finitely many keys, and each predecessor list is finite.

## Complexity

V is the number of visited keys and P the number of predecessors read. Hash operations are expected constant time. With S distinct stopped keys, space is O(1 + V + S) and expected time O(1 + V + P). The stop test runs at most P times and the admit test at most P times. For `1 → [2, 3]`, `2 → [4]`, `3 → [4]` with the stop test accepting `3`, the search from `1` visits `2` and `4` and stops at `3`.
