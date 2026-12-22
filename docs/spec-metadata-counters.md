# Metadata counters

Declarations: [metadata counters design](design-metadata-counters.md). The class reads and writes the metadata of one `IStorage` and the law is pure.

## Next count

### Problem

Each scope counts from 1 and persists its count in metadata. Use one instance per metadata namespace and distinct keys for distinct counters. Successful calls advance a scope until its saved count is restored.

### Steps

1. Enter the critical section of the storage.
2. Select the counter: the root counter for a null scope; otherwise the counter of the scope in the scope map, opened at its first use with the entry name `scopeName(rootName, scope)` and the count read from that entry (0 when absent).
3. When counts are saved and the saved counts hold no entry for this counter, record its current count.
4. Set the count of the counter to the count plus one with `Math.incrementExact`.
5. Write the new count to the entry of the counter as an `IntVal`.
6. Leave the section and return the count.

### Invariants

- The root counter is opened when the object is made, from the stored value of the root entry.
- The count of a counter equals the last value the object wrote to its entry, or the stored value at the first read when it wrote none.
- Each successful `next` enters one critical section and writes once. Only a named scope needs a scope lookup.

### Termination

No loop; each call does a bounded number of steps.

### Complexity

O(1) expected time per call with a scope lookup only for a named scope and no allocation beyond the first use of a scope and the stored `IntVal`.

## Saved counts

### Problem

Let a caller undo the counts one analysis changed after it discards the analysis's storage writes, so that a later analysis of the same storage does not skip counts whose nodes were discarded and does not repeat counts of kept ones.

### Steps

1. Save. In the critical section require that no counts are saved, and start an empty record of counts.
2. Each `next` records the count of its counter before the first change in the period (Next count, step 3).
3. Close. In the critical section set each recorded counter to its recorded count and end the saving.

### Invariants

- A counter changed several times is restored to its count before the first change.
- A counter not changed keeps its count at close.
- At most one saving is open per object.

### Termination

Close visits each recorded counter once.

### Complexity

O(C) time and space for C counters changed in the period.

## Largest count law

### Problem

Merge the counts that several writers wrote to one entry with the stored count, such that no merged count is below any count that was written or stored.

### Steps

1. Among the changes that have an after-image, take the largest count; every after-image must be an `IntVal`.
2. Validate every present base as an `IntVal`, even without an after-image. Return a valid base if no after-image exists or its count exceeds the largest after-image count.
3. Otherwise return the after-image of the largest count; with no stored value and no after-image return null.

### Invariants

- The result does not depend on the order of the changes.
- A count equal to the stored count returns the after-image, which is equal to the stored value.
- A deletion (a change without an after-image) never lowers the count.

### Termination

One pass over the changes.

### Complexity

O(W) time for W changes, O(1) space.
