# Parent claim

Declarations: [parent claim design](design-parent-claim.md). The view operates on any `IPoset` and requires no Graph or Storage instance.

## Writing parents once

### Problem

Given a poset, a label and a parent map, record the map for a label that has no parents, accept a repeat of the same map, and refuse every other map, so that the parents of a label are fixed by the first statement and never replaced.

### Steps

1. Read the recorded parents of the label from the base poset.
2. If none are recorded, write the given map to the base poset and stop.
3. Otherwise, if the recorded parents equal the given map, stop with no write.
4. Otherwise throw `IllegalStateException`.

### Invariants

- After a call returns, the label has recorded parents, and a later call never changes them.
- A call writes to the base poset only for a label with no recorded parents.
- Every read of the view equals the same read of the base poset at that time.

### Termination

The steps are a fixed sequence of one read and at most one write.

### Complexity

O(1) calls of `getParents` and `setParents` per call; the cost of each is the base poset's. For a label `b` recorded as `{fork: a}`, the call with `{fork: a}` writes nothing and the call with `{fork: c}` throws.

### Limits

A label with an empty recorded map counts as having no parents, so a later non-empty map for it is written. The check and the write are two calls on the base poset; concurrent writers of one label need the synchronization the base poset gives them.
