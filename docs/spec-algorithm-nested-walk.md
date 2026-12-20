# Walking nested lists

## Problem

Given a finite nesting of ordered lists, report each item before its value, each leaf at its position
and each list after its items. Each occurrence counts, even when two items lead to the same list.
The [function contract](design-algorithm-nested-walk.md) gives the projections.

## Steps

1. Push a frame holding the root and its item iterator.
2. While a frame remains, inspect the top frame.
   1. If its iterator is exhausted, remove the frame, report its list as finished and resume step 2.
   2. Take the next item and obtain its value from the item event. Read the kind of that value once.
   3. If the kind selects a nested list, push a frame holding that list and its iterator.
      Otherwise report the value and its kind as a leaf.

An empty list produces only its exit. Entering the root produces no item event.

## Invariants

- Frames follow the active path of the [Depth-first search](glossary/glossary-algorithm.md#depth-first-search).
- Each suspended iterator resumes after the item that selected the next frame.
- Every item before the next item in the top frame has finished, including all nested exits.

## Termination

Each step consumes one item or removes one frame. Each item creates at most one frame in the finite nesting.

## Complexity

For N item occurrences and maximum depth D including the root, the walk takes O(N + 1) time excluding
caller work and kind membership tests. It uses O(D) space for frames, excluding iterator contents.
It reads one iterator per list, projects and classifies each item once, and reports at most one leaf per item.
