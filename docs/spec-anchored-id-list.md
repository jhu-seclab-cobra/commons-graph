# Anchored ID List Codec

Declaration: [anchored ID list codec design](design-anchored-id-list.md). The codec translates a nonempty ordered list of [`NodeID`](design-entity.md#nodeid)s with one trailing anchor `NodeID` to a `ListVal` of `StrVal` and back without touching any Graph or Storage instance.

## Encode

### Problem

Given a list of node IDs `ids` and an anchor node ID `anchor`, produce a `ListVal` whose elements are `StrVal` values for each member of `ids` in order followed by `anchor`, or reject an empty `ids`.

### Steps

1. Require `ids` to be nonempty; otherwise fail with `IllegalArgumentException`.
2. Allocate one list of capacity `|ids| + 1`.
3. Append `StrVal(id)` for each `id` in `ids` in order, then append `StrVal(anchor)`.
4. Wrap the allocated list directly in `ListVal` and return it.

### Invariants

- Order and duplicates of `ids` are preserved, and `anchor` is the last element.
- Each string is canonicalized once through `StrVal`.

### Complexity

`O(|ids|)` time and space in one pass, with no extra list copy beyond the returned `ListVal` backing list.

## Decode

### Problem

Given an `IValue` `value`, return `(ids, anchor)` when `value` is a `ListVal` of at least two `StrVal` elements, or return `null`.

### Steps

1. If `value` is not a `ListVal` or holds fewer than 2 elements, return `null`.
2. Allocate `ids` of capacity `|value| - 1`.
3. For each index from `0` to `|value| - 2`: if the element is not a `StrVal`, return `null`; otherwise append its `core` to `ids`.
4. If the last element is not a `StrVal`, return `null`; otherwise return `Pair(ids, last.core)`.

### Invariants

- `decode(encode(ids, anchor))` returns `Pair(canonical(ids), canonical(anchor))` for every nonempty `ids`.
- Malformed values never throw and allocate at most `|value| - 1` strings before returning `null`.

### Termination

One bounded loop over a finite list.

### Complexity

`O(|value|)` time and space in one pass, with no extra copy of `ids`.
