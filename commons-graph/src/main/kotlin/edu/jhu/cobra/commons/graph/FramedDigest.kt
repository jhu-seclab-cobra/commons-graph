package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.value.encodeGeneralizedUtf8
import edu.jhu.cobra.commons.value.updateFramed
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest

// Design: docs/design-framed-digest.md#frameddigesthexparts-sequencebytearray-bytecount-int-string

private const val SHA_256_BYTES = 32
private const val DECIMAL_FRAME_SEPARATOR = ':'.code
private const val MAX_CODE_UNITS = Int.MAX_VALUE / Char.SIZE_BYTES

/**
 * The lowercase hexadecimal text of the first [byteCount] bytes of the SHA-256 of [parts], each part entering the
 * digest as its length (4 bytes, big endian) followed by its bytes, so that two different part lists never share the
 * bytes the digest reads. [parts] is consumed once, one part at a time.
 *
 * @param parts The byte parts, in digest order.
 * @param byteCount How many bytes of the SHA-256 the text keeps, from 1 to 32; the text has twice as many characters.
 * @throws IllegalArgumentException when [byteCount] is outside 1..32.
 */
public fun framedDigestHex(
    parts: Sequence<ByteArray>,
    byteCount: Int,
): String {
    require(byteCount in 1..SHA_256_BYTES) { "Digest byte count must be in 1..$SHA_256_BYTES: $byteCount" }
    val sha = MessageDigest.getInstance("SHA-256")
    for (bytes in parts) sha.updateFramed(bytes)
    return sha.digest().take(byteCount).joinToString("") { "%02x".format(it) }
}

/**
 * The lowercase hexadecimal text of the first [byteCount] bytes of the SHA-256 of [parts], each text part encoded with
 * [encodeGeneralizedUtf8] and fed as its length (4 bytes, big endian) followed by its bytes. [parts] is consumed once,
 * one part at a time, in O(S) time and O(1) extra space besides the part being read.
 *
 * @param parts The text parts, in digest order.
 * @param byteCount How many bytes of the SHA-256 the text keeps, from 1 to 32; the text has twice as many characters.
 * @throws IllegalArgumentException when [byteCount] is outside 1..32.
 */
public fun framedTextDigestHex(
    parts: Sequence<String>,
    byteCount: Int,
): String = framedDigestHex(parts.map { it.encodeGeneralizedUtf8() }, byteCount)

/**
 * The lowercase hexadecimal text of the first [byteCount] bytes of the SHA-256 of [parts] sorted in natural text
 * order, each part encoded with [encodeGeneralizedUtf8] and fed as its length (4 bytes, big endian) followed by its
 * bytes. Sorts [parts] once into one list and encodes each element once as the digest reads it.
 *
 * @param parts The text parts, in any order.
 * @param byteCount How many bytes of the SHA-256 the text keeps, from 1 to 32; the text has twice as many characters.
 * @throws IllegalArgumentException when [byteCount] is outside 1..32.
 */
public fun framedSortedDigestHex(
    parts: Iterable<String>,
    byteCount: Int,
): String = framedTextDigestHex(parts.sorted().asSequence(), byteCount)

/**
 * Returns one byte array holding the entries of [entries] after keeping the first entry for each key and sorting the
 * kept entries by key in natural text order, writing each entry as its ASCII decimal byte count, a colon (`:`), and
 * its bytes. Distinct keys are selected in one pass, sorted once, and written into one output buffer.
 *
 * @param entries The `(key, bytes)` pairs to frame.
 */
public fun framedKeyedBytes(entries: Iterable<Pair<String, ByteArray>>): ByteArray {
    val ordered = entries.distinctBy { it.first }.sortedBy { it.first }
    if (ordered.isEmpty()) return ByteArray(0)
    val out = ByteArrayOutputStream()
    for ((_, bytes) in ordered) {
        out.write(bytes.size.toString().toByteArray(Charsets.US_ASCII))
        out.write(DECIMAL_FRAME_SEPARATOR)
        out.write(bytes)
    }
    return out.toByteArray()
}

/**
 * Encodes this text as its UTF-16 code units, two bytes per unit in big-endian order, keeping every unpaired
 * surrogate as its two-byte unit. Allocates one byte array of `2 * length` bytes in one pass.
 *
 * @throws IllegalArgumentException when `length` exceeds `Int.MAX_VALUE / Char.SIZE_BYTES`.
 */
public fun String.codeUnitBytes(): ByteArray = toCodeUnitBytes()

internal fun CharSequence.toCodeUnitBytes(): ByteArray {
    require(length <= MAX_CODE_UNITS) {
        "A digest part holds at most $MAX_CODE_UNITS code units, got $length"
    }
    val buffer = ByteBuffer.allocate(Char.SIZE_BYTES * length)
    if (this is String) {
        buffer.asCharBuffer().put(this)
    } else {
        val chars = buffer.asCharBuffer()
        for (i in 0 until length) chars.put(this[i])
    }
    return buffer.array()
}

/**
 * The parts of the files under this path for [framedDigestHex]: for each file, in the order of the file's path
 * relative to this path (compared as text), the [encodeGeneralizedUtf8] of that relative path and then the raw bytes
 * of the file.
 *
 * A directory contributes the files below it (any depth) that [filter] accepts. A regular file contributes itself,
 * whatever [filter] says, under the empty relative path. The files are listed when this function is called and read
 * one at a time while the returned sequence is consumed; a read error of a file propagates from that consumption.
 *
 * @param filter Selects the files of a directory.
 * @throws IllegalArgumentException when this path is neither a directory nor a regular file.
 */
public fun File.framedFileParts(filter: (File) -> Boolean = { true }): Sequence<ByteArray> {
    require(isDirectory || isFile) { "Not a directory or a regular file: $path" }
    val files = if (isFile) listOf(this) else walkTopDown().filter { it.isFile && filter(it) }.toList()
    val root = this
    return sequence {
        for (file in files.sortedBy { it.relativeTo(root).path }) {
            yield(file.relativeTo(root).path.encodeGeneralizedUtf8())
            yield(file.readBytes())
        }
    }
}
