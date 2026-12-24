# Framed Digest Design

## Design Overview

- **Classes:** None. Top-level functions in `edu.jhu.cobra.commons.graph` (file `FramedDigest.kt`): `framedDigestHex`, `framedTextDigestHex`, `framedSortedDigestHex`, `framedKeyedBytes`, `String.codeUnitBytes`, and `File.framedFileParts`.
- **Relationships:** `framedFileParts` yields byte parts that `framedDigestHex` reads; `framedKeyedBytes` produces one concatenated byte part from `(key, bytes)` pairs; `String.codeUnitBytes` encodes one text part into big-endian UTF-16 bytes. A caller puts its own parts before, between or after them in one sequence.
- **Abstract:** None.
- **Exceptions:** `IllegalArgumentException` for a byte count outside 1 to 32, for a path that is neither a directory nor a regular file, and for a text longer than `Int.MAX_VALUE / Char.SIZE_BYTES` in `codeUnitBytes`.
- **Dependency roles:** `MessageDigest.updateFramed` and `String.encodeGeneralizedUtf8` of commons-value frame and encode the parts (the identity bytes page of the commons-value documentation).

The functions turn a list of byte parts into a short hexadecimal identity. They hold no name from a caller's domain and no fixed length: a caller states the number of bytes it keeps and encodes its own text parts. Algorithm steps and bounds: [Framed digest](spec-framed-digest.md).

## Function Specifications

### `framedDigestHex(parts: Sequence<ByteArray>, byteCount: Int): String`

Code: `FramedDigest.kt`

- **Visibility:** Public.
- **Responsibility:** Give the lowercase hexadecimal text of the first `byteCount` bytes of the SHA-256 of the framed parts.
- **Behavior:** Feeds each part to one SHA-256 as its length (4 bytes, big endian) followed by its bytes, consuming `parts` once and one part at a time; the text has `2 * byteCount` characters.
- **Input:** The parts in digest order; `byteCount` from 1 to 32. **Output:** The text. **Errors:** `IllegalArgumentException` for another `byteCount`.
- **Verification:** `FramedDigestTest` checks the bytes against a hand framing, the separation of part lists, the truncation and the byte count bound.

### `File.framedFileParts(filter: (File) -> Boolean = { true }): Sequence<ByteArray>`

- **Visibility:** Public extension.
- **Responsibility:** Give the parts of the files under a path in a fixed order, so that equal contents under equal relative paths give equal parts.
- **Behavior:** For each file, in the order of its path relative to the receiver compared as text, yields the generalized UTF-8 of the relative path and then the raw bytes of the file. A directory contributes its files at any depth that `filter` accepts; a regular file contributes itself under the empty relative path and `filter` is not asked. The listing happens at the call; each file is read when the sequence reaches it.
- **Errors:** `IllegalArgumentException` for a path that is neither a directory nor a regular file; an `IOException` of a read propagates from the consumption of the sequence.
- **Verification:** `FramedDigestTest` covers the sorted order with a nested file, a single file with a rejecting filter, the filter and a missing path.

### `framedTextDigestHex(parts: Sequence<String>, byteCount: Int): String`

- **Visibility:** Public.
- **Responsibility:** Give the lowercase hexadecimal text of the first `byteCount` bytes of the SHA-256 of the generalized UTF-8 bytes of each text part, length-framed in sequence order.
- **Behavior:** Maps each part with `encodeGeneralizedUtf8` and delegates to `framedDigestHex(Sequence<ByteArray>, Int)`, consuming `parts` once in O(S) time and O(1) extra space.
- **Input:** Text parts in digest order; `byteCount` from 1 to 32. **Output:** The hex text. **Errors:** `IllegalArgumentException` for another `byteCount`.
- **Verification:** `FramedDigestTest` checks order sensitivity against captured golden digests.

### `framedSortedDigestHex(parts: Iterable<String>, byteCount: Int): String`

- **Visibility:** Public.
- **Responsibility:** Give the framed digest of `parts` after sorting them in natural text order.
- **Behavior:** Sorts `parts` once into one list and delegates to `framedTextDigestHex(Sequence<String>, Int)`.
- **Input:** Text parts in any order; `byteCount` from 1 to 32. **Output:** The hex text. **Errors:** `IllegalArgumentException` for another `byteCount`.
- **Verification:** `FramedDigestTest` checks permutation invariance and empty input.

### `framedKeyedBytes(entries: Iterable<Pair<String, ByteArray>>): ByteArray`

- **Visibility:** Public.
- **Responsibility:** Concatenate keyed byte entries in key order with an ASCII decimal length frame.
- **Behavior:** Keeps the first entry per distinct key, sorts kept entries by key in natural text order, and writes `<decimal length>:<bytes>` for each entry into one byte array.
- **Input:** `(key, bytes)` pairs. **Output:** Concatenated framed bytes (empty array if empty). **Errors:** None.
- **Verification:** `FramedDigestTest` checks first-entry deduplication, key ordering, empty entry framing, and empty input.

### `String.codeUnitBytes(): ByteArray`

- **Visibility:** Public extension.
- **Responsibility:** Encode a string as its raw big-endian UTF-16 code units, preserving unpaired surrogates.
- **Behavior:** Checks `length <= Int.MAX_VALUE / Char.SIZE_BYTES` and writes each UTF-16 unit, high byte first, into one allocated byte array.
- **Input:** Receiver string. **Output:** `2 * length` bytes. **Errors:** `IllegalArgumentException` when `length` exceeds `Int.MAX_VALUE / Char.SIZE_BYTES`.
- **Verification:** `FramedDigestTest` checks surrogate pairs, unpaired surrogates, and the allocation bound.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.framedDigestHex
import edu.jhu.cobra.commons.graph.framedFileParts
import edu.jhu.cobra.commons.value.encodeGeneralizedUtf8
import java.io.File

fun directoryKey(directory: File, vararg keyParts: String): String =
    framedDigestHex(
        keyParts.asSequence().map { it.encodeGeneralizedUtf8() } + directory.framedFileParts { it.extension == "php" },
        byteCount = 16,
    )
```
