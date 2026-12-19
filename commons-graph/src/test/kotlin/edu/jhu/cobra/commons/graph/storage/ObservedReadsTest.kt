package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/*
 * Behavior tests for ObservedReads and the image reads over it (design-observed-images.md; spec-observed-images.md).
 *
 * - `a plain read without an observer shows no held edge and reports nothing` -- the storage's own read
 * - `a supplied read reports its suppliers` -- the held buffer that wrote the edge
 * - `a node lookup observes the identity before the image is read` -- a found image observes nothing
 * - `a foreign tag yields no image and reads nothing more` -- the structure is the only read
 * - `both endpoints are observed before either is resolved` -- then the contents lose the reserved keys
 */
internal class ObservedReadsTest {
    private val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
    private val source = view.addNode()
    private val target = view.addNode()
    private val held = view.openBuffer(ReferenceEnumerationFixture())
    private val edge = view.addEdge(source, target, "tag")
    private val heldSource = view.addNode()
    private val heldTarget = view.addNode()
    private val between =
        view.addEdge(
            heldSource,
            heldTarget,
            "tag",
            mapOf("reserved" to StrVal("r"), "kept" to StrVal("k")),
        )
    private val observed = ArrayList<Set<WriteBuffer>>()

    init {
        held.hold()
    }

    @Test
    fun `a plain read without an observer shows no held edge and reports nothing`() {
        val reads = observedReads(view, null)

        assertEquals(emptySet(), reads.outgoing(source))
        assertNull(reads.exactOutgoing(source, setOf<IValue>(StrVal("a")), StrVal("b")))
        assertTrue(observed.isEmpty())
    }

    @Test
    fun `a supplied read reports its suppliers`() {
        val reads = observedReads(view) { observed += it }

        assertEquals(setOf(edge), reads.outgoing(source))

        assertEquals(listOf(setOf<WriteBuffer>(held)), observed)
    }

    @Test
    fun `a node lookup observes the identity before the image is read`() {
        val reads = observedReads(view) { observed += it }
        val seen = ArrayList<Int>()

        assertEquals("found", reads.lookupNode(heldSource, { "found" }) { error("read") })
        assertTrue(observed.isEmpty())
        val image =
            reads.lookupNode(heldSource, { null }) {
                seen += observed.size
                "image"
            }

        assertEquals("image", image)
        assertEquals(listOf(1), seen)
        assertEquals(listOf(setOf<WriteBuffer>(held)), observed)
    }

    @Test
    fun `a foreign tag yields no image and reads nothing more`() {
        val reads = observedReads(view) { observed += it }

        val image =
            reads.captureEdge(
                between,
                { false },
                emptySet(),
                { error("source") },
                { error("target") },
            ) { _, _, _, _ -> "image" }

        assertNull(image)
        assertEquals(1, observed.size)
    }

    @Test
    fun `both endpoints are observed before either is resolved`() {
        val events = ArrayList<String>()
        val reads = observedReads(view) { events += "observe" }

        val contents =
            reads.captureEdge(
                between,
                { it == "tag" },
                setOf("reserved"),
                {
                    events += "source"
                    "s"
                },
                {
                    events += "target"
                    "t"
                },
            ) { s, t, tag, map -> Triple("$s$t$tag", map, map.size) }
        val (name, map, size) = checkNotNull(contents)

        assertEquals("sttag", name)
        assertTrue(events.indexOf("source") >= 2)
        assertEquals(events.indexOf("source") + 1, events.indexOf("target"))
        assertEquals(setOf("kept"), map.keys)
        assertEquals(1, size)
        map["added"] = PropertyValue.legacy(StrVal("a"))
        assertEquals(setOf("kept", "added"), map.keys)
    }
}
