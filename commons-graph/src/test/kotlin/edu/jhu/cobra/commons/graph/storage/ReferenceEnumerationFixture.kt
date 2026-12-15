/**
 * A [ReferenceEnumeration] over plain property conventions, for the storage tests below the graphs: a property or
 * metadata entry named in [propertyNames] or [metaNames] holds the logical node IDs it names, as one integer or a
 * possibly nested list of integers; a tag in [tagNames] names the IDs listed for it; a tag in [fixedTags] is fixed
 * content of the retained source node, and no node record is required content. A test may replace that selector by
 * its own pure [selector]. Every question the runtime asks is counted, so a test can state how many
 * the runtime posed, and every selection is logged with the retained set it received.
 * The IDs the answers name are totaled.
 */
package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.GraphMergeLaws
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.IntVal
import edu.jhu.cobra.commons.value.ListVal

internal class ReferenceEnumerationFixture(
    private val propertyNames: Set<String> = setOf(REFERENCE),
    private val metaNames: Set<String> = setOf(META_REFERENCE),
    private val fixedTags: Set<String> = setOf(FIXED),
    private val tagNames: Map<String, Collection<Int>> = emptyMap(),
    private val selector: ((ContentRecord, Set<Int>) -> Boolean)? = null,
) : ReferenceEnumeration {

    /** The questions asked so far: property, metadata, tag and required-content (selector) questions. */
    var propertyCalls = 0
        private set
    var metaCalls = 0
        private set
    var tagCalls = 0
        private set
    var fixedCalls = 0
        private set

    /** The logical node IDs the property, metadata and tag questions returned in all. */
    var emitted = 0
        private set

    /** Every selector question: the record asked and a copy of the retained set it received. */
    val selections = mutableListOf<Pair<ContentRecord, Set<Int>>>()

    override fun inProperty(name: String, value: IValue): Collection<Int> {
        propertyCalls++
        return emit(if (name in propertyNames) idsOf(value) else emptyList())
    }

    override fun inMeta(name: String, value: IValue): Collection<Int> {
        metaCalls++
        return emit(if (name in metaNames) idsOf(value) else emptyList())
    }

    override fun inTag(tag: String): Collection<Int> {
        tagCalls++
        return emit(tagNames[tag].orEmpty())
    }

    override fun isRequiredContent(record: ContentRecord, retained: Set<Int>): Boolean {
        fixedCalls++
        selections += record to retained.toSet()
        return selector?.invoke(record, retained)
            ?: when (record) {
                is EdgeRecord -> record.tag in fixedTags && record.src in retained
                is NodeRecord -> false
            }
    }

    private fun <C : Collection<Int>> emit(ids: C): C = ids.also { emitted += it.size }

    private fun idsOf(value: IValue): List<Int> =
        when (value) {
            is IntVal -> listOf(value.toInt())
            is ListVal -> value.flatMap(::idsOf)
            else -> emptyList()
        }

    companion object {
        /** A node or edge property that names logical node IDs. */
        const val REFERENCE = "ref"

        /** A metadata entry that names logical node IDs. */
        const val META_REFERENCE = "meta_ref"

        /** An edge type that is fixed content of its source. */
        const val FIXED = "fixed"

        /** An edge type that is a semantic write. */
        const val SEMANTIC = "semantic"

        /** The value that names [ids]. */
        fun refs(vararg ids: Int): IValue = ListVal(ids.map { IntVal(it.toLong()) })
    }
}

internal fun createGraphStorage(): LayeredContentStorage = StorageAccess(LayeredStorageImpl(StorageSchema(emptyList())))

internal fun graphWriteMerge(): WriteMerge = WriteMerge(object : GraphMergeLaws {})
