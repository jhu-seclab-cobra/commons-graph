# Finding the first matching ancestor

## Problem

Given a start on a finite [parent chain](spec-parent-chain.md), return the nearest parent
that matches with its immediate child on the path from the start. The [boundary](design-algorithm-matching-ancestor.md)
excludes both the boundary parent and everything above it.

## Steps

1. Set the child to the start and obtain its parent.
2. If the parent is absent, return no match.
3. If the parent is a boundary, return no match.
4. Test the parent and child in that order. On success return the parent.
5. Set the child to the parent, obtain its parent and resume step 2.

The start itself is never a candidate. A missing first parent and a first parent that is a
boundary both end the search without testing a pair.

## Invariants

- Each tested pair consists of adjacent items with the parent first.
- Every pair below the current pair has failed to match.
- The search reaches a parent only if every lower parent was below the boundary and failed to match.

## Termination

Each unsuccessful pair test moves one step toward the end of the finite chain.
A match, a boundary or an absent parent ends the search.

## Complexity

For H parents reached, the search makes H boundary tests and at most H pair tests.
It makes H parent lookups on a match or boundary and H + 1 on exhaustion.
Work outside callbacks is O(1 + H). Auxiliary space is O(1).
