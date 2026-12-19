# Exact attachment

Functions: [design](design-exact-attachment.md). They attach a child under an exact key when the storage supports it and
tell the caller when it does not. The index, the key and the conflict rule are those of
[exact adjacency](design-exact-adjacency.md).

## Capability check

### Problem

Given a storage and the projection a caller expects, tell whether the storage attaches under exactly that projection.

### Steps

`supportsExactAttachment(projection)`:

1. Return true when the storage is an `ExactAdjacencyStorage` and its `attachmentProjection` equals `projection`.
2. Otherwise return false; a null `attachmentProjection` equals no projection.

### Invariants

- A storage that reports true accepts `attachExact`; a plain storage and a storage with another or no attachment
  projection report false.
- The answer reads no row and changes nothing.

### Termination and complexity

One type check and one comparison.

## Attachment or unsupported

### Problem

Given a storage, the projection a caller expects, a source row, a target row and the properties of a new Edge, attach
when the storage supports it and tell the caller when it does not, so that the caller falls back to its own insertion.

### Steps

`attachExactOrNull(projection, source, target, properties)`:

1. When `supportsExactAttachment(projection)` is false, return null.
2. Call `source()`, then `target()`, then `properties()`.
3. Return `attachExact(source, target, properties)` of the results.

### Invariants

- The result is null exactly when step 1 returns, and then no lambda has run and no row has been read or changed.
- On a supported storage each lambda runs once, in the order of step 2, before the attachment.
- A matching key attached to another target fails inside `attachExact` before any mutation, so the storage is unchanged;
  the caller owns the target also then.
- A repeated attachment of the same target returns the same row and leaves the existing Edge's properties unchanged.

### Termination

One check, three lambda calls at most and one attachment.

### Complexity

One check plus the cost of `attachExact`; the three lambdas add the caller's own lookups, which an unsupported call
skips.
