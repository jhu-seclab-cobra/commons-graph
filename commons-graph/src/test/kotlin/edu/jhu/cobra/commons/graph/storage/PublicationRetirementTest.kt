/*
 * - `only the completed child joins the enclosing buffer` checks the direct child before and after commit.
 * - `committed writes keep captured references after removal` checks each source of an erased identity.
 * - should publish the last parent write with the first before-image
 * - should release a middle child and publish surviving IDs
 * - should retain the creation edge and its endpoint
 * - `retirement refuses an explicit edge root without an enumeration` checks refusal before pruning or notice.
 * - `retirement keeps an addition only for a surviving edit or deletion` checks both root sources and codecs.
 * - should enumerate equal content through its last writer
 * - should coalesce added edges into the first or stored edge
 * - should refuse a group until the referenced allocation joins it
 * - should report the supplier of a removal from an empty pair
 * - should publish captured content into the physical layer
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphMergeLaws
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.PropertyChange
import edu.jhu.cobra.commons.graph.PropertyMergeLaw
import edu.jhu.cobra.commons.graph.WriterChange
import edu.jhu.cobra.commons.graph.nodeOwnersKey
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.IntVal
import edu.jhu.cobra.commons.value.SetVal
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class PublicationRetirementTest {
    @Test
    fun `retiring siblings compacts each affected parent once in survivor order`() {
        for (width in listOf(1, 4, 16, 64)) {
            val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
            val parent = view.openBuffer(ReferenceEnumerationFixture())
            val children = List(width) { view.openBuffer().also { it.commit() } }
            val selected = children.filterIndexed { index, _ -> index % 2 == 0 }.reversed()
            assertEquals(selected, view.retire(selected, emptyList()))
            assertEquals(children - selected.toSet(), parent.committed)
            assertEquals(width.toLong(), parent.stack.work.committedChildVisits)
            parent.discard()
        }
    }

    @Test
    fun `retirement refuses an explicit edge root without an enumeration`() {
        createGraphStorage().use { base ->
            val view = InterpretationStorage(base, ::graphWriteMerge)
            val notices = mutableListOf<RevertNotice>()
            view.addRevertListener { notices += it }
            val parent = view.openBuffer()
            val child = view.openBuffer()
            val source = view.addNode()
            val target = view.addNode()
            val unrelated = view.addNode()
            val edge = view.addEdge(source, target, ReferenceEnumerationFixture.SEMANTIC)
            child.commit()
            val retiring = listOf(child)
            val roots = view.retirementRoots(retiring, emptySet(), setOf(edge))

            val failure = assertFailsWith<IllegalStateException> { view.retire(retiring, roots) }

            assertEquals("Only a holdable buffer can be retired", failure.message)
            assertEquals(setOf(source, target, unrelated), view.nodeIDs)
            assertEquals(setOf(edge), view.edgeIDs)
            assertEquals(emptyList(), notices)
            parent.discard()
        }
    }

    @Test
    fun `retirement keeps an addition only for a surviving edit or deletion`() {
        val flags = listOf(false, true)
        val pairs = flags.flatMap { first -> flags.map { second -> first to second } }
        for ((indexed, enumerated) in pairs) {
            for ((delete, together) in pairs) {
                checkEditedEdge(indexed, enumerated, delete, together)
            }
        }
    }

    private fun checkEditedEdge(indexed: Boolean, enumerated: Boolean, delete: Boolean, together: Boolean) {
        createGraphStorage().use { base ->
            val view = InterpretationStorage(base, ::graphWriteMerge)
            val parent = if (enumerated) view.openBuffer(ReferenceEnumerationFixture()) else view.openBuffer()
            val creator = view.openBuffer()
            val source = view.addNode()
            val target = view.addNode()
            val unrelated = view.addNode()
            val edge = view.addEdge(source, target, ReferenceEnumerationFixture.SEMANTIC, mapOf("p" to IntVal(1)))
            val required = view.addEdge(target, source, ReferenceEnumerationFixture.FIXED)
            creator.commit()
            val writer = view.openBuffer()
            view.atomic {
                if (delete) view.deleteEdge(edge) else view.setEdgeProperties(edge, mapOf("p" to IntVal(2)))
            }
            writer.commit()

            val retiring = if (together) listOf(creator, writer) else listOf(creator)
            val roots = if (indexed) view.retirementRoots(retiring, emptySet()) else emptySet<Int>()
            val released = view.retire(retiring, roots)

            val case = "indexed=$indexed enumerated=$enumerated delete=$delete together=$together"
            assertEquals(if (together) retiring.toSet() else emptySet(), released.toSet(), case)
            assertFalse(view.containsNode(unrelated), case)
            if (parent is HoldableBuffer) {
                parent.hold()
                view.publish(listOf(parent))
            } else {
                parent.commit()
            }
            assertEquals(if (together) emptySet() else setOf(source, target), view.nodeIDs, case)
            assertEquals(enumerated && !together, view.containsEdge(required), case)
            assertEquals(!delete && !together, view.containsEdge(edge), case)
            if (!delete && !together) assertEquals(IntVal(2), view.getEdgeProperty(edge, "p"), case)
        }
    }

    @Test
    fun `only the completed child joins the enclosing buffer`() {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        val enclosing = view.openBuffer(ReferenceEnumerationFixture())
        val child = view.openBuffer(ReferenceEnumerationFixture())
        val previous = view.openBuffer()
        previous.commit()
        val retained = view.openBuffer()
        val target = view.addNode()
        retained.commit()
        view.retire(listOf(previous), listOf(target))
        val current = view.openBuffer()
        val source = view.addNode()
        view.addEdge(source, target, "link")
        assertEquals(emptyList(), enclosing.committed)
        current.commit()
        view.openBuffer().discard()
        child.commit()
        assertEquals(listOf<WriteBuffer>(child), enclosing.committed)
        enclosing.discard()
        assertEquals(emptySet(), view.nodeIDs)
    }

    @Test
    fun `committed writes keep captured references after removal`() {
        for (kind in listOf("node", "edge", "metadata", "tag")) {
            val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
            val names = mutableMapOf<String, Int>()
            val parent = view.openBuffer(symbolicReferences(names))
            val target = view.addNode()
            val child = view.openBuffer()
            val source = view.addNode()
            val value = StrVal("link")
            names["link"] = target
            val clear: () -> Unit = when (kind) {
                "node" -> {
                    view.atomic { view.setNodeProperties(source, mapOf("ref" to value)) }
                    ({ view.atomic { view.setNodeProperties(source, mapOf("ref" to null)) } })
                }
                "edge" -> {
                    val edge = view.addEdge(source, source, "edge", mapOf("ref" to value))
                    ({ view.atomic { view.setEdgeProperties(edge, mapOf("ref" to null)) } })
                }
                "metadata" -> {
                    view.setMeta("meta_ref", value)
                    ({ view.setMeta("meta_ref", null) })
                }
                else -> {
                    val edge = view.addEdge(source, source, "link")
                    ({ view.atomic { view.deleteEdge(edge) } })
                }
            }
            child.commit()
            clear()
            view.atomic { view.deleteNode(target) }
            view.flushPendingReferences()
            names.clear()
            parent.hold()
            assertEquals(listOf(target), child.segments.flatMap { it.payloadReferences() }, kind)
        }
    }

    @Test
    fun `should publish the last parent write with the first before-image`() {
        createGraphStorage().use { base ->
            val changes = mutableListOf<PropertyChange>()
            val laws =
                object : GraphMergeLaws {
                    override fun nodePropertyLaw(name: String): PropertyMergeLaw =
                        PropertyMergeLaw { stored, writes ->
                            changes += writes
                            PropertyMergeLaw.EQUAL_OR_FAIL.merge(stored, writes)
                        }
                }
            val view = InterpretationStorage(base) { WriteMerge(laws) }
            val node = base.addNode(mapOf("p" to IntVal(0)))
            val parent = view.openBuffer(ReferenceEnumerationFixture())
            view.atomic { view.setNodeProperties(node, mapOf("p" to IntVal(1))) }
            assertEquals(IntVal(1), view.getNodeProperty(node, "p"))
            val child = view.openBuffer()
            view.atomic { view.setNodeProperties(node, mapOf("p" to IntVal(2))) }
            assertEquals(IntVal(2), view.getNodeProperty(node, "p"))
            child.commit()
            view.atomic { view.setNodeProperties(node, mapOf("p" to IntVal(3))) }
            assertEquals(IntVal(3), view.getNodeProperty(node, "p"))
            parent.hold()
            assertEquals(IntVal(0), view.getNodeProperty(node, "p"))

            val notices = mutableListOf<RevertNotice>()
            view.addRevertListener { notices += it }
            view.publish(listOf(parent))

            assertEquals(listOf(WriterChange<IValue?>(IntVal(0), IntVal(3))), changes)
            assertEquals(IntVal(3), base.getNodeProperty(node, "p"))
            assertEquals(WriteBuffer.State.COMMITTED, parent.state)
            assertEquals(1, notices.size)
        }
    }

    @Test
    fun `should release a middle child and publish surviving IDs`() {
        createGraphStorage().use { base ->
            val view = InterpretationStorage(base, ::graphWriteMerge)
            val parent = view.openBuffer(ReferenceEnumerationFixture())
            val first = view.addNode(mapOf("p" to IntVal(1)))
            val middle = view.openBuffer()
            val removed = view.addNode(mapOf("p" to IntVal(2)))
            middle.commit()
            val last = view.openBuffer()
            val survivor = view.addNode(mapOf("p" to IntVal(3)))
            last.commit()
            parent.hold()

            val notices = mutableListOf<RevertNotice>()
            view.addRevertListener { notices += it }
            assertEquals(listOf(middle), view.retire(listOf(middle), emptySet()))
            assertEquals(setOf(removed), notices.single().removed.nodes)
            assertEquals(setOf(first, survivor), view.nodeIDs)
            assertEquals(WriteBuffer.State.COMMITTED, last.state)
            assertEquals(WriteBuffer.State.HELD, parent.state)

            view.publish(listOf(parent))
            assertEquals(setOf(first, survivor), view.nodeIDs)
            assertEquals(setOf(IntVal(1), IntVal(3)), base.nodeIDs.map { base.getNodeProperty(it, "p") }.toSet())
        }
    }

    @Test
    fun `should retain the creation edge and its endpoint`() {
        createGraphStorage().use { base ->
            val view = InterpretationStorage(base, ::graphWriteMerge)
            val buffer = view.openBuffer(ReferenceEnumerationFixture())
            val root = view.addNode()
            val endpoint = view.addNode()
            view.addNode()
            val creation = view.addEdge(root, endpoint, ReferenceEnumerationFixture.FIXED)
            val semantic = view.addEdge(root, endpoint, ReferenceEnumerationFixture.SEMANTIC)
            buffer.hold()

            assertTrue(view.retire(listOf(buffer), setOf(root)).isEmpty())
            assertEquals(setOf(root, endpoint), view.nodeIDs)
            assertTrue(view.supplied.containsEdge(creation).value)
            assertFalse(view.supplied.containsEdge(semantic).value)

            view.publish(listOf(buffer))
            assertEquals(setOf(root, endpoint), view.nodeIDs)
            assertEquals(setOf(creation), view.getEdges(root, endpoint))
        }
    }

    @Test
    fun `should enumerate equal content through its last writer`() {
        createGraphStorage().use { base ->
            val view = InterpretationStorage(base, ::graphWriteMerge)
            var firstReference = 0
            val parent = view.openBuffer(propertyReference { firstReference })
            val root = view.addNode()
            firstReference = view.addNode()
            val lastReference = view.addNode()
            val token = StrVal("token")
            view.atomic { view.setNodeProperties(root, mapOf("p" to token)) }
            val child = view.openBuffer(propertyReference { lastReference })
            view.atomic { view.setNodeProperties(root, mapOf("p" to token)) }
            child.commit()
            parent.hold()

            view.retire(listOf(parent), setOf(root))
            assertEquals(setOf(root, lastReference), view.nodeIDs)
            assertEquals(token, view.getNodeProperty(root, "p"))

            view.publish(listOf(parent))
            assertEquals(setOf(root, lastReference), view.nodeIDs)
            assertEquals(token, view.getNodeProperty(root, "p"))
            assertEquals(WriteBuffer.State.COMMITTED, parent.state)
        }
    }

    @Test
    fun `should coalesce added edges into the first or stored edge`() {
        for (stored in listOf(false, true)) {
            createGraphStorage().use { base ->
                val view = InterpretationStorage(base, ::graphWriteMerge)
                val source = base.addNode()
                val target = base.addNode()
                val existing = if (stored) base.addEdge(source, target, "edge") else null
                val first = view.openBuffer(ReferenceEnumerationFixture())
                val firstEdge = view.addEdge(source, target, "edge", mapOf("p" to IntVal(1)))
                first.hold()
                val second = view.openBuffer(ReferenceEnumerationFixture())
                val secondEdge = view.addEdge(source, target, "edge", mapOf("q" to IntVal(2)))
                second.hold()
                val survivor = existing ?: firstEdge
                val removed = if (existing == null) setOf(secondEdge) else setOf(firstEdge, secondEdge)
                val notices = mutableListOf<RevertNotice>()
                val visibleAtNotice = mutableListOf<Set<Int>>()
                view.addRevertListener { notice ->
                    notices += notice
                    visibleAtNotice += view.getEdges(source, target, "edge")
                }

                view.publish(listOf(first, second))

                assertEquals(removed, notices.single().removed.edges)
                assertEquals(setOf(survivor), visibleAtNotice.single())
                assertTrue(removed.none(view::containsEdge))
                assertEquals(mapOf("p" to IntVal(1), "q" to IntVal(2)), view.getEdgeProperties(survivor))
                assertEquals(view.getEdgeProperties(survivor), base.getEdgeProperties(base.edgeIDs.single()))
            }
        }
    }

    @Test
    fun `should refuse a group until the referenced allocation joins it`() {
        createGraphStorage().use { base ->
            val view = InterpretationStorage(base, ::graphWriteMerge)
            val notices = mutableListOf<RevertNotice>()
            view.addRevertListener { notices += it }
            val codec = ReferenceEnumerationFixture()
            val valid = view.openBuffer(codec)
            val node = view.addNode()
            view.setMeta("m", StrVal("metadata"))
            valid.hold()
            val excluded = view.openBuffer(codec)
            val reference = view.addNode()
            excluded.hold()
            val writer = view.openBuffer(codec)
            val written = view.addNode(mapOf(ReferenceEnumerationFixture.REFERENCE to IntVal(reference.toLong())))
            writer.hold()
            val all = listOf(valid, writer, excluded)

            val probe = StorageProbe(view, base, notices)
            probe.assertRefused("The referenced allocation is outside the group", Refusal(buffers = all)) {
                view.publish(listOf(valid, writer))
            }
            val beforeRetry = notices.size

            view.publish(all)
            assertTrue(all.all { it.state == WriteBuffer.State.COMMITTED })
            assertEquals(setOf(node, written, reference), view.nodeIDs)
            assertEquals(3, base.nodeIDs.size)
            assertEquals(StrVal("metadata"), base.getMeta("m"))
            assertEquals(beforeRetry + 1, notices.size)
        }
    }

    @Test
    fun `should report the supplier of a removal from an empty pair`() {
        createGraphStorage().use { base ->
            val view = InterpretationStorage(base, ::graphWriteMerge)
            val source = base.addNode()
            val target = base.addNode()
            val unrelatedSource = base.addNode()
            val unrelatedTarget = base.addNode()
            val edge = base.addEdge(source, target, "edge")
            val writer = view.openBuffer()
            view.atomic { view.deleteEdge(edge) }

            assertEquals(Supplied(emptySet<Int>(), setOf(writer)), view.supplied.edgesBetween(source, target))
            assertEquals(
                Supplied(emptySet<Int>(), emptySet()),
                view.supplied.edgesBetween(unrelatedSource, unrelatedTarget),
            )
            writer.discard()
        }
    }

    @Test
    fun `should publish captured content into the physical layer`() {
        StorageAccess(LayeredStorageImpl(StorageSchema(listOf(nodeOwnersKey)))).use { base ->
            val view = InterpretationStorage(base, ::graphWriteMerge)
            val buffer = view.openBuffer(ReferenceEnumerationFixture())
            val node = view.addNode()
            val owners = SetVal(setOf(StrVal("owner")))
            val edge = view.addEdge(node, node, "edge", mapOf(nodeOwnersKey.name to owners))
            buffer.hold()
            val roots = view.retirementRoots(listOf(buffer), setOf(node), setOf(edge))
            assertTrue(view.retire(listOf(buffer), roots).isEmpty())

            view.publish(listOf(buffer))
            val stored = base.edgeIDs.single()
            assertEquals(owners, base.getEdgeProperty(stored, nodeOwnersKey.name, StorageLayer.ACTIVE))
            assertEquals(owners, view.getEdgeProperty(edge, nodeOwnersKey.name))
            val captured = checkNotNull(base.registered.getEdgeContent(stored, nodeOwnersKey.name))
            assertEquals(owners, captured.snapshot())
        }
    }

    private fun symbolicReferences(names: Map<String, Int>): ReferenceEnumeration =
        object : ReferenceEnumeration by ReferenceEnumerationFixture() {
            override fun inContent(name: String, value: PropertyValue) = inProperty(name, value.snapshot())

            override fun inProperty(name: String, value: IValue) = listOfNotNull(names[(value as StrVal).core])

            override fun inMeta(name: String, value: IValue) = inProperty(name, value)

            override fun inTag(tag: String) = listOfNotNull(names[tag])
        }

    private fun propertyReference(node: () -> Int): ReferenceEnumeration =
        object : ReferenceEnumeration by ReferenceEnumerationFixture() {
            override fun inContent(
                name: String,
                value: PropertyValue,
            ): Collection<Int> = inProperty(name, value.snapshot())

            override fun inProperty(
                name: String,
                value: IValue,
            ): Collection<Int> = if (name == "p") listOf(node()) else emptyList()
        }
}
