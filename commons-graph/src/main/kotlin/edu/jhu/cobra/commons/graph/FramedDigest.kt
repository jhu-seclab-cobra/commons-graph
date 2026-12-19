package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.value.encodeGeneralizedUtf8
import edu.jhu.cobra.commons.value.updateFramed
import java.io.File
import java.security.MessageDigest

private const val SHA_256_BYTES = 32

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
