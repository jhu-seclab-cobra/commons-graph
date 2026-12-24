package edu.jhu.cobra.commons.graph.storage

// Design: docs/design-cell-selection.md#cellselectiont--any-k--any

/**
 * Reads and checks the cells of one indexed property family on an edge.
 *
 * A cell is addressed by a key of type [K]; its property name is `nameOf(key)` and its payload carries the key it
 * belongs to. [select] reads one cell with one point read. [row] and [collect] take the cells out of the row of one
 * edge, and [complete] also compares their keys with the membership anchor.
 *
 * @param family The registered family; its member prefix tells which property names are cells.
 * @param keyOf The key a payload records for itself.
 * @param nameOf The canonical property name of a key.
 * @param failures The messages of the failures this class reports.
 */
public class CellSelection<T : Any, K : Any>(
    private val family: IndexedPropertyKey<T>,
    private val keyOf: (T) -> K,
    private val nameOf: (K) -> String,
    private val failures: Failures,
) {
    /** The messages of the [IllegalStateException]s of a [CellSelection]. */
    public class Failures(
        /** The payload of a selected cell records another key. */
        public val keyMismatch: String,
        /** The name of a cell differs from the canonical name of the key its payload records. */
        public val nameMismatch: String,
        /** The keys of the cells differ from the membership anchor. */
        public val membershipMismatch: String,
    )

    /**
     * The payload of the cell of [key] in [layer], or null when the cell is absent.
     *
     * @throws IllegalStateException with [Failures.keyMismatch] when the payload records another key.
     */
    public fun select(
        access: ContentReads,
        id: Int,
        key: K,
        layer: StorageLayer,
    ): T? {
        val payload = access.getEdgeContent(id, nameOf(key), layer)?.get(family) ?: return null
        check(keyOf(payload) == key) { failures.keyMismatch }
        return payload
    }

    /**
     * The properties of edge [id] in [layer]. An ACTIVE row holds the properties whose own ACTIVE read returns content,
     * because the ACTIVE row also lists content an indexed family inherits; each property costs one point read.
     */
    public fun row(
        access: ContentReads,
        id: Int,
        layer: StorageLayer,
    ): ContentMap {
        val row = access.getEdgeContents(id, layer).orEmpty()
        if (layer != StorageLayer.ACTIVE) return row
        val active = LinkedHashMap<String, PropertyValue>()
        for (name in row.keys) access.getEdgeContent(id, name, layer)?.let { active[name] = it }
        return active
    }

    /**
     * The cells of [row] by key, each payload read by [read], in the order of the row. The canonical name of a key is
     * one name, so a row holds each key at most once.
     *
     * @throws IllegalStateException with [Failures.nameMismatch] when a cell name differs from the canonical name of
     *   its key.
     */
    public fun <V> collect(
        row: ContentMap,
        read: (T) -> V,
    ): Map<K, V> {
        val cells = LinkedHashMap<K, V>()
        for ((name, content) in row) {
            if (!name.startsWith(family.memberPrefix)) continue
            val payload = content.get(family)
            val key = keyOf(payload)
            check(name == nameOf(key)) { failures.nameMismatch }
            cells[key] = read(payload)
        }
        return cells
    }

    /**
     * The cells of edge [id] in [layer] by key, whose keys equal [members].
     *
     * @param members The membership anchor, read after the cells.
     * @throws IllegalStateException with [Failures.membershipMismatch] when the keys differ from [members], and the
     *   failures of [collect].
     */
    public fun <V> complete(
        access: ContentReads,
        id: Int,
        layer: StorageLayer,
        read: (T) -> V,
        members: () -> Set<K>,
    ): Map<K, V> {
        val cells = collect(row(access, id, layer), read)
        check(cells.keys == members()) { failures.membershipMismatch }
        return cells
    }
}
