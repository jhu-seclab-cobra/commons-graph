# Positioned Tag Codec Design

## Design Overview

- **Classes:** Public `PositionedTagCodec` in `edu.jhu.cobra.commons.graph` (file `PositionedTagCodec.kt`).
- **Functions:** Public top-level `writeLengthPrefixed` and `readLengthPrefixed` in the same file.
- **Relationships:** Uses [`NodeID`](design-entity.md#nodeid) and depends on no Graph or Storage state. Sibling of `AnchoredIdListCodec.kt` and `CellCoordinates.kt`.
- **Abstract:** None; `PositionedTagCodec` takes its single-endpoint and pair-endpoint prefixes as constructor parameters.
- **Exceptions:** `PositionedTagCodec` constructor raises `IllegalArgumentException` on empty or overlapping prefixes; `decode` raises `IllegalStateException` on malformed text; `readLengthPrefixed` returns `null` on malformed framing.
- **Dependency roles:** Stateless text codec for length-prefixed components and positioned-edge endpoint suffixes. The caller owns its delimiter, prefix strings, edge types and domain wrapper; the codec owns framing and splitting.

Steps and bounds: [Positioned tag codec](spec-positioned-tag-codec.md).

## Class / Type Specifications

### `PositionedTagCodec`

Code: `PositionedTagCodec.kt`

- **Visibility:** Public class.
- **Constructor:** `PositionedTagCodec(singlePrefix: String, pairPrefix: String)`. Both prefixes must be nonempty and prefix-free (neither starts with the other).
- **State:** `singlePrefix` and `pairPrefix` only; immutable and safe for concurrent use.

## Function Specifications

### `writeLengthPrefixed(text: String): String`

- **Visibility:** Public top-level.
- **Responsibility:** Return `"${text.length}:$text"` so a reader slices `text` by length without treating colons inside `text` as delimiters.

### `readLengthPrefixed(text: String, offset: Int = 0, minimumLength: Int = 0): Pair<String, Int>?`

- **Visibility:** Public top-level.
- **Responsibility:** Read one length-prefixed component at `offset` and return `(component, nextOffset)`, or `null` when `offset` is out of range, the colon or length is missing, the length is not a non-negative decimal `Int`, is below `minimumLength`, or exceeds the remaining text.

### `PositionedTagCodec.empty: String`

- **Visibility:** Public property (`""`).
- **Responsibility:** Encoded text of the no-endpoint form.

### `PositionedTagCodec.encodeSingle(node: NodeID): String`

- **Visibility:** Public.
- **Responsibility:** Return `"$singlePrefix$node"`.

### `PositionedTagCodec.encodePair(first: NodeID, second: NodeID): String`

- **Visibility:** Public.
- **Responsibility:** Return `"$pairPrefix${first.length}:$first$second"` in one string construction.

### `PositionedTagCodec.decode(text: String, errorPrefix: String = "Malformed endpoint text"): List<NodeID>`

- **Visibility:** Public.
- **Responsibility:** Return `[]` for `""`, `[id]` after `singlePrefix`, or `[first, second]` after `pairPrefix` where `first` is length-prefixed with length at least 1 and `second` is the nonempty remainder.
- **Errors:** Throws `IllegalStateException("$errorPrefix: $text")` for an unknown form, an empty single ID, a malformed/overflowing/below-minimum/out-of-bounds length, or an empty second ID.
- **Verification:** `PositionedTagCodecTest` checks literal expected strings, round trips across all three forms, embedded colons, every malformed input, standalone length framing, and prefix validation.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.PositionedTagCodec
import edu.jhu.cobra.commons.graph.readLengthPrefixed
import edu.jhu.cobra.commons.graph.writeLengthPrefixed

val codec = PositionedTagCodec(singlePrefix = "n:", pairPrefix = "e:")
val text = codec.encodePair("a:b", "c:d") // "e:3:a:bc:d"
check(codec.decode(text) == listOf("a:b", "c:d"))

val framed = writeLengthPrefixed("a:b") + "tail" // "3:a:btail"
check(readLengthPrefixed(framed, offset = 0, minimumLength = 1) == ("a:b" to 5))
```
