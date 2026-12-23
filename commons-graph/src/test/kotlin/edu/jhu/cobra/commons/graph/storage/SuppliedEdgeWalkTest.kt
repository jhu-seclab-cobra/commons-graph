package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.EdgeDirection
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/*
 * Behavior tests for SuppliedEdgeReads.walkSuppliedEdges (design-supplied-edge-walk.md; spec-supplied-edge-walk.md).
 *
 * - `kept edge reports structure suppliers in both directions` -- outgoing and incoming walks emit kept records
 * - `rejected tag or unresolved endpoint reports nothing` -- dropped before supplier observation
 * - `contents are read and reported only on demand` -- lazy sequence and deferred contents read
 * - `empty result when node row is null or has no edges` -- missing row and isolated node
 */
internal class SuppliedEdgeWalkTest {
    @Test
    fun `kept edge reports structure suppliers in both directions`() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val src = view.addNode()
        val dst = view.addNode()
        val held = view.openBuffer(ReferenceEnumerationFixture())
        view.addEdge(src, dst, "keep")
        held.hold()
        val names = mapOf(src to "src", dst to "dst")
        val reportedOut = ArrayList<Set<WriteBuffer>>()
        val reportedIn = ArrayList<Set<WriteBuffer>>()

        val outgoing =
            view
                .walkSuppliedEdges(
                    nodeRow = src,
                    direction = EdgeDirection.OUTGOING,
                    observe = { reportedOut += it },
                    acceptTag = { it == "keep" },
                    resolveEndpoint = names::get,
                ) { from, to, tag, _ -> Triple(from, to, tag) }
                .toList()

        val incoming =
            view
                .walkSuppliedEdges(
                    nodeRow = dst,
                    direction = EdgeDirection.INCOMING,
                    observe = { reportedIn += it },
                    acceptTag = { it == "keep" },
                    resolveEndpoint = names::get,
                ) { from, to, tag, _ -> Triple(from, to, tag) }
                .toList()

        assertEquals(listOf(Triple("src", "dst", "keep")), outgoing)
        assertEquals(listOf(Triple("src", "dst", "keep")), incoming)
        assertEquals(listOf(setOf<WriteBuffer>(held)), reportedOut)
        assertEquals(listOf(setOf<WriteBuffer>(held)), reportedIn)
    }

    @Test
    fun `rejected tag or unresolved endpoint reports nothing`() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val src = view.addNode()
        val dst = view.addNode()
        val missingDst = view.addNode()
        val held = view.openBuffer(ReferenceEnumerationFixture())
        view.addEdge(src, dst, "other")
        view.addEdge(src, missingDst, "keep")
        held.hold()
        val resolved = ArrayList<Int>()
        val reported = ArrayList<Set<WriteBuffer>>()

        val records =
            view
                .walkSuppliedEdges(
                    nodeRow = src,
                    direction = EdgeDirection.OUTGOING,
                    observe = { reported += it },
                    acceptTag = { it == "keep" },
                    resolveEndpoint = { id ->
                        resolved += id
                        if (id == missingDst) null else "n$id"
                    },
                ) { from, to, _, _ -> from to to }
                .toList()

        assertTrue(records.isEmpty())
        assertEquals(listOf(src, missingDst), resolved)
        assertTrue(reported.isEmpty())
    }

    @Test
    fun `contents are read and reported only on demand`() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val src = view.addNode()
        val dst1 = view.addNode()
        val dst2 = view.addNode()
        val e1 = view.addEdge(src, dst1, "keep")
        view.addEdge(src, dst2, "keep")
        val contentHeld = view.openBuffer(ReferenceEnumerationFixture())
        view.atomic { view.setEdgeProperties(e1, mapOf("k" to StrVal("v"))) }
        contentHeld.hold()

        val reported = ArrayList<Set<WriteBuffer>>()
        var structureReads = 0
        var contentReads = 0
        val countingReads =
            object : SuppliedEdgeReads by view {
                override fun getSuppliedEdgeStructure(id: Int): Supplied<IStorage.EdgeStructure> {
                    structureReads++
                    return view.getSuppliedEdgeStructure(id)
                }

                override fun getSuppliedEdgeContents(id: Int): Supplied<ContentMap> {
                    contentReads++
                    return view.getSuppliedEdgeContents(id)
                }
            }

        val first =
            countingReads
                .walkSuppliedEdges(
                    nodeRow = src,
                    direction = EdgeDirection.OUTGOING,
                    observe = { reported += it },
                    acceptTag = { it == "keep" },
                    resolveEndpoint = { "n$it" },
                ) { _, _, _, contents -> contents }
                .first()

        assertEquals(1, structureReads)
        assertEquals(0, contentReads)
        assertEquals(listOf(emptySet<WriteBuffer>()), reported)

        val map = first()
        assertEquals(1, contentReads)
        assertEquals(StrVal("v"), map["k"]?.snapshot())
        assertEquals(listOf(emptySet(), setOf<WriteBuffer>(contentHeld)), reported)
    }

    @Test
    fun `empty result when node row is null or has no edges`() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val isolated = view.addNode()
        val reported = ArrayList<Set<WriteBuffer>>()

        val missing =
            view
                .walkSuppliedEdges(
                    nodeRow = null,
                    direction = EdgeDirection.OUTGOING,
                    observe = { reported += it },
                    acceptTag = { true },
                    resolveEndpoint = { "n$it" },
                ) { from, to, _, _ -> from to to }
                .toList()

        val empty =
            view
                .walkSuppliedEdges(
                    nodeRow = isolated,
                    direction = EdgeDirection.INCOMING,
                    observe = { reported += it },
                    acceptTag = { true },
                    resolveEndpoint = { "n$it" },
                ) { from, to, _, _ -> from to to }
                .toList()

        assertTrue(missing.isEmpty())
        assertTrue(empty.isEmpty())
        assertTrue(reported.isEmpty())
    }
}
