/*
 * Protection of required content on commit and publication.
 * - `commit_preservesRequiredStoredFixedEdge` -- a stored fixed edge of a node a held buffer's value names survives the
 *   commit that deletes it, and an equal write of the node's content commits
 * - `commitAndPublish_refuseRequiredStoredWriter` -- an unequal change of a fixed edge a held buffer itself writes is
 *   refused in both paths, directly and through a committed child, with every state unchanged
 * - `commitAndPublish_consultEveryOutsideCodec` -- a later outside buffer whose codec requires the content is
 *   consulted whatever an earlier outside codec says, in either order
 * - `commit_reusesOutsideReferenceInspection` -- the refusal enumerates an outside buffer's values once, in the
 *   inspection that checks its other dependencies
 * - `commit_refusesUnequalRequiredFixedContentBeforeMutation`,
 *   `publish_refusesUnequalRequiredFixedContentBeforeMutation` -- an unequal change of a required fixed edge or
 *   required node, or the deletion of such an edge, in a direct or a committed-child record, fails with every
 *   write, binding and notice unchanged
 * - `commitAndPublish_acceptEqualRequiredFixedContent` -- equal writes of the same content commit and publish with
 *   the outside buffer still held
 * - `commitAndPublish_keepEqualRequiredNodeContent` -- an equal write of a node a selector requires commits and
 *   publishes, in both nesting modes, with the outside buffer still held
 * - `commit_comparisonAsksOnlyForUnequalEffectsOnStoredContent` -- an equal write asks the selector nothing; the
 *   refused deletion asks once, with the whole edge record and the nodes the outside value names
 * - `cost_countsReachedFixedContentComparisons` -- a refused commit of a changed fixed edge reads and compares each
 *   written edge once, also beside held buffers without writes, and asks the outside enumeration and the selector
 *   once each
 * - `commit_allowsLawfulNonFixedSemanticWrite`, `publish_allowsLawfulNonFixedSemanticWrite` -- an unequal change or a
 *   deletion of a stored semantic edge of a named node is admitted, and the stored value is the requested one
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.storage.ReferenceEnumerationFixture.Companion.FIXED
import edu.jhu.cobra.commons.graph.storage.ReferenceEnumerationFixture.Companion.REFERENCE
import edu.jhu.cobra.commons.graph.storage.ReferenceEnumerationFixture.Companion.SEMANTIC
import edu.jhu.cobra.commons.graph.storage.ReferenceEnumerationFixture.Companion.refs
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.ListVal
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class RequiredContentAdmissionTest {
    @Test
    fun commit_preservesRequiredStoredFixedEdge() {
        val base = createGraphStorage()
        val view = InterpretationStorage(base, ::graphWriteMerge)
        val codec = ReferenceEnumerationFixture()
        val u = view.addNode(mapOf("p" to StrVal("v0")))
        val target = view.addNode(emptyMap())
        val edge = view.addEdge(u, target, "fixed", emptyMap())
        val notices = mutableListOf<RevertNotice>()
        view.addRevertListener { notices += it }
        val a = view.openBuffer(codec)
        view.addNode(mapOf("ref" to refs(u)))
        a.hold()
        val equal = view.openBuffer(codec)
        view.atomic { view.setNodeProperties(u, mapOf("p" to StrVal("v0"))) }
        equal.commit()
        assertEquals(true, base.containsEdge(edge))
        val p = view.openBuffer(codec)
        view.addNode(mapOf("name" to StrVal("y")))
        view.atomic { view.deleteEdge(edge) }

        StorageProbe(view, base, notices).assertRefused("supplied body", Refusal(listOf(a, p), open = p)) { p.commit() }

        assertEquals(true, base.containsEdge(edge))
        assertEquals(StrVal("v0"), base.getNodeProperty(u, "p"))
        assertEquals(0, base.nodeIDs.count { base.getNodeProperty(it, "name") == StrVal("y") })
    }

    @Test
    fun commitAndPublish_refuseRequiredStoredWriter() {
        for (publish in listOf(false, true)) {
            for (nested in listOf(false, true)) {
                val base = createGraphStorage()
                val view = InterpretationStorage(base, ::graphWriteMerge)
                val u = view.addNode(emptyMap())
                val v = view.addNode(emptyMap())
                val edge = view.addEdge(u, v, FIXED, mapOf("p" to StrVal("v0")))
                val notices = mutableListOf<RevertNotice>()
                view.addRevertListener { notices += it }
                val a = view.openBuffer(ReferenceEnumerationFixture())
                view.atomic { view.setEdgeProperties(edge, mapOf("p" to StrVal("v0"))) }
                a.hold()
                val p = view.openBuffer(ReferenceEnumerationFixture())
                view.addNode(mapOf("name" to StrVal("y")))
                val child = if (nested) view.openBuffer() else null
                view.atomic { view.setEdgeProperties(edge, mapOf("p" to StrVal("v1"))) }
                child?.commit()
                if (publish) p.hold()

                val scope = Refusal(listOfNotNull(a, p, child), open = if (publish) null else p)
                StorageProbe(view, base, notices).assertRefused("publish=$publish nested=$nested", scope) {
                    if (publish) view.publish(listOf(p)) else p.commit()
                }

                assertEquals(StrVal("v0"), base.getEdgeProperty(edge, "p"))
            }
        }
    }

    @Test
    fun commitAndPublish_consultEveryOutsideCodec() {
        for (publish in listOf(false, true)) {
            for (reverse in listOf(false, true)) {
                val base = createGraphStorage()
                val view = InterpretationStorage(base, ::graphWriteMerge)
                val u = view.addNode(emptyMap())
                val v = view.addNode(emptyMap())
                val edge = view.addEdge(u, v, FIXED, mapOf("p" to StrVal("v0")))
                val no = ReferenceEnumerationFixture(selector = { _, _ -> false })
                val yes = ReferenceEnumerationFixture()
                val held =
                    (if (reverse) listOf(yes, no) else listOf(no, yes)).map { codec ->
                        view.openBuffer(codec).also {
                            view.addNode(mapOf(REFERENCE to refs(u)))
                            it.hold()
                        }
                    }
                val p = view.openBuffer(yes)
                view.addNode(emptyMap())
                view.atomic { view.setEdgeProperties(edge, mapOf("p" to StrVal("v1"))) }
                if (publish) p.hold()
                val notices = mutableListOf<RevertNotice>()
                view.addRevertListener { notices += it }

                val scope = Refusal(held + p, open = if (publish) null else p)
                StorageProbe(view, base, notices).assertRefused("publish=$publish reverse=$reverse", scope) {
                    if (publish) view.publish(listOf(p)) else p.commit()
                }
            }
        }
    }

    @Test
    fun commit_reusesOutsideReferenceInspection() {
        val base = createGraphStorage()
        val view = InterpretationStorage(base, ::graphWriteMerge)
        val outside = ReferenceEnumerationFixture()
        val u = view.addNode(emptyMap())
        val v = view.addNode(emptyMap())
        val edge = view.addEdge(u, v, FIXED, mapOf("p" to StrVal("v0")))
        val a = view.openBuffer(outside)
        view.addNode(mapOf(REFERENCE to refs(u)))
        a.hold()
        val p = view.openBuffer(ReferenceEnumerationFixture())
        view.atomic { view.deleteNode(view.addNode(emptyMap())) }
        view.atomic { view.setEdgeProperties(edge, mapOf("p" to StrVal("v1"))) }
        val notices = mutableListOf<RevertNotice>()
        view.addRevertListener { notices += it }

        StorageProbe(view, base, notices).assertRefused("one inspection", Refusal(listOf(a, p), open = p)) {
            p.commit()
        }

        assertEquals(1, outside.propertyCalls, "hold captures once; admission consumes captured outside IDs")
    }

    // A stored edge of [tag] from a stored source, which a held buffer names by the value of a node it adds.
    private class RequiredEdge(tag: String, val codec: ReferenceEnumerationFixture = ReferenceEnumerationFixture()) {
        val base = createGraphStorage()
        val view = InterpretationStorage(base, ::graphWriteMerge)
        val source = view.addNode(mapOf("p" to StrVal("v0")))
        val target = view.addNode(emptyMap())
        val edge = view.addEdge(source, target, tag, mapOf("p" to StrVal("v0")))
        private val notices = mutableListOf<RevertNotice>().also { list -> view.addRevertListener { list += it } }
        val probe = StorageProbe(view, base, notices)
        val naming: HoldableBuffer =
            view.openBuffer(codec).also {
                view.addNode(mapOf(REFERENCE to refs(source)))
                it.hold()
            }
        var y = 0

        // Opens the writing buffer, adds the node y and runs [effect], in a committed child when [nested].
        fun write(nested: Boolean, effect: RequiredEdge.() -> Unit): HoldableBuffer {
            val buffer = view.openBuffer(codec)
            y = view.addNode(mapOf("name" to StrVal("y")))
            if (nested) {
                val child = view.openBuffer()
                effect()
                child.commit()
            } else {
                effect()
            }
            return buffer
        }

        // The stored property of the edge, none once the edge is deleted.
        fun edgeValue(): IValue? = if (base.containsEdge(edge)) base.getEdgeProperty(edge, "p") else null

        fun yCount() = base.nodeIDs.count { base.getNodeProperty(it, "name") == StrVal("y") }

        fun assertUntouched() {
            assertEquals<List<Any?>>(
                listOf(true, StrVal("v0"), StrVal("v0"), 0),
                listOf(
                    base.containsEdge(edge),
                    base.getEdgeProperty(edge, "p"),
                    base.getNodeProperty(source, "p"),
                    yCount(),
                ),
            )
        }
    }

    private val requiredNodeCodec =
        ReferenceEnumerationFixture(selector = { record, retained -> record is NodeRecord && record.id in retained })

    private val requiredEffects: Map<String, RequiredEdge.() -> Unit> =
        mapOf(
            "edge change" to { view.atomic { view.setEdgeProperties(edge, mapOf("p" to StrVal("v1"))) } },
            "edge deletion" to { view.atomic { view.deleteEdge(edge) } },
        )

    // The unequal effects on required content: a fixed edge changed or deleted, and a required node changed.
    private fun unequalCases(): List<Triple<String, RequiredEdge, RequiredEdge.() -> Unit>> =
        requiredEffects.map { (name, effect) -> Triple(name, RequiredEdge(FIXED), effect) } +
            Triple<String, RequiredEdge, RequiredEdge.() -> Unit>(
                "node content",
                RequiredEdge(SEMANTIC, requiredNodeCodec),
            ) { view.atomic { view.setNodeProperties(source, mapOf("p" to StrVal("v1"))) } }

    @Test
    fun commit_refusesUnequalRequiredFixedContentBeforeMutation() {
        for (nested in listOf(false, true)) {
            for ((name, required, effect) in unequalCases()) {
                val p = required.write(nested, effect)

                val scope = Refusal(listOf(required.naming, p), open = p)
                required.probe.assertRefused("$name nested=$nested", scope) { p.commit() }

                required.assertUntouched()
            }
        }
    }

    @Test
    fun publish_refusesUnequalRequiredFixedContentBeforeMutation() {
        for (nested in listOf(false, true)) {
            for ((name, required, effect) in unequalCases()) {
                val p = required.write(nested, effect)
                p.hold()

                required.probe.assertRefused("$name nested=$nested", Refusal(listOf(required.naming, p))) {
                    required.view.publish(listOf(p))
                }

                required.assertUntouched()
            }
        }
    }

    @Test
    fun commitAndPublish_acceptEqualRequiredFixedContent() {
        for (published in listOf(false, true)) {
            val required = RequiredEdge(FIXED)
            val p =
                required.write(nested = false) {
                    view.atomic { view.setEdgeProperties(edge, mapOf("p" to StrVal("v0"))) }
                    view.atomic { view.setNodeProperties(source, mapOf("p" to StrVal("v0"))) }
                }
            if (published) {
                p.hold()
                required.view.publish(listOf(p))
            } else {
                p.commit()
            }

            assertEquals<List<Any?>>(
                listOf(WriteBuffer.State.HELD, true, StrVal("v0"), 1, StrVal("y"), 0),
                listOf(
                    required.naming.state,
                    required.base.containsEdge(required.edge),
                    required.base.getEdgeProperty(required.edge, "p"),
                    required.yCount(),
                    required.view.getNodeProperty(required.y, "name"),
                    required.codec.fixedCalls,
                ),
                "published=$published",
            )
        }
    }

    @Test
    fun commitAndPublish_keepEqualRequiredNodeContent() {
        for (published in listOf(false, true)) {
            for (nested in listOf(false, true)) {
                val required = RequiredEdge(SEMANTIC, requiredNodeCodec)
                val p = required.write(nested) {
                    view.atomic { view.setNodeProperties(source, mapOf("p" to StrVal("v0"))) }
                }
                if (published) {
                    p.hold()
                    required.view.publish(listOf(p))
                } else {
                    p.commit()
                }

                assertEquals<List<Any?>>(
                    listOf(StrVal("v0"), true, null, WriteBuffer.State.HELD, 1),
                    listOf(
                        required.view.getNodeProperty(required.source, "p"),
                        required.view.containsNode(required.y),
                        required.view.nodeSupplier(required.y),
                        required.naming.state,
                        required.yCount(),
                    ),
                    "published=$published nested=$nested",
                )
            }
        }
    }

    @Test
    fun commit_comparisonAsksOnlyForUnequalEffectsOnStoredContent() {
        val required = RequiredEdge(FIXED)
        val p = required.write(nested = false) { view.atomic { view.deleteEdge(edge) } }

        assertFailsWith<IllegalStateException> { p.commit() }

        val (record, retained) = required.codec.selections.single()
        assertEquals<List<Any?>>(
            listOf(required.source, required.target, FIXED, mapOf("p" to StrVal("v0")), setOf(required.source)),
            listOf(
                (record as EdgeRecord).src,
                record.dst,
                record.tag,
                record.properties,
                retained,
            ),
        )
    }

    @Test
    fun commit_allowsLawfulNonFixedSemanticWrite() {
        for ((name, effect) in requiredEffects) {
            val required = RequiredEdge(SEMANTIC)
            val p = required.write(nested = false, effect)

            p.commit()

            assertEquals<List<Any?>>(
                listOf(name == "edge deletion", WriteBuffer.State.HELD, semanticValue(name), StrVal("y")),
                listOf(
                    !required.base.containsEdge(required.edge),
                    required.naming.state,
                    required.edgeValue(),
                    required.view.getNodeProperty(required.y, "name"),
                ),
                name,
            )
        }
    }

    // The stored value of the semantic edge's property after the effect [name]: the change writes it, a deletion
    // leaves none.
    private fun semanticValue(name: String): IValue? = if (name == "edge change") StrVal("v1") else null

    @Test
    fun publish_allowsLawfulNonFixedSemanticWrite() {
        for ((name, effect) in requiredEffects) {
            val required = RequiredEdge(SEMANTIC)
            val p = required.write(nested = false, effect)
            p.hold()

            required.view.publish(listOf(p))

            assertEquals<List<Any?>>(
                listOf(name == "edge deletion", WriteBuffer.State.HELD, semanticValue(name), StrVal("y")),
                listOf(
                    !required.base.containsEdge(required.edge),
                    required.naming.state,
                    required.edgeValue(),
                    required.view.getNodeProperty(required.y, "name"),
                ),
                name,
            )
        }
    }

    // A commit refused over a changed fixed edge reads and compares each written edge once, whatever the number of
    // held buffers without writes.
    @Test
    fun cost_countsReachedFixedContentComparisons() {
        for (edges in listOf(1, 4, 16)) for (empty in listOf(0, 1, 8)) verifyComparisons(edges, empty)
    }

    private fun verifyComparisons(edges: Int, empty: Int) {
        var propertyReads = 0
        var comparisons = 0

        class CountedValue(
            val text: String,
        ) {
            override fun equals(other: Any?): Boolean {
                comparisons++
                return other is CountedValue && text == other.text
            }

            override fun hashCode(): Int = text.hashCode()
        }

        val values =
            object : PropertyCodec<CountedValue> {
                override fun capture(value: CountedValue): CountedValue = value

                override fun decode(value: IValue) = CountedValue(((value as ListVal).single() as StrVal).core)

                override fun encode(value: CountedValue): IValue = ListVal(StrVal(value.text))
            }
        val key = PropertyKey("p", CountedValue::class, values)
        val raw = StorageAccess(LayeredStorageImpl(StorageSchema(listOf(key))))
        val counted =
            object : RevertibleContentStorage by raw {
                override val registered =
                    object : ContentAccess by raw.registered {
                        override fun getEdgeContent(
                            id: Int,
                            name: String,
                            layer: StorageLayer,
                        ) = raw.registered.getEdgeContent(id, name, layer).also { propertyReads++ }
                    }

                override fun getEdgeProperty(id: Int, name: String): IValue? {
                    propertyReads++
                    return raw.getEdgeProperty(id, name)
                }
            }
        val countingView = InterpretationStorage(counted, ::graphWriteMerge)
        val codec = ReferenceEnumerationFixture()
        val u = countingView.addNode(emptyMap())
        val v = countingView.addNode(emptyMap())
        val equal = List(edges - 1) { countingView.addEdge(u, v, "equal$it", mapOf("p" to ListVal(StrVal("v0")))) }
        val edge = countingView.addEdge(u, v, FIXED, mapOf("p" to ListVal(StrVal("v0"))))
        repeat(empty) { countingView.openBuffer(codec).hold() }
        val naming = countingView.openBuffer(codec)
        countingView.addNode(mapOf(REFERENCE to refs(u)))
        naming.hold()
        val writer = countingView.openBuffer()
        countingView.atomic {
            equal.forEach { countingView.setEdgeProperties(it, mapOf("p" to ListVal(StrVal("v0")))) }
        }
        countingView.atomic { countingView.setEdgeProperties(edge, mapOf("p" to ListVal(StrVal("v1")))) }
        propertyReads = 0
        comparisons = 0
        val countingNotices = mutableListOf<RevertNotice>()
        countingView.addRevertListener { countingNotices += it }

        StorageProbe(countingView, counted, countingNotices)
            .assertRefused("comparison", Refusal(listOf(naming, writer), open = writer)) { writer.commit() }

        assertEquals<List<Any?>>(
            listOf(edges, edges, 1, 1, 1),
            listOf(propertyReads, comparisons, codec.propertyCalls, codec.fixedCalls, codec.emitted),
            "$edges written edges, $empty held buffers without writes",
        )
    }
}
