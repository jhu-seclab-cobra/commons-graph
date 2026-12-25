package edu.jhu.cobra.commons.graph.nio

import edu.jhu.cobra.commons.graph.storage.JgraphtStorageImpl
import edu.jhu.cobra.commons.value.StrVal
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.io.path.deleteIfExists
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/*
 * Tests for JgraphtGmlIOImpl: file validation, export, and foreign file rejection.
 *
 * - `isValidFile returns false for nonexistent file`
 * - `isValidFile returns false for empty file`
 * - `isValidFile returns false for directory`
 * - `isValidFile returns true for exported gml file` -- on every host, whatever content type it reports
 * - `acceptsContent accepts any content of an unknown type or a type named text` -- the content is not read
 * - `acceptsContent accepts an export of another type`
 * - `acceptsContent accepts an export with either line separator`
 * - `acceptsContent rejects other content of another type` -- an archive, or an incomplete export opening
 * - `acceptsContent rejects a file of another type that cannot be read` -- the failed read raises nothing
 * - `export throws when destination file is non-empty`
 * - `export accepts existing empty file`
 * - `export creates file at destination path`
 * - `export returns destination path`
 * - `import throws when node lacks nid attribute` -- foreign node record is not skipped silently
 * - `import throws when edge lacks structural attributes` -- foreign edge record is not skipped silently
 * - `import throws when file carries no serialized attributes` -- plain GML is rejected, not imported empty
 * - `import throws on corrupt serialized attribute value` -- known type tag with broken payload
 * - `import skips a value without a type tag` -- the node keeps its other properties
 */
internal class JgraphtGmlIOImplTest {
    private companion object {
        // The lines the exporter writes before the content of the graph.
        val EXPORT_LINES = listOf("Creator \"JGraphT GML Exporter\"", "Version 1", "graph", "[")
    }

    private lateinit var srcStorage: JgraphtStorageImpl

    private lateinit var tempFile: Path

    @BeforeTest
    fun setUp() {
        srcStorage = JgraphtStorageImpl()
        tempFile = Files.createTempFile("gml-test", ".gml")
        tempFile.deleteIfExists()
    }

    @AfterTest
    fun tearDown() {
        tempFile.deleteIfExists()
    }

    // -- isValidFile --

    @Test
    fun `isValidFile returns false for nonexistent file`() {
        val nonExistent = Paths.get("/tmp/nonexistent_${System.nanoTime()}.gml")
        assertFalse(JgraphtGmlIOImpl.isValidFile(nonExistent))
    }

    @Test
    fun `isValidFile returns false for empty file`() {
        val emptyFile = Files.createTempFile("gml-empty", ".gml")
        assertFalse(JgraphtGmlIOImpl.isValidFile(emptyFile))
        emptyFile.deleteIfExists()
    }

    @Test
    fun `isValidFile returns false for directory`() {
        val dir = Files.createTempDirectory("gml-dir-test")
        assertFalse(JgraphtGmlIOImpl.isValidFile(dir))
        Files.deleteIfExists(dir)
    }

    @Test
    fun `isValidFile returns true for exported gml file`() {
        srcStorage.addNode()
        JgraphtGmlIOImpl.export(tempFile, srcStorage)
        assertTrue(JgraphtGmlIOImpl.isValidFile(tempFile))
    }

    @Test
    fun `acceptsContent accepts any content of an unknown type or a type named text`() {
        Files.writeString(tempFile, "PK")
        assertTrue(JgraphtGmlIOImpl.acceptsContent(tempFile, null))
        assertTrue(JgraphtGmlIOImpl.acceptsContent(tempFile, "text/plain"))
        assertTrue(JgraphtGmlIOImpl.acceptsContent(tempFile, "application/vnd.oasis.opendocument.text"))
    }

    @Test
    fun `acceptsContent accepts an export of another type`() {
        srcStorage.addNode()
        JgraphtGmlIOImpl.export(tempFile, srcStorage)
        assertTrue(JgraphtGmlIOImpl.acceptsContent(tempFile, "application/gml+xml"))
    }

    @Test
    fun `acceptsContent accepts an export with either line separator`() {
        for (separator in listOf("\n", "\r\n")) {
            Files.writeString(tempFile, EXPORT_LINES.joinToString(separator, postfix = separator))
            assertTrue(JgraphtGmlIOImpl.acceptsContent(tempFile, "application/zip"))
        }
    }

    @Test
    fun `acceptsContent rejects other content of another type`() {
        val header = EXPORT_LINES.first()
        val unfinished = EXPORT_LINES.joinToString("\n")
        for (content in listOf("PK", header, "${header}junk", "$header\njunk\n", unfinished, "${unfinished}junk\n")) {
            Files.writeString(tempFile, content)
            assertFalse(JgraphtGmlIOImpl.acceptsContent(tempFile, "application/zip"), content)
        }
    }

    @Test
    fun `acceptsContent rejects a file of another type that cannot be read`() {
        assertFalse(JgraphtGmlIOImpl.acceptsContent(tempFile, "application/zip"))
    }

    // -- export --

    @Test
    fun `export throws when destination file is non-empty`() {
        Files.writeString(tempFile, "existing content")
        assertFailsWith<IllegalArgumentException> {
            JgraphtGmlIOImpl.export(tempFile, srcStorage)
        }
    }

    @Test
    fun `export accepts existing empty file`() {
        Files.createFile(tempFile)
        srcStorage.addNode()
        val result = JgraphtGmlIOImpl.export(tempFile, srcStorage)
        assertEquals(tempFile, result)
        assertTrue(Files.size(tempFile) > 0)
    }

    @Test
    fun `export creates file at destination path`() {
        srcStorage.addNode()
        val result = JgraphtGmlIOImpl.export(tempFile, srcStorage)
        assertEquals(tempFile, result)
        assertTrue(Files.exists(tempFile))
        assertTrue(Files.size(tempFile) > 0)
    }

    @Test
    fun `export returns destination path`() {
        val result = JgraphtGmlIOImpl.export(tempFile, srcStorage)
        assertEquals(tempFile, result)
    }

    // -- foreign file rejection --

    @Test
    fun `import throws when node lacks nid attribute`() {
        Files.writeString(
            tempFile,
            """
            graph [
              node [ id 1 name "Str:1:a" ]
            ]
            """.trimIndent(),
        )

        val dstStorage = JgraphtStorageImpl()
        assertFailsWith<IllegalStateException> {
            JgraphtGmlIOImpl.import(tempFile, dstStorage)
        }
    }

    @Test
    fun `import throws when edge lacks structural attributes`() {
        Files.writeString(
            tempFile,
            """
            graph [
              node [ id 1 nid "Str:1:0" ]
              node [ id 2 nid "Str:1:1" ]
              edge [ source 1 target 2 note "Str:1:w" ]
            ]
            """.trimIndent(),
        )

        val dstStorage = JgraphtStorageImpl()
        assertFailsWith<IllegalStateException> {
            JgraphtGmlIOImpl.import(tempFile, dstStorage)
        }
    }

    @Test
    fun `import throws when file carries no serialized attributes`() {
        Files.writeString(
            tempFile,
            """
            graph [
              node [ id 1 ]
              node [ id 2 ]
              edge [ source 1 target 2 ]
            ]
            """.trimIndent(),
        )

        val dstStorage = JgraphtStorageImpl()
        assertFailsWith<IllegalArgumentException> {
            JgraphtGmlIOImpl.import(tempFile, dstStorage)
        }
    }

    @Test
    fun `import throws on corrupt serialized attribute value`() {
        Files.writeString(
            tempFile,
            """
            graph [
              node [
                id 0
                nid "Str:1:0"
                bad "IntV:"
              ]
            ]
            """.trimIndent(),
        )

        val dstStorage = JgraphtStorageImpl()
        assertFailsWith<IllegalArgumentException> {
            JgraphtGmlIOImpl.import(tempFile, dstStorage)
        }
    }

    @Test
    fun `import skips a value without a type tag`() {
        Files.writeString(
            tempFile,
            """
            graph [
              node [ id 1 nid "Str:1:0" property0061 "bogus" property0062 "Str:1:v" ]
            ]
            """.trimIndent(),
        )

        val dstStorage = JgraphtStorageImpl()
        JgraphtGmlIOImpl.import(tempFile, dstStorage)
        assertEquals(mapOf("b" to StrVal("v")), dstStorage.getNodeProperties(dstStorage.nodeIDs.single()))
    }
}
