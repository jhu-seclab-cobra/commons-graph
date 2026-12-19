# Framed Digest Design

## Design Overview

- **Classes:** None. Two top-level functions in `edu.jhu.cobra.commons.graph` (file `FramedDigest.kt`): `framedDigestHex` and the extension `File.framedFileParts`.
- **Relationships:** `framedFileParts` yields the byte parts that `framedDigestHex` reads. A caller puts its own parts before, between or after them in one sequence.
- **Abstract:** None.
- **Exceptions:** `IllegalArgumentException` for a byte count outside 1 to 32 and for a path that is neither a directory nor a regular file.
- **Dependency roles:** `MessageDigest.updateFramed` and `String.encodeGeneralizedUtf8` of commons-value frame and encode the parts (the identity bytes page of the commons-value documentation).

The functions turn a list of byte parts into a short hexadecimal identity. They hold no name from a caller's domain and no fixed length: a caller states the number of bytes it keeps and encodes its own text parts. Algorithm steps and bounds: [Framed digest](spec-framed-digest.md).

## Function Specifications

### `framedDigestHex(parts: Sequence<ByteArray>, byteCount: Int): String`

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
