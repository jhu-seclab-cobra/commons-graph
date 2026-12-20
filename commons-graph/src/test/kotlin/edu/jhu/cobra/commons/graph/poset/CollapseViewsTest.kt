/*
 * Collapse views and history reads.
 * - equal entries reuse the moved front: count one equality probe and no second label replay.
 * - undo and replacement each replay once: a stable index reuses its projection.
 * - a move reports only gains: a known parent still receives arrivals and writers are checked once.
 * - a new writer alone gains the parent: a known label can gain an implied origin.
 * - first use publishes a missing parent once: a second repair has nothing to publish.
 * - uncollapsed history stays stored: the first collapse triggers a single rebuild at zero.
 */
package edu.jhu.cobra.commons.graph.poset

import edu.jhu.cobra.commons.value.CountedHistory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.fail

internal class CollapseViewsTest {
    private val child = Label("child")
    private val parent = Label("parent")
    private val root = Label("root")
    private val log = Log()
    private var entries = LabelHistory<Origin>().write(log, child)
    private var index = Index(mapOf(Origin(child, "writer") to 0, Origin(parent, "writer") to 0))
    private var comparisons = 0
    private var replays = 0
    private var checks = 0
    private val changed = mutableListOf<String>()
    private val views = CollapseViews(
        log = log,
        root = root,
        idOf = { record: String -> record },
        entriesOf = { record ->
            if (record == "known") entries.write(log, parent) else entries.copy(own = Own(entries.own))
        },
        indexOf = { index },
        undone = Index::undone,
        storedOrigins = {
            replays++
            index.stored
        },
        visibleOrigins = { history, at -> history.visibleOrigins(at, Reads) },
        frontWriters = { history, at -> history.frontWriters(at, Reads) },
        writersAt = { current, label, count ->
            if (current.stored[Origin(label, "writer")] == count) setOf("writer") else emptySet()
        },
        contains = { current, label, writer ->
            checks++
            Origin(label, writer) in current.stored
        },
        origin = ::Origin,
        appendLink = log::append,
    )

    @Test
    fun `equal entries reuse the moved front`() {
        views.append(child, parent, count = 0, setOf("new"), changed)
        val reads = log.linksRead
        views.append(parent, root, count = 0, setOf("new"), changed)
        assertEquals(listOf("new", "new"), changed)
        assertEquals(1, comparisons)
        assertEquals(reads, log.linksRead)
        assertEquals(1, replays)
    }

    @Test
    fun `undo and replacement each replay once`() {
        val records = setOf("new")
        views.append(child, parent, count = 0, records, changed)
        index.undone++
        views.append(child, parent, count = 1, records, changed)
        views.append(child, parent, count = 2, records, changed)
        assertEquals(2, replays)
        index = Index()
        views.append(child, parent, count = 3, records, changed)
        assertEquals(3, replays)
    }

    @Test
    fun `a move reports only gains`() {
        views.append(child, parent, count = 0, linkedSetOf("new", "known"), changed)
        assertEquals(listOf("new"), changed)
        assertEquals(2, checks)
        val arrivals = linkedSetOf<String>()
        assertEquals(1, views.takeArrivals(parent, arrivals))
        assertEquals(listOf("new", "known"), arrivals.toList())
        assertEquals(0, views.takeArrivals(parent, arrivals))
        views.append(parent, root, count = 0, arrivals, changed)
        assertEquals(0, views.takeArrivals(root, arrivals))
    }

    @Test
    fun `a new writer alone gains the parent`() {
        index = Index(mapOf(Origin(child, "writer") to 0))
        entries = LabelHistory()
        val records = setOf("known")
        views.append(child, parent, count = 0, records, changed)
        assertEquals(listOf("known"), changed)
        assertEquals(1, checks)
        assertEquals(1, views.takeArrivals(parent, linkedSetOf()))
    }

    @Test
    fun `first use publishes a missing parent once`() {
        log.append(child, parent, root)
        entries = entries.copy(cuts = setOf(child))
        views.heal("new", child) { old, updated ->
            assertEquals(entries, old)
            entries = updated
        }
        assertEquals(LabelOwnEntry(0, 0), entries.own[parent])
        views.heal("new", child) { _, _ -> fail() }
    }

    @Test
    fun `uncollapsed history stays stored`() {
        val recorded = Origin(child, "writer")
        val stored = CountedHistory.from(mapOf(recorded to 0))
        var builds = 0
        var reads = 0
        fun visible() = log.resolveVisibleOrigins(
            stored,
            labels = { setOf(child) },
            entries = {
                reads++
                entries
            },
            visibleOrigins = { history, at -> history.visibleOrigins(at, Reads) },
            build = { counts ->
                builds++
                CountedHistory.from(counts)
            },
        )
        assertSame(stored, visible())
        assertEquals(0, reads)
        log.append(child, parent, root)
        assertEquals(mapOf(recorded to 0, Origin(parent, "writer") to 0), visible().counted())
        assertEquals(1, reads)
        assertEquals(1, builds)
    }

    private inner class Own(private val valuesByLabel: Map<Label, LabelOwnEntry>) :
        Map<Label, LabelOwnEntry> by valuesByLabel {
        override fun equals(other: Any?): Boolean {
            comparisons++
            return valuesByLabel == other
        }

        override fun hashCode(): Int = valuesByLabel.hashCode()
    }

    private class Index(val stored: Map<Origin, Int> = emptyMap()) {
        var undone = 0L
    }

    private data class Origin(val label: Label, val writer: String)

    private object Reads : LabelOriginReads<Origin, String> {
        override fun labelOf(origin: Origin): Label = origin.label

        override fun writerOf(origin: Origin): String = origin.writer

        override fun atLabel(origin: Origin, label: Label): Origin = origin.copy(label = label)
    }

    private class Log : LabelCollapseLog {
        private val parents = HashMap<Label, Label>()
        private val links = HashMap<Label, MutableList<Int>>()
        var linksRead = 0

        override fun parent(label: Label): Label? = parents[label]

        override fun count(label: Label): Int = links[label]?.size ?: 0

        override fun link(label: Label, k: Int): Int? {
            linksRead++
            return links[label]?.getOrNull(k)
        }

        fun append(label: Label, parent: Label, root: Label) {
            check(label != root)
            parents[label] = parent
            links.getOrPut(label) { ArrayList() } += count(parent)
        }
    }
}
