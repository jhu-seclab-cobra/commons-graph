/*
 * Tests of the length-framed digest and of the file parts it reads (design-framed-digest.md).
 *
 * - `the digest is the hexadecimal text of the SHA-256 of length-framed parts` -- bytes checked against a hand framing
 * - `framing separates part lists that join to the same bytes` -- ["ab"] and ["a", "b"]
 * - `the text keeps the first byteCount bytes in lowercase` -- 16 bytes give 32 characters, a prefix of the full text
 * - `a byte count outside 1 to 32 fails` -- 0 and 33
 * - `file parts follow the sorted relative paths` -- path then bytes, nested files included
 * - `a regular file gives the empty relative path whatever the filter says` -- single file
 * - `the filter selects the files of a directory` -- rejected files give no part
 * - `a path that is neither a directory nor a file fails` -- missing path
 */
package edu.jhu.cobra.commons.graph

import java.io.File
import java.nio.ByteBuffer
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

internal class FramedDigestTest {
    private fun bytes(text: String) = text.toByteArray(Charsets.UTF_8)

    private fun hex(raw: ByteArray) = raw.joinToString("") { "%02x".format(it) }

    private fun withDirectory(action: (File) -> Unit) {
        val directory = Files.createTempDirectory("framed-digest").toFile()
        try {
            action(directory)
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun File.write(
        relative: String,
        text: String,
    ) {
        resolve(relative).apply { parentFile.mkdirs() }.writeText(text)
    }

    @Test
    fun `the digest is the hexadecimal text of the SHA-256 of length-framed parts`() {
        val sha = MessageDigest.getInstance("SHA-256")
        sha.update(ByteBuffer.allocate(4).putInt(3).array())
        sha.update(bytes("abc"))
        sha.update(ByteBuffer.allocate(4).putInt(0).array())
        assertEquals(hex(sha.digest()), framedDigestHex(sequenceOf(bytes("abc"), ByteArray(0)), 32))
    }

    @Test
    fun `framing separates part lists that join to the same bytes`() {
        assertNotEquals(
            framedDigestHex(sequenceOf(bytes("ab")), 16),
            framedDigestHex(sequenceOf(bytes("a"), bytes("b")), 16),
        )
    }

    @Test
    fun `the text keeps the first byteCount bytes in lowercase`() {
        val full = framedDigestHex(sequenceOf(bytes("x")), 32)
        val short = framedDigestHex(sequenceOf(bytes("x")), 16)
        assertEquals(32, short.length)
        assertTrue(full.startsWith(short))
        assertEquals(full.lowercase(), full)
        assertEquals(2, framedDigestHex(emptySequence(), 1).length)
    }

    @Test
    fun `a byte count outside 1 to 32 fails`() {
        assertFailsWith<IllegalArgumentException> { framedDigestHex(emptySequence(), 0) }
        assertFailsWith<IllegalArgumentException> { framedDigestHex(emptySequence(), 33) }
    }

    @Test
    fun `file parts follow the sorted relative paths`() =
        withDirectory { directory ->
            directory.write("b.txt", "second")
            directory.write("a/z.txt", "nested")
            directory.write("a.txt", "first")
            val parts = directory.framedFileParts().toList()
            val expected = listOf("a.txt" to "first", "a${File.separator}z.txt" to "nested", "b.txt" to "second")
            assertEquals(expected.size * 2, parts.size)
            expected.forEachIndexed { index, (path, content) ->
                assertContentEquals(bytes(path), parts[2 * index])
                assertContentEquals(bytes(content), parts[2 * index + 1])
            }
        }

    @Test
    fun `a regular file gives the empty relative path whatever the filter says`() =
        withDirectory { directory ->
            directory.write("only.txt", "content")
            val parts = directory.resolve("only.txt").framedFileParts { false }.toList()
            assertEquals(2, parts.size)
            assertEquals(0, parts[0].size)
            assertContentEquals(bytes("content"), parts[1])
        }

    @Test
    fun `the filter selects the files of a directory`() =
        withDirectory { directory ->
            directory.write("keep.php", "k")
            directory.write("skip.txt", "s")
            val parts = directory.framedFileParts { it.extension == "php" }.toList()
            assertEquals(listOf("keep.php", "k"), parts.map { String(it, Charsets.UTF_8) })
        }

    @Test
    fun `a path that is neither a directory nor a file fails`() =
        withDirectory { directory ->
            assertFailsWith<IllegalArgumentException> { directory.resolve("missing").framedFileParts() }
        }
}
