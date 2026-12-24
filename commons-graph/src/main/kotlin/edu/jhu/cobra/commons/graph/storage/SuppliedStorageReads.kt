package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.storage.IStorage.EdgeStructure
import edu.jhu.cobra.commons.value.IValue

// Design: docs/design-observed-images.md#design-overview

/** The supplied reads of [view]; each read reports its suppliers to [report] once, and [identity] reports one buffer. */
internal class SuppliedStorageReads(
    private val view: InterpretationStorage,
    private val report: (Set<WriteBuffer>) -> Unit,
) : ObservedReads {
    private val supplied = view.supplied

    override fun identity(id: Int) {
        view.nodeSupplier(id)?.let { report(setOf(it)) }
    }

    override fun nodeContents(id: Int): ContentMap = supplied.nodeContents(id).observed(report)

    override fun edgeContents(id: Int): ContentMap = supplied.edgeContents(id).observed(report)

    override fun edgeStructure(id: Int): EdgeStructure = supplied.edgeStructure(id).observed(report)

    override fun incoming(
        id: Int,
        groups: Set<String>?,
    ): Set<Int> = supplied.incomingEdges(id, groups).observed(report)

    override fun outgoing(
        id: Int,
        groups: Set<String>?,
    ): Set<Int> = supplied.outgoingEdges(id, groups).observed(report)

    override fun exactOutgoing(
        source: Int,
        kinds: Set<IValue>,
        key: IValue,
    ): Set<Int> = supplied.exactOutgoing(source, kinds, key).observed(report)
}
