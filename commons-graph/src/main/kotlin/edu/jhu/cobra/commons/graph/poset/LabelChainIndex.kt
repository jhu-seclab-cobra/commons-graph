package edu.jhu.cobra.commons.graph.poset

import edu.jhu.cobra.commons.graph.algorithm.firstOnChain

// Design: docs/design-label-chain-index.md#labelchainindexk--any-v--anyposet-iposet-parentkey-string

/**
 * Values recorded under a key and a [Label], found for a key and a label under the nearest label of the chain that
 * starts at the label and follows one named parent.
 *
 * A read of a label with no value of its own takes the value of the nearest recorded label up the chain, so a value
 * recorded for a label serves every label below it that records none for the same key. The index copies no map of
 * the poset and holds one map of labels per key.
 *
 * @param K The key type; it has stable equality and hash code.
 * @param V The value type.
 * @param poset The poset whose parents form the chain.
 * @param parentKey The parent key that links a label to the next label of the chain.
 */
public class LabelChainIndex<K : Any, V : Any>(
    private val poset: IPoset,
    private val parentKey: String,
) {
    private val byKey = HashMap<K, MutableMap<Label, V>>()

    /** Whether no value is recorded. */
    public fun isEmpty(): Boolean = byKey.isEmpty()

    /** Removes every recorded value. */
    public fun clear() {
        byKey.clear()
    }

    /**
     * The value recorded for [key] under the first label of the chain from [label] that has one, or null when no
     * label of the chain has one. The walk stops at the first recorded value and reads one parent per label passed.
     */
    public fun nearest(
        key: K,
        label: Label,
    ): V? {
        val atKey = byKey[key] ?: return null
        var found: V? = null
        firstOnChain(label, { poset.getParents(it)[parentKey] }) {
            found = atKey[it]
            found != null
        }
        return found
    }

    /**
     * The value recorded for [key] under [label] itself, recorded as [create] gives it when there is none. Labels
     * above [label] on the chain are not read.
     */
    public inline fun getOrPut(
        key: K,
        label: Label,
        create: () -> V,
    ): V = labelsOf(key).getOrPut(label, create)

    @PublishedApi
    internal fun labelsOf(key: K): MutableMap<Label, V> = byKey.getOrPut(key, ::HashMap)
}
