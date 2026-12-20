# Recording ordered snapshots

[Types and calls](design-snapshot-log.md)

## Problem

Group observations by point. Within a point, retain the first observation of each label and
ordered key list. A read returns that point's observations in first-recorded order.

## Steps

1. Acquire the lock of this log for the entire operation.
2. For a recording, copy the keys of the supplied values in list order, applying the
   key function once per value. Pair the label with the immutable list.
3. Insert the pair into the point's insertion-ordered set, creating the set on first use.
4. For a read instead of steps 2 and 3, copy the point's pairs in insertion order.
   Return an empty list for an absent point without creating a set.
5. Release the lock on every exit.

An empty value list contributes a pair. Repeated keys within a list retain their positions.

## Invariants

- Two pairs at the same point differ in label, length or at least one key position.
- Repeating a pair leaves its position unchanged.
- Changes to an input list and subsequent recordings leave earlier reads unchanged.
- Concurrent operations on one log take effect in lock acquisition order.

## Termination

Each operation visits a finite list or set once for copying. Termination assumes
the lock becomes available and the key function, equality and hashing terminate.

## Complexity

With constant-time key extraction and scalar comparisons and expected constant-time hash
table access, a recording of n values takes O(1 + n) time and O(1 + n) temporary space,
including list hashing and comparison for one set insertion. A read of s snapshots costs
O(1 + s) time and O(s) result space. The log retains one entry per point and one pair
plus its keys per distinct snapshot at that point until the log is released.
