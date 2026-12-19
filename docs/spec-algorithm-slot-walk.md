# Slot walk

Terms: [graph algorithms](glossary/glossary-algorithm.md). Input and output types:
[slot walk design](design-algorithm-slot-walk.md), [slot path design](design-algorithm-slot-path.md). The walk works
on values and slots chosen by the caller; it requires no Graph or Storage instance.

## Walking the pairs of a value and a slot

### Problem

A caller reads values at the slots of a slot path. A read at one slot returns values, and each value continues at the
successors of that slot: a value at a null successor has reached the end of the path and is delivered, a value at
another successor must be read there. The same value can reach the same slot along several paths. Read each distinct
pair of a value and a slot once, in the order the pairs first reach the front of a first-in first-out queue, and leave
the read itself, its open reads and the delivery to the caller.

### Steps

1. Keep an empty queue of pairs and an empty set of read pairs. The caller makes its first read before the walk and
   passes the values it found and the slot it read at to `advance`; a caller with start pairs calls `offer` for each.
2. `advance(values, slot, deliver)` takes the successors of the slot (the end edge alone for a null slot). For each
   value in order and each successor in the order of the set, it calls `deliver(value)` at a null successor and
   queues the pair of the value and the successor otherwise.
3. `drain(read)` removes the first pair of the queue. When the pair of the key of its value and its slot is already
   in the set of read pairs it takes the next one; otherwise it adds the pair to the set and calls `read(value, slot)`.
4. The read calls `advance` with what it found, which can queue pairs. Repeat step 3 until the queue is empty.

### Invariants

- A pair is read at most once, however many times it was queued, and a pair is read at its first removal.
- The queue is first in, first out, so pairs are read in the order they were first queued.
- A value reaches `deliver` only through `advance`, once for each value and null successor, and a value reaches the
  queue only through `advance` or `offer`; the walk returns nothing else.
- The walk never calls the key function or the read for a value more often than a pair of it is removed.

### Termination

The set of pairs is finite when the values the reads produce are finite in number and their keys finite, because the
slots are the finitely many slots of the path. Each removal either reads a new pair, which can happen only as often as
there are distinct pairs, or drops a queued one. Each read queues finitely many pairs, so the queue empties. A
caller whose read creates values with a new key forever does not terminate.

### Complexity

For P distinct pairs read, Q queue entries and D deliveries: O(Q) expected time for the queue, the set and the key
function, with constant-time hashing, one call of `read` for each of the P pairs, and one call of `deliver` for each
of the D delivery occurrences. Space is O(Q) for the queue and O(P) for the set. The queue is not copied. A value that
reaches the end of the path at once costs one call of `deliver`; a pair queued twice costs one read and two removals.
For the path `a → b → end` and one value `x` found at `a`, the walk reads `x` at `a` once, queues what that read
finds at `b`, and delivers what the read at `b` finds.

### Errors

A slot that has no entry in the successor map of the path raises `NoSuchElementException` from `advance`. This
includes a slot that occurs only among the successors of other slots; a path built by `prependSlots` and
`concatenateSlots` from the empty path has an entry for every slot it holds.
