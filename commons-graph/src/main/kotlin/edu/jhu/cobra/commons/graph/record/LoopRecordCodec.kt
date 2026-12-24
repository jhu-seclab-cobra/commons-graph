package edu.jhu.cobra.commons.graph.record

import edu.jhu.cobra.commons.graph.NodeID
import edu.jhu.cobra.commons.graph.poset.Label
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.ListVal
import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.strVal

// Design: docs/design-loop-record.md#looprecordcodecencoderecord-looprecordnodeid-listval

/**
 * The storage codec of a [LoopRecord]: translates it to a structured list of existing graph IDs and labels, and back.
 * The stored form is positional: a list of bindings, each `[binding ID, path ID, [entry value ID, ...],
 * [[source ID, label core, value ID], ...]]`. Decoding is the exact inverse of encoding.
 *
 * A stored list that has another shape fails [decode] with an [IllegalStateException]: a binding that is no list of
 * four elements, an arrival that is no list of three elements, an entry list or an arrival list that is no list, or an
 * ID or label core that is no text value.
 */
public object LoopRecordCodec {

    private const val BINDING_SIZE = 4
    private const val ARRIVAL_SIZE = 3

    /** Encodes [record] with its node IDs and the core of its labels. */
    public fun encode(record: LoopRecord<NodeID>): ListVal =
        ListVal(
            record.bindings.map { binding ->
                ListVal(
                    listOf(
                        binding.binding.strVal,
                        binding.path.strVal,
                        ListVal(binding.entryValues.map { it.strVal }),
                        ListVal(binding.backEdges.map(::encodeArrival)),
                    )
                )
            }
        )

    private fun encodeArrival(arrival: BackEdgeValue<NodeID>) =
        ListVal(listOf(arrival.source.strVal, arrival.label.core.strVal, arrival.value.strVal))

    /**
     * Decode identifiers and labels of [stored] without consulting a graph.
     *
     * @throws IllegalStateException when an element of [stored] does not have the stored form.
     */
    public fun decode(stored: ListVal): LoopRecord<NodeID> = LoopRecord(stored.core.map { binding ->
        val fields = binding.asList(BINDING_SIZE)
        LoopBinding(
            binding = fields[0].asText(),
            path = fields[1].asText(),
            entryValues = fields[2].asList().map { it.asText() },
            backEdges = fields.last().asList().map(::decodeArrival),
        )
    })

    private fun decodeArrival(arrival: IValue): BackEdgeValue<NodeID> {
        val (source, label, value) = arrival.asList(ARRIVAL_SIZE)
        return BackEdgeValue(source.asText(), Label(label.asText()), value.asText())
    }

    private fun IValue.asList(size: Int? = null): List<IValue> {
        check(this is ListVal && (size == null || core.size == size)) { "Malformed loop record element: $this" }
        return core
    }

    private fun IValue.asText(): String {
        check(this is StrVal) { "Malformed loop record text: $this" }
        return core
    }
}
