package edu.jhu.cobra.commons.graph.poset

import edu.jhu.cobra.commons.value.CountedHistory

// Design: docs/design-collapse-views.md#public-class-collapseviewsr-k-i--any-o-w

/**
 * Label and origin views for one run below [root] in [log]. One caller serializes the run and preserves
 * its appended links. Records [R] have stable keys [K] from [idOf] and immutable histories from [entriesOf].
 * [indexOf] returns an index [I] whose [undone] counter advances on rollback. [storedOrigins] reads its
 * recorded counts. [visibleOrigins] and [frontWriters] project a counted history using the caller's origin
 * reads. [writersAt] and [contains] query the index without replay. [origin] pairs a label and writer [W]
 * into an origin [O]. [appendLink] updates the log for the label, parent and run root.
 */
@Suppress("LongParameterList")
public class CollapseViews<R, K, I : Any, O, W>(
    private val log: LabelCollapseLog,
    private val root: Label,
    private val idOf: (R) -> K,
    private val entriesOf: (R) -> LabelHistory<O>,
    private val indexOf: (R) -> I,
    private val undone: (I) -> Long,
    private val storedOrigins: (R) -> Map<O, Int>,
    private val visibleOrigins: (LabelHistory<O>, LabelCollapseLog) -> Set<O>,
    private val frontWriters: (LabelHistory<O>, LabelCollapseLog) -> MutableMap<Label, MutableSet<W>>,
    private val writersAt: (I, Label, Int) -> Set<W>,
    private val contains: (I, Label, W) -> Boolean,
    private val origin: (Label, W) -> O,
    private val appendLink: (Label, Label, Label) -> Unit,
) {
    private val arrived = HashMap<Label, MutableSet<R>>()
    private val arrivalsInRun = HashMap<Label, Int>()
    private val labelViews = HashMap<K, LabelView<O>>()
    private val originViews = HashMap<K, OriginView<I, O, W>>()

    /** Adds records arriving at [label] to [records] in discovery order and consumes and returns the link count. */
    public fun takeArrivals(label: Label, records: MutableSet<R>): Int {
        arrived.remove(label)?.let(records::addAll)
        return arrivalsInRun.remove(label) ?: 0
    }

    /**
     * Moves [records] at the current [count] of [label] into [parent] in iteration order, adding each record
     * gaining a visible label or origin to [changed]. Appends the link before retaining non-root arrivals.
     * Log and callback failures propagate.
     */
    public fun append(
        label: Label,
        parent: Label,
        count: Int,
        records: Set<R>,
        changed: MutableList<R>,
    ): Unit {
        val moved = records.filter { record -> move(record, label, count, parent, changed) }
        appendLink(label, parent, root)
        if (parent != root) {
            arrived.getOrPut(parent) { LinkedHashSet() } += moved
            arrivalsInRun.merge(parent, 1, Int::plus)
        }
    }

    /** On first use of [label], calls [publish] with old and healed entries only if a cut on [record] needs repair. */
    public fun heal(record: R, label: Label, publish: (LabelHistory<O>, LabelHistory<O>) -> Unit): Unit {
        val entries = entriesOf(record)
        if (label !in entries.cuts) return
        val healed = entries.heal(log, label)
        if (healed != entries) publish(entries, healed)
    }

    private fun move(record: R, label: Label, count: Int, parent: Label, changed: MutableList<R>): Boolean {
        val id = idOf(record)
        val labels = labelViewOf(id, entriesOf(record))
        val index = indexOf(record)
        val view = originViewOf(id, record, labels.entries, index)
        val labelMoves = labels.front.remove(label)
        val writers = view.writers.remove(label).orEmpty() + writersAt(index, label, count)
        if (!labelMoves && writers.isEmpty()) return false
        var gained = false
        if (labelMoves) {
            labels.front += parent
            gained = labels.visible.add(parent)
        }
        if (writers.isNotEmpty()) {
            view.writers.getOrPut(parent) { HashSet() } += writers
            for (writer in writers) {
                if (!contains(index, parent, writer) && view.implied.add(origin(parent, writer))) gained = true
            }
        }
        if (gained) changed += record
        return true
    }

    private fun labelViewOf(id: K, entries: LabelHistory<O>): LabelView<O> {
        val saved = labelViews[id]
        if (saved != null && saved.entries == entries) return saved
        return LabelView(entries, entries.visible(log).toHashSet(), entries.frontLabels(log))
            .also { labelViews[id] = it }
    }

    private fun originViewOf(id: K, record: R, entries: LabelHistory<O>, index: I): OriginView<I, O, W> {
        val saved = originViews[id]
        val steps = undone(index)
        if (saved != null && saved.index === index && saved.undone == steps) return saved
        val stored = storedOrigins(record)
        val counted = entries.copy(origins = stored)
        val implied = visibleOrigins(counted, log).filterTo(HashSet()) { it !in stored.keys }
        return OriginView(index, steps, implied, frontWriters(counted, log))
            .also { originViews[id] = it }
    }

    private class LabelView<O>(
        val entries: LabelHistory<O>,
        val visible: MutableSet<Label>,
        val front: MutableSet<Label>,
    )

    private class OriginView<I, O, W>(
        val index: I,
        val undone: Long,
        val implied: MutableSet<O>,
        val writers: MutableMap<Label, MutableSet<W>>,
    )
}

/**
 * Returns [stored] by identity until a label in [labels] has collapsed. Otherwise reads [entries] once,
 * projects [visibleOrigins] from the stored counts and calls [build] with each visible origin at count zero.
 * Log, projection and builder failures propagate.
 */
public inline fun <O> LabelCollapseLog.resolveVisibleOrigins(
    stored: CountedHistory<O>,
    labels: () -> Set<Label>,
    entries: () -> LabelHistory<O>,
    visibleOrigins: (LabelHistory<O>, LabelCollapseLog) -> Set<O>,
    build: (Map<O, Int>) -> CountedHistory<O>,
): CountedHistory<O> {
    if (labels().none { count(it) > 0 }) return stored
    val counted = entries().copy(origins = stored.counted())
    return build(visibleOrigins(counted, this).associateWith { 0 })
}
