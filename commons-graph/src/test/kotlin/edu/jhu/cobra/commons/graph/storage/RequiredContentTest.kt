/**
 * Tests of whole-record selection and writing-buffer reference enumeration for required content.
 * - `commitAndPublish_useTheWholeOutsideFamilySet`: split references retain required fixed content.
 * - `commitAndPublish_honorRequiredNodeOwner`: the selector determines required node content through its owner.
 * - `publish_useTheWholeOpenFamilySet`: the open family's split references receive the same protection.
 * - `publish_sharesStructuralContextWithAnExplicitChild`: a plain parent's endpoints join its child's selector set.
 * - `retire_usesTheFinalPropertyWritersCodec`: a final node property uses its writing buffer's codec.
 * - `retire_usesTheFinalEdgePropertyWritersCodec`: the same rule applies to a kept edge's final properties.
 * - `retire_ignoresAPropertyTheFinalWriterDoesNotDecode`: equal payloads retain their final writing codec.
 * - `publish_refusesTheFinalPropertyWritersOutsideReference`: H checks a final property with its writer's codec.
 * - `publish_refusesStoredChangesAndMetadataNamingAnOutsideAllocation`: child codecs protect all edit kinds.
 * - `commitAndPublish_useTheFinalStoredPayloadWritersCodec`: actual writer codecs decide references and scalars.
 * - `publish_finalStoredPayloadUsesOnlyItsLastWriter`: equal overwrites and nulls replace the final codec.
 * - `publish_keepsOneMergeWriterAcrossExplicitChildren`: distinct child codecs retain one root merge change.
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.storage.ReferenceEnumerationFixture.Companion.refs
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.IntVal
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.Test
import kotlin.test.assertEquals

internal class RequiredContentTest {
    @Test
    fun commitAndPublish_useTheWholeOutsideFamilySet() {
        for (publish in listOf(false, true)) {
            for (nested in listOf(false, true)) {
                val base = createGraphStorage()
                val view = InterpretationStorage(base, ::graphWriteMerge)
                val source = view.addNode(emptyMap())
                val target = view.addNode(emptyMap())
                val anchor = view.addNode(emptyMap())
                val edge =
                    view.addEdge(
                        source,
                        target,
                        "fixed",
                        mapOf("p" to StrVal("v0"), "anchor" to IntVal(anchor.toLong())),
                    )
                val codec =
                    ReferenceEnumerationFixture(propertyNames = setOf("ref", "anchor"), selector = { r, retained ->
                        val needed = (r.properties["anchor"] as? IntVal)?.toInt()
                        r is EdgeRecord && r.src in retained && needed != null && needed in retained
                    })
                val record = EdgeRecord(source, target, "fixed", base.edgeContents(edge))
                assertEquals(true, codec.isRequiredContent(record, setOf(source, anchor)))
                val notices = mutableListOf<RevertNotice>()
                view.addRevertListener { notices += it }
                val a = view.openBuffer(codec)
                view.addNode(mapOf("ref" to refs(source)))
                val child = view.openBuffer()
                view.addNode(emptyMap())
                child.commit()
                view.addNode(mapOf("ref" to refs(anchor)))
                a.hold()
                val p = view.openBuffer(codec)
                view.addNode(mapOf("name" to StrVal("y")))
                val effectChild = if (nested) view.openBuffer() else null
                view.atomic { view.setEdgeProperties(edge, mapOf("p" to StrVal("v1"))) }
                effectChild?.commit()
                if (publish) p.hold()
                val scope = Refusal(listOfNotNull(a, child, p, effectChild), open = if (publish) null else p)
                StorageProbe(view, base, notices).assertRefused("whole family", scope) {
                    if (publish) view.publish(listOf(p)) else p.commit()
                }
                assertEquals(StrVal("v0"), base.getEdgeProperty(edge, "p"))
                assertEquals(
                    listOf(if (publish) 6 else 4, 2, 2),
                    listOf(codec.propertyCalls, codec.fixedCalls, codec.emitted),
                )
            }
        }
    }

    @Test
    fun commitAndPublish_honorRequiredNodeOwner() {
        for (publish in listOf(false, true)) {
            for (nested in listOf(false, true)) {
                val base = createGraphStorage()
                val view = InterpretationStorage(base, ::graphWriteMerge)
                val root = view.addNode(emptyMap())
                val required = view.addNode(mapOf("owner" to IntVal(root.toLong()), "p" to StrVal("v0")))
                val codec =
                    ReferenceEnumerationFixture(propertyNames = setOf("ref", "owner"), selector = { r, retained ->
                        val owner = (r.properties["owner"] as? IntVal)?.toInt()
                        r is NodeRecord && owner != null && owner in retained
                    })
                assertEquals(
                    true,
                    codec.isRequiredContent(NodeRecord(required, base.nodeContents(required)), setOf(root)),
                )
                val notices = mutableListOf<RevertNotice>()
                view.addRevertListener { notices += it }
                val a = view.openBuffer(codec)
                view.addNode(mapOf("ref" to refs(root)))
                a.hold()
                val p = view.openBuffer(codec)
                view.addNode(mapOf("name" to StrVal("y")))
                val child = if (nested) view.openBuffer() else null
                view.atomic { view.setNodeProperties(required, mapOf("p" to StrVal("v1"))) }
                child?.commit()
                if (publish) p.hold()
                val scope = Refusal(listOfNotNull(a, p, child), open = if (publish) null else p)
                StorageProbe(view, base, notices).assertRefused("required node owner", scope) {
                    if (publish) view.publish(listOf(p)) else p.commit()
                }
                assertEquals(StrVal("v0"), base.getNodeProperty(required, "p"))
            }
        }
    }

    @Test
    fun publish_useTheWholeOpenFamilySet() {
        val base = createGraphStorage()
        val view = InterpretationStorage(base, ::graphWriteMerge)
        val source = view.addNode(emptyMap())
        val target = view.addNode(emptyMap())
        val anchor = view.addNode(emptyMap())
        val edge = view.addEdge(source, target, "fixed", mapOf("p" to StrVal("v0")))
        val codec = ReferenceEnumerationFixture(selector = { record, retained ->
            record is EdgeRecord && source in retained && anchor in retained
        })
        val p = view.openBuffer(codec)
        view.addNode(mapOf("name" to StrVal("y")))
        view.atomic { view.setEdgeProperties(edge, mapOf("p" to StrVal("v1"))) }
        p.hold()
        val outside = view.openBuffer(codec)
        view.addNode(mapOf("ref" to refs(source)))
        val child = view.openBuffer()
        view.addNode(emptyMap())
        child.commit()
        view.addNode(mapOf("ref" to refs(anchor)))
        val notices = mutableListOf<RevertNotice>()
        view.addRevertListener { notices += it }

        val scope = Refusal(listOf(p, outside, child), open = outside)
        StorageProbe(view, base, notices).assertRefused("open whole family", scope) { view.publish(listOf(p)) }

        assertEquals(StrVal("v0"), base.getEdgeProperty(edge, "p"))
        assertEquals(listOf(6, 1, 2), listOf(codec.propertyCalls, codec.fixedCalls, codec.emitted))
    }

    @Test
    fun publish_sharesStructuralContextWithAnExplicitChild() {
        val base = createGraphStorage()
        val view = InterpretationStorage(base, ::graphWriteMerge)
        val source = view.addNode(emptyMap())
        val target = view.addNode(emptyMap())
        val anchor = view.addNode(emptyMap())
        val edge = view.addEdge(source, target, "fixed", mapOf("p" to StrVal("v0")))
        val p = view.openBuffer(ReferenceEnumerationFixture())
        view.addNode(mapOf("name" to StrVal("y")))
        view.atomic { view.setEdgeProperties(edge, mapOf("p" to StrVal("v1"))) }
        p.hold()
        val outside = view.openBuffer()
        view.addEdge(source, anchor, "semantic", emptyMap())
        val codec = ReferenceEnumerationFixture(selector = { record, retained ->
            record is EdgeRecord && source in retained && anchor in retained
        })
        val child = view.openBuffer(codec)
        view.addNode(emptyMap())
        child.commit()
        val notices = mutableListOf<RevertNotice>()
        view.addRevertListener { notices += it }

        val scope = Refusal(listOf(p, outside, child), open = outside)
        StorageProbe(view, base, notices).assertRefused("plain parent context", scope) { view.publish(listOf(p)) }

        assertEquals(StrVal("v0"), base.getEdgeProperty(edge, "p"))
        assertEquals(listOf(setOf(source, anchor)), codec.selections.map { it.second })
    }
    @Test
    fun retire_usesTheFinalPropertyWritersCodec() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val writer = ReferenceEnumerationFixture(propertyNames = setOf("bref"))
        val allocator = ReferenceEnumerationFixture(propertyNames = setOf("aref"))
        val parent = view.openBuffer(writer)
        val child = view.openBuffer(allocator)
        val root = view.addNode(emptyMap())
        val leaf = view.addNode(emptyMap())
        child.commit()
        view.atomic { view.setNodeProperties(root, mapOf("bref" to refs(leaf))) }
        assertEquals(listOf(leaf), writer.inProperty("bref", refs(leaf)))
        assertEquals(emptyList(), allocator.inProperty("bref", refs(leaf)))
        assertEquals(emptyList(), view.retire(listOf(child), listOf(root)))
        assertEquals(true, view.containsNode(leaf))
        parent.discard()
    }

    @Test
    fun retire_usesTheFinalEdgePropertyWritersCodec() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val writer = ReferenceEnumerationFixture(propertyNames = setOf("bref"))
        val allocator = ReferenceEnumerationFixture(propertyNames = setOf("aref"))
        val parent = view.openBuffer(writer)
        val child = view.openBuffer(allocator)
        val root = view.addNode(emptyMap())
        val leaf = view.addNode(emptyMap())
        val edge = view.addEdge(root, root, "fixed", emptyMap())
        child.commit()
        view.atomic { view.setEdgeProperties(edge, mapOf("bref" to refs(leaf))) }

        assertEquals(emptyList(), view.retire(listOf(child), listOf(root)))

        assertEquals(true, view.containsNode(leaf))
        assertEquals(true, view.containsEdge(edge))
        assertEquals(child, view.nodeSupplier(leaf))
        parent.discard()
    }

    @Test
    fun retire_ignoresAPropertyTheFinalWriterDoesNotDecode() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val parent = view.openBuffer(ReferenceEnumerationFixture(propertyNames = setOf("bref")))
        val child = view.openBuffer(ReferenceEnumerationFixture(propertyNames = setOf("aref")))
        val leaf = view.addNode(emptyMap())
        val root = view.addNode(mapOf("aref" to refs(leaf)))
        child.commit()
        view.atomic { view.setNodeProperties(root, mapOf("aref" to refs(leaf))) }

        assertEquals(emptyList(), view.retire(listOf(child), listOf(root)))

        assertEquals(false, view.containsNode(leaf))
        assertEquals(true, view.containsNode(root))
        assertEquals(child, view.nodeSupplier(root))
        parent.discard()
    }

    @Test
    fun publish_refusesTheFinalPropertyWritersOutsideReference() {
        val base = createGraphStorage()
        val view = InterpretationStorage(base, ::graphWriteMerge)
        val outside = view.openBuffer(ReferenceEnumerationFixture())
        val leaf = view.addNode(emptyMap())
        outside.hold()
        val parent = view.openBuffer(ReferenceEnumerationFixture(propertyNames = setOf("bref")))
        val child = view.openBuffer(ReferenceEnumerationFixture(propertyNames = setOf("aref")))
        val root = view.addNode(emptyMap())
        child.commit()
        view.atomic { view.setNodeProperties(root, mapOf("bref" to refs(leaf))) }
        parent.hold()
        val notices = mutableListOf<RevertNotice>()
        view.addRevertListener { notices += it }

        val scope = Refusal(listOf(outside, parent, child))
        StorageProbe(view, base, notices).assertRefused("final writer's reference", scope) {
            view.publish(listOf(parent))
        }
    }
    @Test
    fun publish_refusesStoredChangesAndMetadataNamingAnOutsideAllocation() {
        for (kind in listOf("node", "edge", "meta")) {
            val base = createGraphStorage()
            val view = InterpretationStorage(base, ::graphWriteMerge)
            val stored = view.addNode(emptyMap())
            val target = view.addNode(emptyMap())
            val edge = view.addEdge(stored, target, "semantic", emptyMap())
            val outside = view.openBuffer(ReferenceEnumerationFixture())
            val x = view.addNode(emptyMap())
            outside.hold()
            val parentCodec = ReferenceEnumerationFixture(propertyNames = emptySet(), metaNames = emptySet())
            val parent = view.openBuffer(parentCodec)
            view.addNode(mapOf("name" to StrVal("y")))
            val childCodec = ReferenceEnumerationFixture(propertyNames = setOf("payload"), metaNames = setOf("payload"))
            val child = view.openBuffer(childCodec)
            when (kind) {
                "node" -> view.atomic { view.setNodeProperties(stored, mapOf("payload" to refs(x))) }
                "edge" -> view.atomic { view.setEdgeProperties(edge, mapOf("payload" to refs(x))) }
                else -> view.setMeta("payload", refs(x))
            }
            child.commit()
            parent.hold()
            val notices = mutableListOf<RevertNotice>()
            view.addRevertListener { notices += it }
            StorageProbe(view, base, notices).assertRefused(kind, Refusal(listOf(outside, parent, child))) {
                view.publish(listOf(parent))
            }
        }
    }
    private class StoredPayload(private val kind: String) {
        val base = createGraphStorage()
        val view = InterpretationStorage(base, ::graphWriteMerge)
        private val stored = view.addNode(emptyMap())
        private val target = view.addNode(emptyMap())
        private val edge = view.addEdge(stored, target, "semantic", emptyMap())
        val outsideCodec = ReferenceEnumerationFixture()
        val outside = view.openBuffer(outsideCodec)
        val x = view.addNode(emptyMap())

        init {
            outside.hold()
        }

        fun write(value: IValue?) {
            when (kind) {
                "node" -> view.atomic { view.setNodeProperties(stored, mapOf("payload" to value)) }
                "edge" -> view.atomic { view.setEdgeProperties(edge, mapOf("payload" to value)) }
                "meta" -> view.setMeta("payload", value)
                else -> error("Unknown stored payload kind: $kind")
            }
        }

        fun value(): IValue? =
            when (kind) {
                "node" -> base.getNodeProperty(stored, "payload")
                "edge" -> base.getEdgeProperty(edge, "payload")
                "meta" -> base.getMeta("payload")
                else -> error("Unknown stored payload kind: $kind")
            }
    }

    @Test
    fun commitAndPublish_useTheFinalStoredPayloadWritersCodec() {
        verifyCommitAndPublishUseTheFinalStoredPayloadWritersCodec("node", false, false)
        verifyCommitAndPublishUseTheFinalStoredPayloadWritersCodec("node", false, true)
        verifyCommitAndPublishUseTheFinalStoredPayloadWritersCodec("node", true, false)
        verifyCommitAndPublishUseTheFinalStoredPayloadWritersCodec("node", true, true)
        verifyCommitAndPublishUseTheFinalStoredPayloadWritersCodec("edge", false, false)
        verifyCommitAndPublishUseTheFinalStoredPayloadWritersCodec("edge", false, true)
        verifyCommitAndPublishUseTheFinalStoredPayloadWritersCodec("edge", true, false)
        verifyCommitAndPublishUseTheFinalStoredPayloadWritersCodec("edge", true, true)
        verifyCommitAndPublishUseTheFinalStoredPayloadWritersCodec("meta", false, false)
        verifyCommitAndPublishUseTheFinalStoredPayloadWritersCodec("meta", false, true)
        verifyCommitAndPublishUseTheFinalStoredPayloadWritersCodec("meta", true, false)
        verifyCommitAndPublishUseTheFinalStoredPayloadWritersCodec("meta", true, true)
    }

    private fun verifyCommitAndPublishUseTheFinalStoredPayloadWritersCodec(kind: String, publish: Boolean, writerDecodes: Boolean) {
        val payload = StoredPayload(kind)
        val view = payload.view
        val parentNames = if (writerDecodes) emptySet() else setOf("payload")
        val childNames = if (writerDecodes) setOf("payload") else emptySet()
        val parentCodec = ReferenceEnumerationFixture(propertyNames = parentNames, metaNames = parentNames)
        val parent = view.openBuffer(parentCodec)
        val y = view.addNode(mapOf("name" to StrVal("y")))
        val childCodec = ReferenceEnumerationFixture(propertyNames = childNames, metaNames = childNames)
        val child = view.openBuffer(childCodec)
        payload.write(refs(payload.x))
        child.commit()
        if (publish) parent.hold()
        val notices = mutableListOf<RevertNotice>()
        view.addRevertListener { notices += it }

        if (writerDecodes) {
            val scope = Refusal(listOf(payload.outside, parent, child), open = if (publish) null else parent)
            StorageProbe(view, payload.base, notices).assertRefused(kind, scope) {
                if (publish) view.publish(listOf(parent)) else parent.commit()
            }
        } else {
            if (publish) view.publish(listOf(parent)) else parent.commit()
            assertEquals(refs(payload.x), payload.value())
            assertEquals(StrVal("y"), view.getNodeProperty(y, "name"))
            assertEquals(null, view.nodeSupplier(y))
            assertEquals(payload.outside, view.nodeSupplier(payload.x))
            assertEquals(WriteBuffer.State.COMMITTED, parent.state)
            assertEquals(WriteBuffer.State.HELD, payload.outside.state)
            assertEquals(if (publish) 1 else 0, notices.size)
        }
        println("CODEC_COST fixture=storedWriter kind=$kind publish=$publish writerDecodes=$writerDecodes " +
            "questions=${questionCount(payload.outsideCodec, parentCodec, childCodec)}")
        assertEquals(if (publish) 2 else 1, parentCodec.propertyCalls + parentCodec.metaCalls)
        assertEquals(if (publish) 2 else 1, childCodec.propertyCalls + childCodec.metaCalls)
        assertEquals(if (writerDecodes) (if (publish) 2 else 1) else 0, childCodec.emitted)
    }

    @Test
    fun publish_finalStoredPayloadUsesOnlyItsLastWriter() {
        verifyPublishFinalStoredPayloadUsesOnlyItsLastWriter("node", "reference")
        verifyPublishFinalStoredPayloadUsesOnlyItsLastWriter("node", "scalar")
        verifyPublishFinalStoredPayloadUsesOnlyItsLastWriter("node", "absent")
        verifyPublishFinalStoredPayloadUsesOnlyItsLastWriter("edge", "reference")
        verifyPublishFinalStoredPayloadUsesOnlyItsLastWriter("edge", "scalar")
        verifyPublishFinalStoredPayloadUsesOnlyItsLastWriter("edge", "absent")
        verifyPublishFinalStoredPayloadUsesOnlyItsLastWriter("meta", "reference")
        verifyPublishFinalStoredPayloadUsesOnlyItsLastWriter("meta", "scalar")
        verifyPublishFinalStoredPayloadUsesOnlyItsLastWriter("meta", "absent")
    }

    private fun verifyPublishFinalStoredPayloadUsesOnlyItsLastWriter(kind: String, finalKind: String) {
        val payload = StoredPayload(kind)
        val view = payload.view
        val parentCodec = ReferenceEnumerationFixture(propertyNames = emptySet(), metaNames = emptySet())
        val parent = view.openBuffer(parentCodec)
        val y = view.addNode(mapOf("name" to StrVal("y")))
        val firstCodec = ReferenceEnumerationFixture(propertyNames = setOf("payload"), metaNames = setOf("payload"))
        val first = view.openBuffer(firstCodec)
        payload.write(refs(payload.x))
        first.commit()
        val lastNames = if (finalKind == "reference") setOf("payload") else emptySet()
        val lastCodec = ReferenceEnumerationFixture(propertyNames = lastNames, metaNames = lastNames)
        val last = view.openBuffer(lastCodec)
        val finalValue = if (finalKind == "absent") null else refs(payload.x)
        payload.write(finalValue)
        last.commit()
        parent.hold()
        assertEquals(1, firstCodec.propertyCalls + firstCodec.metaCalls, "original first writer indexed at hold")
        val firstBefore = firstCodec.propertyCalls + firstCodec.metaCalls
        val lastBefore = lastCodec.propertyCalls + lastCodec.metaCalls
        val emittedBefore = lastCodec.emitted
        assertEquals(if (finalKind == "absent") 0 else 1, lastBefore, "final original slot indexed at hold")
        val notices = mutableListOf<RevertNotice>()
        view.addRevertListener { notices += it }

        if (finalKind == "reference") {
            val scope = Refusal(listOf(payload.outside, parent, first, last))
            StorageProbe(view, payload.base, notices).assertRefused(kind, scope) { view.publish(listOf(parent)) }
        } else {
            view.publish(listOf(parent))
            assertEquals(finalValue, payload.value())
            assertEquals(StrVal("y"), view.getNodeProperty(y, "name"))
            assertEquals(null, view.nodeSupplier(y))
            assertEquals(payload.outside, view.nodeSupplier(payload.x))
        }
        println("CODEC_COST fixture=lastWriter kind=$kind finalKind=$finalKind " +
            "questions=${questionCount(payload.outsideCodec, parentCodec, firstCodec, lastCodec)}")
        assertEquals(0, firstCodec.propertyCalls + firstCodec.metaCalls - firstBefore)
        assertEquals(if (finalKind == "absent") 0 else 1, lastCodec.propertyCalls + lastCodec.metaCalls - lastBefore)
        assertEquals(if (finalKind == "reference") 1 else 0, lastCodec.emitted - emittedBefore)
    }

    @Test
    fun publish_keepsOneMergeWriterAcrossExplicitChildren() {
        verifyPublishKeepsOneMergeWriterAcrossExplicitChildren("node")
        verifyPublishKeepsOneMergeWriterAcrossExplicitChildren("edge")
        verifyPublishKeepsOneMergeWriterAcrossExplicitChildren("meta")
    }

    private fun verifyPublishKeepsOneMergeWriterAcrossExplicitChildren(kind: String) {
        val payload = StoredPayload(kind)
        val view = payload.view
        val parent = view.openBuffer(ReferenceEnumerationFixture())
        val y = view.addNode(mapOf("name" to StrVal("y")))
        val first = view.openBuffer(ReferenceEnumerationFixture(propertyNames = setOf("first")))
        payload.write(StrVal("v1"))
        first.commit()
        val last = view.openBuffer(ReferenceEnumerationFixture(propertyNames = setOf("last")))
        payload.write(StrVal("v2"))
        last.commit()
        parent.hold()

        view.publish(listOf(parent))

        assertEquals(StrVal("v2"), payload.value())
        assertEquals(StrVal("y"), view.getNodeProperty(y, "name"))
        assertEquals(null, view.nodeSupplier(y))
        assertEquals<List<WriteBuffer>>(listOf(first, last), parent.committed)
        assertEquals(payload.outside, view.nodeSupplier(payload.x))
    }
    private fun questionCount(vararg codecs: ReferenceEnumerationFixture): Int = codecs.sumOf {
        it.propertyCalls + it.metaCalls + it.tagCalls + it.fixedCalls
    }

}
