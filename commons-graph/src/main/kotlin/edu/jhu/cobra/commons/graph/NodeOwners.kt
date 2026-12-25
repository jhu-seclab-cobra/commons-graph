package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.AbcMultipleGraph.Companion.PROP_OWNERS
import edu.jhu.cobra.commons.graph.storage.IStorage
import edu.jhu.cobra.commons.graph.storage.PropertyCodec
import edu.jhu.cobra.commons.graph.storage.PropertyKey
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.SetVal
import edu.jhu.cobra.commons.value.StrVal
import java.util.Collections

// Design: docs/design-graph.md#abcmultiplegraph

/** The owner marks of one graph on storage node rows; a row with no mark belongs to no graph. */
internal class NodeOwners(
    private val storage: IStorage,
    graphId: String,
) {
    private val owner = StrVal(graphId)

    /** The owner set of a row only this graph has registered. */
    fun initial(): SetVal = SetVal(owner)

    /** Whether the row [storageId] names this graph in its owner set. */
    fun holds(storageId: Int): Boolean = owner in ownersOf(storageId)

    /** Adds this graph to the owner set of the row [storageId]; writes only when the graph is missing from it. */
    context(scope: GraphWrite<*>)
    fun mark(storageId: Int) {
        scope.checkWrite()
        val existing = ownersOf(storageId)
        if (owner in existing) return
        val updated = SetVal(existing.size + 1)
        updated.addAll(existing)
        updated.add(owner)
        storage.setNodeProperties(storageId, mapOf(PROP_OWNERS to updated))
    }

    private fun ownersOf(storageId: Int): SetVal = storage.getNodeProperty(storageId, PROP_OWNERS) as? SetVal ?: SetVal()

    companion object {
        /** The owner law: base owners plus every added one, never removing; a created empty set stays present. */
        val LAW: PropertyMergeLaw =
            memberMergeLaw(
                options =
                    MemberMergeOptions(
                        applyRemovals = false,
                        failOnCreateAndDelete = false,
                        deleteDropsEmptyKey = false,
                        createdEmptyKeyStays = true,
                    ),
                read = ::ownersIn,
                write = { SetVal(it) },
            )

        private fun ownersIn(value: IValue): Set<IValue> =
            (value as? SetVal)?.core ?: throw IllegalArgumentException("owners property is not a set: $value")
    }
}

/** Schema key for the set of Graph IDs registered on a node row. */
public val nodeOwnersKey: PropertyKey<OwnerNames> = PropertyKey(PROP_OWNERS, OwnerNames::class, OwnerCodec)

/** Immutable owner names. [names] retains the encounter order of the captured set. */
public class OwnerNames private constructor(public val names: Set<String>) {
    override fun equals(other: Any?): Boolean = other is OwnerNames && names == other.names

    override fun hashCode(): Int = names.hashCode()

    public companion object {
        /** Copies [names] so later changes cannot alter this value. */
        public fun capture(names: Set<String>): OwnerNames =
            OwnerNames(Collections.unmodifiableSet(LinkedHashSet(names)))
    }
}

private object OwnerCodec : PropertyCodec<OwnerNames> {
    override fun capture(value: OwnerNames): OwnerNames = value

    override fun decode(value: IValue): OwnerNames {
        require(value is SetVal) { "Graph owners are not a set" }
        val names = value.mapTo(LinkedHashSet()) { member ->
            require(member is StrVal) { "Graph owner is not text" }
            member.core
        }
        return OwnerNames.capture(names)
    }

    override fun encode(value: OwnerNames): SetVal = encodeNames(value.names)

    fun encodeNames(names: Set<String>): SetVal = SetVal(names.mapTo(LinkedHashSet(), ::StrVal))
}
