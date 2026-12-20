# Scanning reachable groups

## Problem

Given a seed sequence, a scan that reports keys, the groups of each key and the members of each
group, decide whether all scans succeed and at least one group is reached. Read only the prefix
needed for that answer. The [function contract](design-algorithm-reachable-groups.md) defines the callbacks.

## Steps

1. Start with an empty queue and separate empty sets of visited keys and visited groups.
2. Scan the seed sequence. Append every reported key to the queue, including repeats.
   Return false immediately if the scan fails.
3. While the queue has an item, check cancellation and take the oldest key.
   Skip the key if already visited. Otherwise mark it and request its groups once.
4. Scan the concatenated members of new groups in order, appending keys as in step 2.
   As the scan asks for members, skip visited groups and mark each new group before opening it.
   Return false on failure. Otherwise resume step 3.
5. Return whether the visited group set is nonempty.

A key with no groups contributes nothing. A group with no members still counts as reached.
An empty seed that reports no keys gives false.

## Invariants

- The queue holds exactly the reported keys still awaiting a cancellation check, in report order.
- A visited key has had one group lookup. A visited group has had one request for members.
- Every completed scan succeeded while work continues. Failure leaves later members and groups unread.

## Termination

For finitely many reachable keys and groups, finite sequences and terminating callbacks with finite
output, every key produces groups once and every group produces members once. Each queued occurrence
is removed once unless failure or cancellation stops the walk.

## Complexity

For N seed and group members read, K reported keys and G group occurrences examined, expected time
is O(1 + N + K + G) apart from callbacks, assuming constant-time equality and hashing. Space is
O(1 + U + V + Q) for U distinct visited keys, V distinct visited groups and peak queue length Q.
The walk uses constant call stack depth.
