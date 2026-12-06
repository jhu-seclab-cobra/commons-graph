package edu.jhu.cobra.commons.graph.nio

import edu.jhu.cobra.commons.graph.storage.JgraphtStorageImpl
import edu.jhu.cobra.commons.value.BoolVal
import edu.jhu.cobra.commons.value.floatVal
import edu.jhu.cobra.commons.value.strVal
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.io.path.deleteIfExists
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue

/*
 * Tests for JgraphtGmlIOImpl: import, round-trip fidelity, filtering, and attribute decoding.
 *
 * - `import requires file to exist`
 * - `import returns target storage`
 * - `export and import empty storage round-trip`
 * - `export and import preserve nonempty storage attributes` -- reserved and encoded names retain all values
 * - `import with node filter excludes node and its edges` -- node predicate skips the node
 *   and every edge referencing it
 * - `filtered export round trip keeps only edges between exported nodes`
 * - `import decodes short serialized attribute values` -- 5-char frames such as `True:` survive
 */
internal class JgraphtGmlIOImplImportTest {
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

    // -- import --

    @Test
    fun `import requires file to exist`() {
        val badPath = Paths.get("/tmp/nonexistent_${System.nanoTime()}.gml")
        val dstStorage = JgraphtStorageImpl()
        assertFailsWith<IllegalArgumentException> {
            JgraphtGmlIOImpl.import(badPath, dstStorage)
        }
    }

    @Test
    fun `import returns target storage`() {
        JgraphtGmlIOImpl.export(tempFile, srcStorage)
        val dstStorage = JgraphtStorageImpl()
        val result = JgraphtGmlIOImpl.import(tempFile, dstStorage)
        assertSame(dstStorage, result)
    }

    // -- round-trip --

    @Test
    fun `export and import empty storage round-trip`() {
        JgraphtGmlIOImpl.export(tempFile, srcStorage)
        val dstStorage = JgraphtStorageImpl()
        JgraphtGmlIOImpl.import(tempFile, dstStorage)
        assertEquals(0, dstStorage.nodeIDs.size)
        assertEquals(0, dstStorage.edgeIDs.size)
    }

    @Test
    fun `export and import preserve nonempty storage attributes`() {
        val propertyNames = listOf(
            "", "weight", "id", "ID", "label", "source", "target", "graphics",
            "nid", "esrc", "edst", "etype", "0", "a-b", "属性", "property", "property0077", "w",
        )
        val properties = propertyNames.associateWith { it.strVal }
        val firstProperties = properties + ("name" to "NodeAlpha".strVal)
        val secondProperties = properties + ("name" to "NodeBeta".strVal)
        val edgeProperties = properties + ("weight" to 1.5.floatVal)
        val n1 = srcStorage.addNode(firstProperties)
        val n2 = srcStorage.addNode(secondProperties)
        srcStorage.addEdge(n1, n2, "depends_on", edgeProperties)

        JgraphtGmlIOImpl.export(tempFile, srcStorage)

        assertTrue(Files.exists(tempFile))
        val content = Files.readString(tempFile)
        assertTrue(content.contains("graph"))
        assertTrue(content.contains("node"))
        assertTrue(content.contains("edge"))
        val target = JgraphtStorageImpl()
        JgraphtGmlIOImpl.import(tempFile, target)
        assertEquals(2, target.nodeIDs.size)
        assertEquals(1, target.edgeIDs.size)
        val edge = target.edgeIDs.single()
        val structure = target.getEdgeStructure(edge)
        assertEquals("depends_on", structure.tag)
        assertEquals(firstProperties, target.getNodeProperties(structure.src))
        assertEquals(secondProperties, target.getNodeProperties(structure.dst))
        assertEquals(edgeProperties, target.getEdgeProperties(edge))
    }

    // -- filtering --

    @Test
    fun `import with node filter excludes node and its edges`() {
        Files.writeString(
            tempFile,
            """
            graph [
              node [ id 1 nid "Str:1:0" name "Str:1:a" ]
              node [ id 2 nid "Str:1:1" name "Str:1:b" ]
              node [ id 3 nid "Str:1:2" name "Str:1:c" ]
              edge [ source 1 target 2 esrc "Str:1:0" edst "Str:1:1" etype "Str:4:keep" ]
              edge [ source 1 target 3 esrc "Str:1:0" edst "Str:1:2" etype "Str:8:dangling" ]
            ]
            """.trimIndent(),
        )

        val dstStorage = JgraphtStorageImpl()
        JgraphtGmlIOImpl.import(tempFile, dstStorage) { it != 2 }

        assertEquals(2, dstStorage.nodeIDs.size)
        assertEquals(1, dstStorage.edgeIDs.size)
        assertEquals("keep", dstStorage.getEdgeStructure(dstStorage.edgeIDs.single()).tag)
    }

    @Test
    fun `filtered export round trip keeps only edges between exported nodes`() {
        val first = srcStorage.addNode(mapOf("name" to "a".strVal))
        val second = srcStorage.addNode(mapOf("name" to "c".strVal))
        val excluded = srcStorage.addNode(mapOf("name" to "b".strVal))
        srcStorage.addEdge(first, excluded, tag = "excluded destination")
        srcStorage.addEdge(excluded, first, tag = "excluded source")
        val excludedEdge = srcStorage.addEdge(second, first, tag = "excluded edge")
        srcStorage.addEdge(first, second, tag = "keep")
        JgraphtGmlIOImpl.export(tempFile, srcStorage) { it != excluded && it != excludedEdge }
        val target = JgraphtStorageImpl()
        JgraphtGmlIOImpl.import(tempFile, target)
        val edge = target.getEdgeStructure(target.edgeIDs.single())
        assertEquals(setOf(edge.src, edge.dst), target.nodeIDs)
        assertEquals("a".strVal, target.getNodeProperty(edge.src, "name"))
        assertEquals("c".strVal, target.getNodeProperty(edge.dst, "name"))
        assertEquals("keep", edge.tag)
    }

    // -- attribute value decoding --

    @Test
    fun `import decodes short serialized attribute values`() {
        Files.writeString(
            tempFile,
            """
            graph [
              node [ id 1 nid "Str:1:0" flag "True:" ]
            ]
            """.trimIndent(),
        )

        val dstStorage = JgraphtStorageImpl()
        JgraphtGmlIOImpl.import(tempFile, dstStorage)

        val imported = dstStorage.nodeIDs.single()
        assertEquals(BoolVal.T, dstStorage.getNodeProperty(imported, "flag"))
    }
}
