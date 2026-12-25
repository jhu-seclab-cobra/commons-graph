package edu.jhu.cobra.commons.graph.nio

import edu.jhu.cobra.commons.graph.storage.IStorage
import edu.jhu.cobra.commons.graph.storage.logCompletion
import edu.jhu.cobra.commons.graph.storage.nio.EntityFilter
import edu.jhu.cobra.commons.graph.storage.nio.IStorageExporter
import edu.jhu.cobra.commons.graph.storage.nio.IStorageImporter
import edu.jhu.cobra.commons.graph.storage.nio.findEdgesForExport
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.serializer.DftCharBufferSerializerImpl
import edu.jhu.cobra.commons.value.serializer.Type
import edu.jhu.cobra.commons.value.serializer.asCharBuffer
import io.github.oshai.kotlinlogging.KotlinLogging
import org.jgrapht.graph.DirectedPseudograph
import org.jgrapht.nio.Attribute
import org.jgrapht.nio.AttributeType
import org.jgrapht.nio.DefaultAttribute
import org.jgrapht.nio.ImportException
import org.jgrapht.nio.gml.GmlExporter
import org.jgrapht.nio.gml.GmlImporter
import org.jgrapht.util.SupplierUtil
import java.io.IOException
import java.nio.BufferUnderflowException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.fileSize
import kotlin.io.path.inputStream
import kotlin.io.path.isRegularFile
import kotlin.io.path.notExists

// Design: docs/design-storage.md#storage-exportimport

private val operationLogger = KotlinLogging.logger {}

public object JgraphtGmlIOImpl : IStorageExporter, IStorageImporter {
    private const val NODE_ID_ATTR = "nid"
    private const val EDGE_SRC_ATTR = "esrc"
    private const val EDGE_DST_ATTR = "edst"
    private const val EDGE_TAG_ATTR = "etype"

    // Serializer frame tags: a value without one is skipped as foreign text; a tagged value that fails to decode is corrupt.
    private val SERIALIZED_TYPE_TAGS = Type.entries.map(Type::str).toSet()

    // The lines GmlExporter writes before the content of the graph, each ended by the line separator of its host.
    private val EXPORT_OPENING = listOf("Creator \"JGraphT GML Exporter\"", "Version 1", "graph", "[")
    private val MAX_OPENING_BYTES = EXPORT_OPENING.sumOf { it.length + "\r\n".length }

    override fun isValidFile(file: Path): Boolean =
        file.isRegularFile() && file.fileSize() > 0L && acceptsContent(file, Files.probeContentType(file))

    // Platforms report no type, a type named `text` or `application/gml+xml` for `.gml`. A non-empty file reported as
    // another type is accepted only when it opens as an export does.
    internal fun acceptsContent(file: Path, contentType: String?): Boolean =
        contentType == null || "text" in contentType || opensAsExport(file)

    private fun opensAsExport(file: Path): Boolean {
        val opening =
            try {
                file.inputStream().use { it.readNBytes(MAX_OPENING_BYTES) }
            } catch (_: IOException) {
                return false
            }
        // The part after the last separator is no complete line.
        return String(opening).lines().dropLast(1).take(EXPORT_OPENING.size) == EXPORT_OPENING
    }

    @Suppress("LongMethod")
    override fun export(
        dstFile: Path,
        from: IStorage,
        predicate: EntityFilter,
    ): Path {
        require(dstFile.notExists() || dstFile.fileSize() == 0L) { "File $dstFile already exists" }
        val exporter = GmlExporter<Int, Int>()
        val nodeList = from.nodeIDs.filter(predicate)
        val idOfVx = nodeList.withIndex().associate { (index, node) -> node to index }
        val edgeList = from.findEdgesForExport(idOfVx.keys, predicate).toList()
        exporter.setVertexAttributeProvider { index: Int ->
            val nodeID = nodeList[index]
            val metaProp = mapOf(NODE_ID_ATTR to StrVal(nodeID.toString()))
            metaProp.mapValues { (_, value) -> value.toAttribute } + propertyAttributes(from.getNodeProperties(nodeID))
        }
        exporter.setEdgeAttributeProvider { index: Int ->
            val (edgeID, structure) = edgeList[index]
            val metaProp =
                mapOf(
                    EDGE_SRC_ATTR to StrVal(structure.src.toString()),
                    EDGE_DST_ATTR to StrVal(structure.dst.toString()),
                    EDGE_TAG_ATTR to StrVal(structure.tag),
                )
            metaProp.mapValues { (_, value) -> value.toAttribute } + propertyAttributes(from.getEdgeProperties(edgeID))
        }
        val graph = DirectedPseudograph<Int, Int>(Int::class.java)
        nodeList.forEachIndexed { index, _ -> graph.addVertex(index) }
        edgeList.forEachIndexed { index, (_, edgeStructure) ->
            graph.addEdge(idOfVx.getValue(edgeStructure.src), idOfVx.getValue(edgeStructure.dst), index)
        }
        exporter.setParameter(GmlExporter.Parameter.EXPORT_CUSTOM_VERTEX_ATTRIBUTES, true)
        exporter.setParameter(GmlExporter.Parameter.EXPORT_CUSTOM_EDGE_ATTRIBUTES, true)
        exporter.setParameter(GmlExporter.Parameter.EXPORT_VERTEX_LABELS, true)
        exporter.setParameter(GmlExporter.Parameter.EXPORT_EDGE_LABELS, true)
        exporter.exportGraph(graph, dstFile.toFile())
        return dstFile
    }

    override fun import(
        srcFile: Path,
        into: IStorage,
        predicate: EntityFilter,
    ): IStorage {
        val started = System.nanoTime()
        require(srcFile.exists() && srcFile.fileSize() > 0) { "File $srcFile does not exists or it is empty" }
        val nodesCache = mutableMapOf<Int, MutableMap<String, IValue>>()
        val edgeCache = mutableMapOf<Int, MutableMap<String, IValue>>()
        val vGraph = parseGml(srcFile, nodesCache, edgeCache)
        // An entity jgrapht parsed but no consumer cached carries no serialized
        // attributes at all — the file is not an export of this implementation.
        val bareNodes = vGraph.vertexSet().count { it !in nodesCache }
        val bareEdges = vGraph.edgeSet().count { it !in edgeCache }
        require(bareNodes == 0 && bareEdges == 0) {
            "File $srcFile has $bareNodes nodes and $bareEdges edges without " +
                "serialized attributes; not a JgraphtGmlIOImpl export"
        }
        val (nodeIdMapping, filteredNodeIds) = importNodes(nodesCache.values, into, predicate)
        importEdges(edgeCache.values, into, nodeIdMapping, filteredNodeIds)
        logCompletion(operationLogger, "import", into, started)
        return into
    }

    // Parses srcFile with jgrapht, filling the caches with each entity's deserialized attributes.
    private fun parseGml(
        srcFile: Path,
        nodesCache: MutableMap<Int, MutableMap<String, IValue>>,
        edgeCache: MutableMap<Int, MutableMap<String, IValue>>,
    ): DirectedPseudograph<Int, Int> {
        val importer = GmlImporter<Int, Int>()
        importer.addVertexAttributeConsumer { nidAndName, prop ->
            val (id, propName) = nidAndName.first to nidAndName.second
            if (propName == "ID") return@addVertexAttributeConsumer
            if (id !in nodesCache) nodesCache[id] = mutableMapOf()
            nodesCache.getValue(id)[propName] = prop.toValue ?: return@addVertexAttributeConsumer
        }
        importer.addEdgeAttributeConsumer { eidAndName, prop ->
            val (id, propName) = eidAndName.first to eidAndName.second
            if (id !in edgeCache) edgeCache[id] = mutableMapOf()
            edgeCache.getValue(id)[propName] = prop.toValue ?: return@addEdgeAttributeConsumer
        }
        val vGraph = DirectedPseudograph<Int, Int>(Int::class.java)
        vGraph.vertexSupplier = SupplierUtil.createIntegerSupplier()
        vGraph.edgeSupplier = SupplierUtil.createIntegerSupplier()
        try {
            importer.importGraph(vGraph, srcFile.toFile())
        } catch (e: ImportException) {
            // jgrapht wraps exceptions thrown by attribute consumers; surface the
            // corrupt-attribute cause directly instead of the transport wrapper.
            throw (e.cause as? IllegalArgumentException) ?: e
        }
        return vGraph
    }

    // A record missing a structural attribute was not produced by export; silently
    // skipping it would import a foreign file as a partial graph.
    private fun MutableMap<String, IValue>.structuralAttr(name: String): String =
        (remove(name) as? StrVal)?.core
            ?: error("Record missing structural attribute '$name'; not a JgraphtGmlIOImpl export")

    // Adds each cached node to the storage keyed by its persisted nid. The predicate
    // filters on the original storage Int IDs persisted in the nid attribute; edges have
    // no persisted ID of their own, so they are filtered through their endpoints.
    private fun importNodes(
        nodesProps: Collection<MutableMap<String, IValue>>,
        into: IStorage,
        predicate: EntityFilter,
    ): Pair<Map<String, Int>, Set<String>> {
        val nodeIdMapping = HashMap<String, Int>()
        val filteredNodeIds = HashSet<String>()
        for (props in nodesProps) {
            val oldNid = props.structuralAttr(NODE_ID_ATTR)
            val originalId = oldNid.toIntOrNull()
            if (originalId != null && !predicate(originalId)) {
                filteredNodeIds.add(oldNid)
                continue
            }
            nodeIdMapping[oldNid] = into.addNode(decodeProperties(props))
        }
        return nodeIdMapping to filteredNodeIds
    }

    private fun importEdges(
        edgesProps: Collection<MutableMap<String, IValue>>,
        into: IStorage,
        nodeIdMapping: Map<String, Int>,
        filteredNodeIds: Set<String>,
    ) {
        for (props in edgesProps) {
            val oldSrc = props.structuralAttr(EDGE_SRC_ATTR)
            val oldDst = props.structuralAttr(EDGE_DST_ATTR)
            val type = props.structuralAttr(EDGE_TAG_ATTR)
            if (oldSrc in filteredNodeIds || oldDst in filteredNodeIds) continue
            val src = nodeIdMapping[oldSrc] ?: error("Unknown node ID: $oldSrc")
            val dst = nodeIdMapping[oldDst] ?: error("Unknown node ID: $oldDst")
            into.addEdge(src, dst, type, decodeProperties(props))
        }
    }

    private fun propertyAttributes(properties: Map<String, IValue>): Map<String, Attribute> =
        properties.entries.associate { (name, value) -> encodePropertyName(name) to value.toAttribute }

    private fun decodeProperties(properties: Map<String, IValue>): Map<String, IValue> =
        properties.mapKeys { (name, _) -> decodePropertyName(name) }

    private val Attribute.toValue: IValue?
        get() {
            if (type != AttributeType.STRING) return null
            val unescaped = value.replace("\\\"", "\"")
            val tag = unescaped.substringBefore(':', missingDelimiterValue = "")
            if (tag !in SERIALIZED_TYPE_TAGS) return null
            return try {
                DftCharBufferSerializerImpl.deserialize(unescaped.asCharBuffer())
            } catch (e: IllegalArgumentException) {
                throw IllegalArgumentException("Corrupt serialized attribute value '$value'", e)
            } catch (e: BufferUnderflowException) {
                throw IllegalArgumentException("Corrupt serialized attribute value '$value'", e)
            }
        }

    private val IValue.toAttribute: Attribute
        get() {
            val value = DftCharBufferSerializerImpl.serialize(this).toString()
            return DefaultAttribute.createAttribute(value.replace("\"", "\\\""))
        }
}
