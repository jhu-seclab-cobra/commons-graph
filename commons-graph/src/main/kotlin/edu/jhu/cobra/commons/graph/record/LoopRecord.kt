package edu.jhu.cobra.commons.graph.record

import edu.jhu.cobra.commons.graph.poset.Label

// Design: docs/design-loop-record.md#looprecordout-nbindings-listloopbindingn

/**
 * The loop record of one loop entry: per binding of the entry's domain, the values on the entry edges and the value on
 * each back-edge arrival. [LoopRecordCodec] stores it as a positional list of identifiers and label cores.
 *
 * @param N A node identifier in the stored form or an acquired node in an active graph.
 * @property bindings one element per binding, in the order the producer wrote them
 */
public data class LoopRecord<out N>(val bindings: List<LoopBinding<N>>)

/**
 * The values of one binding on a loop entry.
 *
 * @property binding the node that names the binding
 * @property path the node that holds the binding's value at the loop entry
 * @property entryValues the binding's value on each arrival that contributes an entry value; order and repeated values
 *   are kept
 * @property backEdges the values the loop wrote on its back-edge arrivals, one per arrival, in arrival order
 */
public data class LoopBinding<out N>(
    val binding: N,
    val path: N,
    val entryValues: List<N>,
    val backEdges: List<BackEdgeValue<N>>,
)

/**
 * The value of a binding on one back-edge arrival.
 *
 * @property source the node the back edge leaves
 * @property label the label the arrival carries
 * @property value the binding's value on the arrival
 */
public data class BackEdgeValue<out N>(val source: N, val label: Label, val value: N)

/**
 * Change the node representation of this record: every [LoopBinding.binding], [LoopBinding.path], entry value, back-edge
 * source and back-edge value goes through [transform], in the order of the record. The order of the bindings, entry
 * values and back edges, the labels and repeated values are kept.
 */
public fun <N, R> LoopRecord<N>.mapNodes(transform: (N) -> R): LoopRecord<R> =
    LoopRecord(bindings.map { row ->
        LoopBinding(
            binding = transform(row.binding),
            path = transform(row.path),
            entryValues = row.entryValues.map(transform),
            backEdges = row.backEdges.map { edge ->
                BackEdgeValue(transform(edge.source), edge.label, transform(edge.value))
            },
        )
    })
