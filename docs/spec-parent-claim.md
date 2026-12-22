# Parent claim

Declarations: [parent claim design](design-parent-claim.md). The view operates on any `IPoset` and requires no Graph or Storage instance.

## Writing parents once

### Problem

For serialized claims, accept any map while the recorded map is empty. Thereafter accept only an equal map.

### Steps

1. Read the recorded parents of the label from the base poset.
2. If none are recorded, write the given map to the base poset and stop.
3. Otherwise, if the recorded parents equal the given map, stop with no write.
4. Otherwise throw `IllegalStateException`.

### Invariants

- A nonempty recorded map remains fixed through this view. An empty map leaves the next write unrestricted.
- A call writes to the base poset only for a label with no recorded parents.
- Every read of the view equals the same read of the base poset at that time.

### Termination

The steps are a fixed sequence of one read and at most one write.

### Complexity

O(1) calls of `getParents` and `setParents` per call; the cost of each is the base poset's. For a label `b` recorded as `{fork: a}`, the call with `{fork: a}` writes nothing and the call with `{fork: c}` throws.

### Limits

Serialize the complete check and write across writers of one Label. Separate locks on the base calls allow interleaving.
