# Walking the slots of nested containers

## Problem

Given ordered seeds, a container test, stable identifiers and the [slot operations](design-algorithm-container-slots.md),
bind each nonempty read in slot order. Expand only the first container for each identifier, in breadth-first order.

## Steps

1. Start the [closure](spec-closures.md#closure-with-a-caller-owned-seen-set) with empty marks.
   Offer the containers among the seeds in order. An offer marks the identifier and queues the
   container only on its first occurrence.
2. Remove the oldest pending container. Snapshot all its slots in order before the first read.
3. Read each slot in the snapshot once. Skip an empty result. Otherwise bind the slot to the
   whole result, then offer the containers among its values in order before reading the next slot.
4. Repeat from step 2 while a container remains.

Without container seeds there are no reads. A container with no slots has no successors.
A binding can change the slots of a later container before that container takes its snapshot.

## Invariants

- The queue holds the first representative of each marked identifier still awaiting expansion.
- Removing repeated occurrences at insertion preserves the order of first removals in a FIFO queue.
- Changes to the current container's slots during a read or binding leave the snapshot intact.
- A value can participate in a binding even when it fails the container test or repeats an identifier.

## Termination

Each reachable identifier permits one expansion. Finite seeds, finitely many reachable identifiers,
finite slots and results, and terminating callbacks therefore exhaust the queue.

## Complexity

Let V count seed and result occurrences, K distinct container identifiers, S slots read and M the
largest snapshot. Each occurrence has one container test and each container occurrence one identifier
lookup. Each distinct identifier has one slot enumeration. Each nonempty read has one binding.
With constant expected hashing and equality, work outside callbacks is O(1 + V + S).
The queue and marks take O(K) space and the current snapshot takes O(M) space.
The walk retains one read result at a time and uses constant call stack depth.
