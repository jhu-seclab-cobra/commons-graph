# Observed Images Specification

Declarations: [Observed images design](design-observed-images.md).

## Node Image

### Problem

Give the image of node `id` so that the buffer that allocated the node is reported before the caller reads the fixed image, and an image the caller already holds costs no read.

### Steps

`lookupNode(id, found, read)`:

1. When `found()` is not null, return it.
2. Call `identity(id)`: with an observer it reports `{nodeSupplier(id)}` when the node has one; plain reads report nothing.
3. Return `read()`.

### Invariants

- `read` runs at most once, and only after `identity`.
- A found image reports nothing.

### Complexity

O(1) beyond `found` and `read`: one supplier lookup.

## Edge Image

### Problem

Give the image of edge `id`, or none when the caller does not own the edge, with the buffers of the edge and of both endpoints reported before the caller resolves the endpoints.

### Steps

`captureEdge(id, acceptTag, reserved, resolveSource, resolveTarget, image)`:

1. Read the structure `(src, dst, tag)` of `id`.
2. When `acceptTag(tag)` is false, return null.
3. Call `identity(src)` and `identity(dst)`.
4. Call `resolveSource(src)` and then `resolveTarget(dst)`.
5. Read the contents of `id` once, drop the keys `reserved` into a new mutable map, and return `image(source, target, tag, contents)`.

### Invariants

- A refused tag costs the structure read and nothing else.
- Both endpoints are observed before either is resolved, so a resolution that reads the endpoint sees the buffers it depends on already reported.
- The contents are read once; the map belongs to the caller and no reserved key is in it.

### Complexity

Two supplier lookups, three storage reads and one pass over the contents.

## Observed Read

### Problem

Read a value of the storage and report the buffers that supplied it, when the caller asked to observe.

### Steps

1. Without an observer, or when the storage has no interpretation view, return the plain read of the storage; report nothing.
2. Otherwise take the supplied read of the interpretation view, report its suppliers to the observer once, and return its value.

### Invariants

- A supplied read calls the observer once per read, with the empty set when no buffer supplied the value, and a plain read never.
- `exactOutgoing` is null for plain reads and supplied for observed reads.

### Complexity

One storage read per call.
