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
 * - `sorted text digest is independent of input order` -- golden value for sorted list
 * - `sorted text digest accepts an empty list` -- golden value for empty list
 * - `keyed bytes keep the first entry per key` -- duplicate key keeps first bytes
 * - `keyed bytes order entries by key` -- sorted key order with ASCII decimal count
 * - `keyed bytes frame an empty entry with zero count` -- empty payload and empty input
 * - `code unit bytes keep surrogate pairs and unpaired surrogates` -- UTF-16BE bytes
 * - `code unit bytes reject a text over the allocation bound` -- length exceeding bound fails
 * - `text sequence digest depends on part order` -- ordered ID sequence golden values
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

    @Test
    fun `sorted text digest is independent of input order`() {
        val expected = "db0a8b920d42f074b0a75e382383d31f"
        assertEquals(expected, framedSortedDigestHex(listOf("b", "a", "c"), 16))
        assertEquals(expected, framedSortedDigestHex(listOf("c", "b", "a"), 16))
    }

    @Test
    fun `sorted text digest accepts an empty list`() {
        assertEquals("e3b0c44298fc1c149afbf4c8996fb924", framedSortedDigestHex(emptyList(), 16))
    }

    @Test
    fun `keyed bytes keep the first entry per key`() {
        val actual = framedKeyedBytes(listOf("k" to byteArrayOf(1, 2), "k" to byteArrayOf(3, 4)))
        assertEquals("323a0102", hex(actual))
    }

    @Test
    fun `keyed bytes order entries by key`() {
        val actual = framedKeyedBytes(listOf("b" to bytes("bb"), "a" to bytes("aaa")))
        assertEquals("333a616161323a6262", hex(actual))
    }

    @Test
    fun `keyed bytes frame an empty entry with zero count`() {
        val actual = framedKeyedBytes(listOf("empty" to ByteArray(0), "x" to byteArrayOf(0x0A)))
        assertEquals("303a313a0a", hex(actual))
        assertEquals(0, framedKeyedBytes(emptyList()).size)
    }

    @Test
    fun `code unit bytes keep surrogate pairs and unpaired surrogates`() {
        val actual = "a\uD83D\uDE00\uD83D\uDCFF".codeUnitBytes()
        assertEquals("0061d83dde00d83ddcff", hex(actual))
    }

    @Test
    fun `code unit bytes reject a text over the allocation bound`() {
        val oversized =
            object : CharSequence {
                override val length: Int = Int.MAX_VALUE / Char.SIZE_BYTES + 1

                override fun get(index: Int): Char = 'a'

                override fun subSequence(
                    startIndex: Int,
                    endIndex: Int,
                ): CharSequence = this
            }
        assertFailsWith<IllegalArgumentException> { oversized.toCodeUnitBytes() }
    }

    @Test
    fun `text sequence digest depends on part order`() {
        assertEquals(
            "998a17b223aa099d87f39dfce06636cb",
            framedTextDigestHex(sequenceOf("src", "sink", "n1", "n2"), 16),
        )
        assertEquals(
            "961239a7614ca24591a8812b78e98052",
            framedTextDigestHex(sequenceOf("src", "sink", "n2", "n1"), 16),
        )
    }
}
