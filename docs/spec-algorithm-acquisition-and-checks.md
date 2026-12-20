# Minimum children, acquisition and ancestor search

The [function contracts](design-algorithm-acquisition-and-checks.md) describe the caller operations.
The bounds below exclude their cost and assume they terminate. An exception stops the operation immediately.

## Minimum children

### Problem

Check a [Node](glossary/glossary-graph.md#node) against an optional minimum for one kind of child.
Report the exact count on failure.

### Steps

1. Read the bound once. If absent, return.
2. Read the children of the given kind once and count every element.
3. If the count is below the minimum, throw the failure supplied for the node, kind, minimum and count.

An empty sequence counts as zero. Equality satisfies the bound.

### Invariants

The count equals the number of elements consumed.

### Termination

Each step of the count consumes one element of a finite sequence.

### Complexity

For c children, time is O(1 + c) and extra space is O(1).

## Acquisition

### Problem

Return one value per key in order. Reject invalid existing values before creating any missing value.

### Steps

1. For each key in order, look it up once. Immediately validate a present value.
   Save the value or its absence at the corresponding result position.
2. In key order, fill each absent position by creating a value for that key.
3. Return the filled list.

Empty input gives an empty list. Repeated keys have separate positions.

### Invariants

- Before each lookup, every earlier present value has passed validation and no creation has run.
- During creation, each earlier position holds its final value.

### Termination

Both passes advance through a fixed finite list.

### Complexity

For n keys, time is O(1 + n) with linear list traversal. The result takes O(n) space and extra space is O(1).

## Ancestor search

### Problem

Find the first match on a finite parent chain including its start, or compute a result on exhaustion.

### Steps

1. Test the current element, initially the start. Return it if it matches.
2. Read its parent once. If present, continue at that parent with step 1.
3. Otherwise return the result of the alternative operation.

A matching start needs no parent read. A rejected start without a parent reaches step 3 directly.

### Invariants

All elements before the current one have failed the test. No later element has been tested.

### Termination

Each rejection shortens the remaining acyclic chain by one.

### Complexity

For d tested elements, time is O(d) and extra space is O(1). No visited set is needed.
