# Adding a member to a stored set

## Problem

Given a member and operations that read and replace a set in one [Storage](glossary/glossary-graph.md#storage), add the member if absent and report whether the call wrote. Concurrent additions on the same thread-safe Storage must preserve every addition and write each new member once.

## Steps

1. Read the set once, treating absence as the empty set. If it contains the member, return false.
2. Enter the [Storage critical section](design-storage-concurrency.md#storage-critical-section) and read the set again, treating absence as the empty set.
3. If the second set contains the member, leave the section and return false.
4. Otherwise write the union of the second set and the singleton member in that section. Leave the section and return true.

A read or write failure ends the call. Leaving the section after a failure releases its lock. A failed write must leave the old set intact.

## Invariants

- A call that finds its member on the first read takes no critical section.
- Only the second read determines the contents of a write. An addition between reads therefore survives.
- The union leaves both input sets unchanged. Concurrent writers use the same section, so the next writer sees the completed addition.

## Termination

The procedure has no retry. It finishes after at most two reads and one write once the section becomes available and the callbacks finish.

## Complexity

A hit takes one read and one membership test. A miss adds one read and one membership test under the lock, then at most one union and one write. With expected constant-time membership and hashing, excluding callbacks and lock wait, the work and auxiliary space are O(1) without a write and O(1 + N) for a union of N existing members with one member.
