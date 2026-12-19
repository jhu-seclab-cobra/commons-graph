package edu.jhu.cobra.commons.graph.poset

import java.util.TreeSet
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame

/**
 * Unit tests for [LabelHistory], [LabelOwnEntry], [LabelCollapseLog], and [LabelOriginReads].
 *
 * - `no collapse keeps visible equal to own labels without traversing parents` -- unlinked fast path
 * - `one collapse adds parent to visible while stored stays own` -- single link implication
 * - `chain of two collapses reaches grandparent` -- transitive collapse chain
 * - `two collapses with two links reach both parent counts` -- repeated collapses at distinct counts
 * - `cut label stops reaching parent and stays in stored` -- cut blocks link traversal
 * - `write updates latest count while keeping first count` -- own-write count progression
 * - `write at a cut label throws IllegalArgumentException` -- cut write guard
 * - `remove cuts child label whose collapse implied removed label` -- removal cutting a child
 * - `remove promotes parent to own at lowest reached count keeping labels above` -- parent promotion
 * - `remove returning no remaining own labels returns null` -- empty history removal
 * - `remove of invisible label throws IllegalArgumentException` -- invisible removal guard
 * - `heal adds missing parent and returns same instance when unchanged` -- heal and no-op identity
 * - `originChains and visibleOrigins follow counted collapse chains` -- origin traversal with counts
 * - `frontLabels and frontWriters report only uncut labels at current count` -- front queries
 */
internal class LabelHistoryTest {
    private val root = Label("root")
    private val b1 = Label("b1")
    private val b2 = Label("b2")

    @Test
    fun `no collapse keeps visible equal to own labels without traversing parents`() {
        var parentCalls = 0
        val log =
            object : LabelCollapseLog {
                override fun parent(label: Label): Label? {
                    parentCalls++
                    return root
                }

                override fun count(label: Label): Int = 0

                override fun link(
                    label: Label,
                    k: Int,
                ): Int? = null
            }
        val history = LabelHistory<TestOrigin>().write(log, b1)

        assertEquals(setOf(b1), history.visible(log))
        assertEquals(0, parentCalls)
    }

    @Test
    fun `one collapse adds parent to visible while stored stays own`() {
        val log = MemoryCollapseLog(mapOf(b1 to root))
        val history = LabelHistory<TestOrigin>().write(log, b1)
        log.append(b1)

        assertEquals(setOf(b1), history.stored)
        assertEquals(setOf(b1, root), history.visible(log))
    }

    @Test
    fun `chain of two collapses reaches grandparent`() {
        val log = MemoryCollapseLog(mapOf(b1 to root, b2 to b1))
        val history = LabelHistory<TestOrigin>().write(log, b2)
        log.append(b2)
        log.append(b1)

        assertEquals(setOf(b2, b1, root), history.visible(log))
        assertEquals(
            mapOf(b2 to TreeSet(listOf(0)), b1 to TreeSet(listOf(0)), root to TreeSet(listOf(0))),
            history.reach(log),
        )
    }

    @Test
    fun `two collapses with two links reach both parent counts`() {
        val log = MemoryCollapseLog(mapOf(b1 to root, b2 to b1))
        var history = LabelHistory<TestOrigin>().write(log, b2)
        log.append(b2)
        log.append(b1)
        history = history.write(log, b2)
        log.append(b2)

        assertEquals(
            mapOf(
                b2 to TreeSet(listOf(0, 1)),
                b1 to TreeSet(listOf(0, 1)),
                root to TreeSet(listOf(0)),
            ),
            history.reach(log),
        )
    }

    @Test
    fun `cut label stops reaching parent and stays in stored`() {
        val log = MemoryCollapseLog(mapOf(b1 to root))
        val history = LabelHistory<TestOrigin>(own = mapOf(b1 to LabelOwnEntry(0, 0)), cuts = setOf(b1))
        log.append(b1)

        assertEquals(setOf(b1), history.stored)
        assertEquals(setOf(b1), history.visible(log))
    }

    @Test
    fun `write updates latest count while keeping first count`() {
        val log = MemoryCollapseLog(mapOf(b1 to root))
        val first = LabelHistory<TestOrigin>().write(log, b1)
        log.append(b1)
        val second = first.write(log, b1)

        assertEquals(LabelOwnEntry(0, 1), second.own[b1])
        assertEquals(LabelOwnEntry(0, 0), first.own[b1])
    }

    @Test
    fun `write at a cut label throws IllegalArgumentException`() {
        val log = MemoryCollapseLog(mapOf(b1 to root))
        val history = LabelHistory<TestOrigin>(own = mapOf(b1 to LabelOwnEntry(0, 0)), cuts = setOf(b1))

        assertFailsWith<IllegalArgumentException> { history.write(log, b1) }
    }

    @Test
    fun `remove cuts child label whose collapse implied removed label`() {
        val log = MemoryCollapseLog(mapOf(b1 to root))
        val history = LabelHistory<TestOrigin>().write(log, b1)
        log.append(b1)

        val after = checkNotNull(history.remove(log, root))

        assertEquals(setOf(b1), after.cuts)
        assertEquals(setOf(b1), after.visible(log))
    }

    @Test
    fun `remove promotes parent to own at lowest reached count keeping labels above`() {
        val log = MemoryCollapseLog(mapOf(b1 to root, b2 to b1))
        var history = LabelHistory<TestOrigin>().write(log, b2)
        log.append(b2)
        log.append(b1)
        history = history.write(log, b2)
        log.append(b2)
        log.append(b1)

        val after = checkNotNull(history.remove(log, b1))

        assertEquals(setOf(b2), after.cuts)
        assertEquals(LabelOwnEntry(0, null), after.own[root])
        assertEquals(setOf(b2, root), after.visible(log))
    }

    @Test
    fun `remove returning no remaining own labels returns null`() {
        val log = MemoryCollapseLog(mapOf(b1 to root))
        val history = LabelHistory<TestOrigin>().write(log, b1)

        assertNull(history.remove(log, b1))
    }

    @Test
    fun `remove of invisible label throws IllegalArgumentException`() {
        val log = MemoryCollapseLog(mapOf(b1 to root))
        val history = LabelHistory<TestOrigin>().write(log, b1)

        assertFailsWith<IllegalArgumentException> { history.remove(log, root) }
    }

    @Test
    fun `heal adds missing parent and returns same instance when unchanged`() {
        val log = MemoryCollapseLog(mapOf(b1 to root))
        val cut = LabelHistory<TestOrigin>(own = mapOf(b1 to LabelOwnEntry(0, 0)), cuts = setOf(b1))

        val healed = cut.heal(log, b1)

        assertEquals(LabelOwnEntry(0, 0), healed.own[root])
        assertEquals(setOf(b1, root), healed.visible(log))
        assertSame(healed, healed.heal(log, b1))
        assertSame(healed, healed.heal(log, root))
        assertSame(healed, healed.heal(log, b2))
    }

    @Test
    fun `originChains and visibleOrigins follow counted collapse chains`() {
        val log = MemoryCollapseLog(mapOf(b1 to root, b2 to b1))
        val o0 = TestOrigin(b2, "w0")
        log.append(b2)
        val o1 = TestOrigin(b2, "w1")
        log.append(b1)
        val history =
            LabelHistory(
                own = mapOf(b2 to LabelOwnEntry(0, 1)),
                origins = mapOf(o0 to 0, o1 to 1),
            )

        assertEquals(
            listOf(
                o0 to (b2 to 0),
                o0 to (b1 to 0),
                o0 to (root to 0),
                o1 to (b2 to 1),
            ),
            history.originChains(log, TestOriginReads),
        )
        assertEquals(
            setOf(TestOrigin(b2, "w0"), TestOrigin(b1, "w0"), TestOrigin(root, "w0"), TestOrigin(b2, "w1")),
            history.visibleOrigins(log, TestOriginReads),
        )
    }

    @Test
    fun `frontLabels and frontWriters report only uncut labels at current count`() {
        val log = MemoryCollapseLog(mapOf(b1 to root, b2 to b1))
        val o0 = TestOrigin(b2, "w0")
        val o1 = TestOrigin(b1, "w1")
        log.append(b2)
        val history =
            LabelHistory(
                own = mapOf(b2 to LabelOwnEntry(0, 1), b1 to LabelOwnEntry(0, 0)),
                cuts = setOf(b1),
                origins = mapOf(o0 to 1, o1 to 0),
            )

        assertEquals(setOf(b2), history.frontLabels(log))
        assertEquals(mapOf(b2 to mutableSetOf("w0")), history.frontWriters(log, TestOriginReads))
    }

    private data class TestOrigin(
        val label: Label,
        val writer: String,
    )

    private object TestOriginReads : LabelOriginReads<TestOrigin, String> {
        override fun labelOf(origin: TestOrigin): Label = origin.label

        override fun writerOf(origin: TestOrigin): String = origin.writer

        override fun atLabel(
            origin: TestOrigin,
            label: Label,
        ): TestOrigin = TestOrigin(label, origin.writer)
    }

    private class MemoryCollapseLog(
        private val parents: Map<Label, Label>,
    ) : LabelCollapseLog {
        private val links = HashMap<Label, MutableList<Int>>()

        override fun parent(label: Label): Label? = parents[label]

        override fun count(label: Label): Int = links[label]?.size ?: 0

        override fun link(
            label: Label,
            k: Int,
        ): Int? = links[label]?.getOrNull(k)

        fun append(label: Label) {
            val parent = checkNotNull(parents[label])
            links.getOrPut(label) { ArrayList() } += count(parent)
        }
    }
}
