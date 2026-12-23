/*
 * Registered payload transport through the existing interpretation owner.
 * - `read admitted graph properties from the selected buffer` checks point, row and supplied reads after discard.
 * - should preserve chronological captured values through nested buffers: no payload encode on typed reads.
 * - should retain suppliers and typed references when a buffer is held: original owner and plain projection retained.
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

internal class TypedContentViewTest {
    @Test
    fun `read admitted graph properties from the selected buffer`() {
        val codec = ViewTextCodec()
        val key = PropertyKey("payload", String::class, codec)
        StorageAccess(LayeredStorageImpl(StorageSchema(listOf(key)))).use { base ->
            val view = InterpretationStorage(base, ::graphWriteMerge)
            val node = view.addNode(mapOf(key.name to StrVal("base")))
            val edge = view.addEdge(node, node, "loop", mapOf(key.name to StrVal("base")))
            val original = base.getNodeProperty(node, key.name)
            val buffer = view.openBuffer()
            view.atomic { view.setNodeProperties(node, mapOf(key.name to StrVal("node"))) }
            view.atomic { view.setEdgeProperties(edge, mapOf(key.name to StrVal("edge"))) }
            val before = codec.encodes
            assertEquals(StrVal("node"), view.getNodeProperty(node, key.name))
            assertEquals(StrVal("edge"), view.getEdgeProperty(edge, key.name))
            assertTrue(view.hasNodeProperty(node, key.name))
            assertTrue(view.hasEdgeProperty(edge, key.name))
            assertSame(
                view.getNodeProperties(node)[key.name],
                view.supplied
                    .nodeContents(node)
                    .value[key.name]
                    ?.snapshot(),
            )
            assertSame(
                view.getEdgeProperties(edge)[key.name],
                view.supplied
                    .edgeContents(edge)
                    .value[key.name]
                    ?.snapshot(),
            )
            buffer.discard()
            assertSame(original, view.getNodeProperty(node, key.name))
            assertEquals(before, codec.encodes)
        }
    }

    @Test
    fun `should preserve chronological captured values through nested buffers`() {
        val codec = ViewTextCodec()
        val key = PropertyKey("payload", String::class, codec)
        StorageAccess(LayeredStorageImpl(StorageSchema(listOf(key)))).use { base ->
            val view = InterpretationStorage(base, ::graphWriteMerge)
            val content = view.registered
            val node = view.addNode()
            val admitted = PropertyValue.capture(key, "base")
            view.atomic { content.setNodeContents(node, mapOf(key.name to admitted)) }
            val parent = view.openBuffer()
            view.atomic {
                content.setNodeContents(
                    node,
                    mapOf(
                        key.name to
                            PropertyValue.capture(
                                key,
                                "one",
                            ),
                    ),
                )
            }
            val child = view.openBuffer()
            view.atomic {
                content.setNodeContents(
                    node,
                    mapOf(
                        key.name to
                            PropertyValue.capture(
                                key,
                                "two",
                            ),
                    ),
                )
            }
            child.commit()
            view.atomic {
                content.setNodeContents(
                    node,
                    mapOf(
                        key.name to
                            PropertyValue.capture(
                                key,
                                "three",
                            ),
                    ),
                )
            }
            assertEquals("three", content.getNodeContent(node, key.name)?.get(key))
            assertEquals(0, codec.encodes)
            parent.discard()
            assertSame(admitted, content.getNodeContent(node, key.name))
            assertEquals(0, codec.encodes)
        }
    }

    @Test
    fun `should retain suppliers and typed references when a buffer is held`() {
        val codec = ViewTextCodec()
        val key = PropertyKey("payload", String::class, codec)
        StorageAccess(LayeredStorageImpl(StorageSchema(listOf(key)))).use { base ->
            val view = InterpretationStorage(base, ::graphWriteMerge)
            val content = view.registered
            val node = view.addNode()
            var typedReferences = 0
            val references =
                object : ReferenceEnumeration {
                    override fun inProperty(
                        name: String,
                        value: IValue,
                    ): Collection<Int> = error("Typed value encoded")

                    override fun inContent(
                        name: String,
                        value: PropertyValue,
                    ): Collection<Int> {
                        assertEquals("held", value.get(key))
                        typedReferences++
                        return listOf(node)
                    }

                    override fun inMeta(
                        name: String,
                        value: IValue,
                    ): Collection<Int> = emptyList()

                    override fun inTag(tag: String): Collection<Int> = emptyList()

                    override fun isRequiredContent(
                        record: ContentRecord,
                        retained: Set<Int>,
                    ): Boolean = false
                }
            val held = view.openBuffer(references)
            val added = view.addNode()
            val value = PropertyValue.capture(key, "held")
            view.atomic { content.setNodeContents(added, mapOf(key.name to value)) }
            held.hold()
            val supplied = view.supplied.nodeContents(added)
            assertSame(value, supplied.value[key.name])
            assertEquals(setOf(held), supplied.suppliers)
            assertSame(value, content.getNodeContent(added, key.name))
            view.publish(listOf(held))
            assertTrue(typedReferences > 0)
            assertEquals(0, codec.encodes)
        }
    }
}

private class ViewTextCodec : PropertyCodec<String> {
    var encodes = 0
    override fun capture(value: String): String = value
    override fun decode(value: IValue): String { require(value is StrVal); return value.core }
    override fun encode(value: String): IValue { encodes++; return StrVal(value) }
}
