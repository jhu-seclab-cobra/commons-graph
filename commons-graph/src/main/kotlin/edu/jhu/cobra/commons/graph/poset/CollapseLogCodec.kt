package edu.jhu.cobra.commons.graph.poset

import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.ListVal
import edu.jhu.cobra.commons.value.StoredTrees
import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.intVal

// Design: docs/design-label-records.md#collapselogcodecheader-link-arrival-diagnostic

/**
 * The stored form of the history a [LabelCollapseLog] holds, as metadata records. Per label `x`:
 * - `<header>x`: `[count, arrivals, parent]`, the collapses of `x`, the arrivals recorded at that count, and the
 *   collapse parent, which a label that has only arrivals lacks;
 * - `<link>k_x`: the count of the parent at collapse `k` of `x`;
 * - `<arrival>c_i_x`: `[child, j]`, the `i`-th collapse of a child label that linked its count `j` to count `c` of `x`.
 *
 * @param header The start of the key of a header.
 * @param link The start of the key of a link.
 * @param arrival The start of the key of an arrival.
 * @param diagnostic The key that names the record in the error text of a malformed value.
 */
public open class CollapseLogCodec(
    private val header: String,
    private val link: String,
    private val arrival: String,
    diagnostic: String,
) {
    private val records = StoredTrees(diagnostic)

    /** The header record of one label: its collapse [count], the [arrivals] at that count and its [parent]. */
    public class Header(
        public val count: Int,
        public val arrivals: Int,
        public val parent: Label?,
    ) {
        /** The list form of this header; it holds the parent only when there is one. */
        public fun value(): ListVal = ListVal(listOfNotNull(count.intVal, arrivals.intVal, parent?.let { StrVal(it.core) }))
    }

    /** The key of the header of [label]. */
    public fun headerKey(label: Label): String = header + label.core

    /** The key of the parent's count at collapse [k] of [label]. */
    public fun linkKey(
        label: Label,
        k: Int,
    ): String = "$link${k}_${label.core}"

    /** The key of the [i]-th arrival of a child at count [count] of [label]. */
    public fun arrivalKey(
        label: Label,
        count: Int,
        i: Int,
    ): String = "$arrival${count}_${i}_${label.core}"

    /**
     * The header in [value].
     *
     * @throws IllegalStateException if [value] is not a list of two or three parts of the right types.
     */
    public fun decodeHeader(value: IValue): Header {
        val fields = records.asList(value, "collapse header")
        check(fields.size == HEADER_PARTS || fields.size == HEADER_PARTS - 1) {
            records.malformed("collapse header holds ${fields.size} parts")
        }
        return Header(
            records.asInt(fields[0], "count"),
            records.asInt(fields[1], "arrivals"),
            fields.getOrNull(2)?.let { parent -> Label(records.text(parent, "parent")) },
        )
    }

    /**
     * The child and child count of the arrival in [value].
     *
     * @throws IllegalStateException if [value] is not a list of a string and a count.
     */
    public fun decodeArrival(value: IValue): Pair<Label, Int> {
        val (child, count) = records.asList(value, "arrival", size = 2)
        return Label(records.text(child, "child")) to records.asInt(count, "child count")
    }

    /**
     * The parent count in the link [value].
     *
     * @throws IllegalStateException if [value] is not a count.
     */
    public fun decodeLink(value: IValue): Int = records.asInt(value, "link")

    /**
     * The labels the metadata record [name] with [value] retains, checked as an ordinary read checks it; empty for a
     * record of another kind.
     *
     * @throws IllegalStateException if [value] is malformed for the kind [name] names.
     */
    public fun labelsOf(
        name: String,
        value: IValue,
    ): List<Label> =
        when {
            name.startsWith(header) -> {
                listOfNotNull(Label(name.removePrefix(header)), decodeHeader(value).parent)
            }

            name.startsWith(link) -> {
                decodeLink(value)
                listOf(Label(name.removePrefix(link).substringAfter('_')))
            }

            name.startsWith(arrival) -> {
                val holder = Label(name.removePrefix(arrival).substringAfter('_').substringAfter('_'))
                listOf(holder, decodeArrival(value).first)
            }

            else -> {
                emptyList()
            }
        }

    private companion object {
        // The parts of a header with a parent: count, arrivals and parent.
        const val HEADER_PARTS = 3
    }
}
