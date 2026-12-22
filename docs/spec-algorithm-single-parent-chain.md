# Single-Parent Chain

Declarations: [single-parent chain design](design-algorithm-single-parent-chain.md). The class operates on states linked
through a caller function; it requires no Graph or Storage instance.

## Walk along the only parent

### Problem

From a start state, follow the parents of each state while it has exactly one parent that was not met before, and tell
how the walk ended: at a root, at a repeated key, at a state with two or more parents or at a state whose parents are
unavailable. The parents of a state are asked only when a consumer asks for the state after it. Start rule: the start
is the first state; its key counts as met from the first state on when the caller says so, and otherwise counts only
when a later state has the key.

### Steps

1. Create the set of met keys. When the start counts, add its key.
2. Give the current state, starting with the start.
3. Ask the parents of the current state. When they are null, end with `UNAVAILABLE`. When the list is empty, end with
   `ROOT`. When it holds two or more, end with `FORKED`.
4. Take the only parent. When its key is already in the set, end with `REPEATED`; the parent is not given.
5. Add the key of the parent, make the parent the current state and go to step 2.

### Invariants

- Each key is added once and each given state after the start has a key not met before.
- The parents of a state are asked at most once, after the state was given and the consumer asked for the next
  state; a consumer that stops after a state asks none for it.
- The end reason is set when the sequence ends and not before.
- A given state other than the first is the only parent of the state before it.

### Termination

Each given state after the start adds a key to the met set that the set lacked, so a structure with finitely many
distinct keys ends the walk after at most one state more than it has keys (the extra state is an uncounted start that
the walk gives again).

### Complexity

L yielded states cost O(L) time and space on exhaustion. Count one key test per sole parent and one for a counted start, including the final rejected repeat. For `0 → 1 → 2` with no parents of `2` the states are `0, 1, 2` and the end is `ROOT`. For `0 → 1 → 0`
with a counted start they are `0, 1` and the end is `REPEATED`, and with an uncounted start `0, 1, 0` and `REPEATED`.
