# Label lookup algorithms

The [Label hierarchy](glossary/glossary-labels.md#label-hierarchy) supplies named parents.
The caller selects one parent at each step or supplies an order separately.
See the [model](model.md) for the two bounds and [lookup design](design-label-lookups.md) for the interfaces.

## Stored identity

### Problem

Return the stored ID of a [label](glossary/glossary-labels.md#label). Only a structural bound may lack a row.

### Steps

1. Read the ID once and return it if present.
2. Return null for either structural bound.
3. Report a missing label.

### Invariants

The lookup creates no row. A stored bound retains its ID.

### Termination

One storage read decides the result.

### Complexity

One ID lookup and O(1) extra space, excluding error text.

## First present result

### Problem

Find the first non-null result on a finite parent chain through an inclusive stop, optionally skipping the start.

### Steps

1. Set the current element to the start.
2. Unless this is the excluded first step, read the current element once and return any non-null result.
3. If the current element equals the stop, return null.
4. Ask for its parent once. Return null if absent. Otherwise continue at step 2 with that parent.

An excluded start equal to the stop causes no read. An empty collection counts as present.

### Invariants

Every earlier eligible read returned null. No parent of the stop or of a successful read is requested.

### Termination

Each advance shortens the remaining finite chain by one.

### Complexity

For h visited elements, at most h reads and h parent requests, O(h) time for constant-time callbacks
and equality, and O(1) extra space.

## First group in order

### Problem

Select all records of the first supplied key with records, preserving their input order.

### Steps

1. For each record, obtain its key once and append the record to that key's list in a map.
2. For each key in the supplied order, look it up once and return its list if present.
3. Return an empty list.

An empty order or empty input gives an empty list.

### Invariants

Each list contains exactly the records of its key in encounter order.
Every key passed over in step 2 has no records.

### Termination

Each step consumes a finite input once at most.

### Complexity

For n records and p keys examined, expected time is O(n + p) with constant-time projection and hashing
and expected constant-time map operations. One map and one list per distinct record key use O(n) space.
