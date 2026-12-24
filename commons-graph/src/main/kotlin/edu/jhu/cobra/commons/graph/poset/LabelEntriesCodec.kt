package edu.jhu.cobra.commons.graph.poset

import edu.jhu.cobra.commons.graph.storage.ContentMap
import edu.jhu.cobra.commons.graph.storage.LABELS_KEY
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.ListVal
import edu.jhu.cobra.commons.value.StoredTrees
import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.intVal

// Design: docs/design-label-records.md#labelentriescodecoprefix-cut-diagnostic

/**
 * The stored form of a [LabelHistory] on one edge row. The `labels` property keeps the stored labels; one property per
 * stored label holds its own entry and its cut, and is absent for an own label first written at count 0 and never
 * written since at a higher count:
 * - `[first, latest]`: an own label;
 * - `[cut]`: a cut label the history does not own;
 * - `[cut, first, latest]`: an own label that is cut.
 *
 * The [LabelHistory.origins] of a history are not stored here: [decode] passes the map it is given into the history
 * unchanged, and [encode] and [changes] never read it.
 *
 * @param O The caller's origin type of the histories it decodes.
 * @param prefix The start of the name of a per-label property; the label's core follows it.
 * @param cut The marker that leads the list of a cut label.
 * @param diagnostic The key that names the record in the error text of a malformed entry.
 */
public open class LabelEntriesCodec<O>(
    private val prefix: String,
    cut: String,
    diagnostic: String,
) {
    private val cut = StrVal(cut)
    private val trees = StoredTrees(diagnostic)

    /** The name of the property that holds the entry of [label]. */
    public fun key(label: Label): String = prefix + label.core

    /** The label whose entry the property [name] holds; null for any other property. */
    public fun labelOf(name: String): Label? = if (name.startsWith(prefix)) Label(name.removePrefix(prefix)) else null

    /**
     * The history of a fact that stores [labels], reading each label's property through [property], with [origins]
     * as its origins.
     *
     * @throws IllegalStateException if a property holds a malformed entry.
     */
    public fun decode(
        labels: Set<Label>,
        property: (String) -> IValue?,
        origins: Map<O, Int> = emptyMap(),
    ): LabelHistory<O> {
        val own = LinkedHashMap<Label, LabelOwnEntry>()
        val cuts = LinkedHashSet<Label>()
        for (label in labels) {
            val value = property(key(label))
            if (value == null) {
                own[label] = LabelOwnEntry(0, 0)
                continue
            }
            val fields = trees.asList(value, "label entry")
            val counts = if (fields.firstOrNull() == cut) fields.drop(1).also { cuts += label } else fields
            when (counts.size) {
                0 -> check(label in cuts) { trees.malformed("empty entry of ${label.core}") }
                2 -> own[label] = LabelOwnEntry(trees.asInt(counts[0], "first"), trees.asInt(counts[1], "latest"))
                else -> error(trees.malformed("entry of ${label.core} holds ${fields.size} parts"))
            }
        }
        return LabelHistory(own, cuts, origins)
    }

    /**
     * The history of the row [row], reading only its `labels` property and the entries of the labels it lists.
     *
     * @throws IllegalStateException if an entry is malformed.
     */
    public fun decodeRow(row: ContentMap): LabelHistory<O> {
        val labels = row[LABELS_KEY]?.snapshot() as? ListVal
        val stored = labels?.core.orEmpty().mapTo(LinkedHashSet()) { Label((it as StrVal).core) }
        return decode(stored, { row[it]?.snapshot() })
    }

    /**
     * Whether the entry [value] of a stored label is that of an own label: absent, `[first, latest]` or a cut one.
     *
     * @throws IllegalStateException if [value] is not a list.
     */
    public fun owns(value: IValue?): Boolean {
        if (value == null) return true
        val fields = trees.asList(value, "label entry")
        return (if (fields.firstOrNull() == cut) fields.size - 1 else fields.size) == 2
    }

    /** The value of the property of [label] for [entries]; null when the property is absent. */
    public fun encode(
        label: Label,
        entries: LabelHistory<*>,
    ): IValue? {
        val own = entries.own[label]
        val isCut = label in entries.cuts
        val counts = own?.let { listOf(it.first.intVal, (it.latest ?: it.first).intVal) }
        return when {
            isCut -> ListVal(listOf(cut) + counts.orEmpty())
            own == null || (own.first == 0 && (own.latest ?: 0) == 0) -> null
            else -> ListVal(counts!!)
        }
    }

    /**
     * The property writes that turn a row read through [property] into [entries], for the labels the row stored
     * ([before]) and those [entries] store; a null value deletes the property. A [fresh] row writes every stored
     * label's value, so a value of another layer that the row would show through is replaced.
     */
    public fun changes(
        before: Set<Label>,
        entries: LabelHistory<*>,
        property: (String) -> IValue?,
        fresh: Boolean,
    ): Map<String, IValue?> =
        buildMap {
            for (label in before + entries.stored) {
                val value = if (label in entries.stored) encode(label, entries) else null
                if ((fresh && label in entries.stored) || property(key(label)) != value) put(key(label), value)
            }
        }
}
