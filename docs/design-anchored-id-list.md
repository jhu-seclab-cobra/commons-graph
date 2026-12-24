# Anchored ID List Codec Design

## Design Overview

- **Classes:** Public object `AnchoredIdListCodec` in `edu.jhu.cobra.commons.graph` (file `AnchoredIdListCodec.kt`).
- **Relationships:** Uses [`NodeID`](design-entity.md#nodeid) and `commons-value` `IValue`, `ListVal`, and `StrVal`. Reads and writes no Graph or Storage state.
- **Abstract:** None; `AnchoredIdListCodec` is a stateless object.
- **Exceptions:** `encode` raises `IllegalArgumentException` when the ID list is empty; `decode` returns `null` for malformed input so callers apply their own domain failure.
- **Dependency roles:** Stateless compatibility codec for a nonempty ordered list of node IDs followed by one anchor node ID. Closest existing sibling: `OwnerCodec` in `NodeOwners.kt` (private `PropertyCodec` for an unordered owner set) and `LoopRecordCodec` in `record/LoopRecordCodec.kt` (positional codec that throws `IllegalStateException`).

The file lives beside `NodeOwners.kt` and `IdentityText.kt`. Steps and bounds: [Anchored ID list](spec-anchored-id-list.md).

## Class / Type Specifications

### `AnchoredIdListCodec`

Code: `AnchoredIdListCodec.kt`

- **Visibility:** Public object.
- **Responsibility:** Encode a nonempty ordered list of `NodeID`s with one trailing anchor `NodeID` into a `ListVal` of `StrVal`, and decode such a value back.
- **State:** None; safe for concurrent use.

## Function Specifications

### `encode(ids: List<NodeID>, anchor: NodeID): ListVal`

- **Visibility:** Public.
- **Responsibility:** Write `[StrVal(id_0), ..., StrVal(id_{k-1}), StrVal(anchor)]` in one pass over `ids`, keeping order and duplicates.
- **Input:** Nonempty `ids: List<NodeID>` and `anchor: NodeID`. **Output:** `ListVal` adopting one allocated backing list.
- **Errors:** `IllegalArgumentException` when `ids` is empty (`require`).
- **Verification:** `AnchoredIdListCodecTest` checks order, trailing anchor, duplicates, and empty-list rejection.

### `decode(value: IValue): Pair<List<NodeID>, NodeID>?`

- **Visibility:** Public.
- **Responsibility:** Read `(ids, anchor)` in one pass over the members of `value` when `value` is a `ListVal` of at least two `StrVal` elements, or return `null` otherwise.
- **Input:** Any `IValue`. **Output:** `Pair<List<NodeID>, NodeID>?` with the leading IDs in stored order (duplicates kept) and the last element as the anchor, or `null` when malformed.
- **Errors:** None thrown; returns `null` for a non-`ListVal`, fewer than two members, or any non-`StrVal` member.
- **Verification:** `AnchoredIdListCodecTest` checks round trips with single and repeated IDs and null returns for all three malformed forms.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.AnchoredIdListCodec

val stored = AnchoredIdListCodec.encode(listOf("b", "a", "b"), "point")
val (ids, anchor) = checkNotNull(AnchoredIdListCodec.decode(stored)) { "Malformed value: $stored" }
check(ids == listOf("b", "a", "b") && anchor == "point")
```
