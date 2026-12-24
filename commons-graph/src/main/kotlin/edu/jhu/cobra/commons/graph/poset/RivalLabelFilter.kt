package edu.jhu.cobra.commons.graph.poset

// Design: docs/design-rival-label-filter.md#onlyrivallabelskeys-listk-classify-k-label---boolean-collectionlabel---boolean

/**
 * A predicate over a record's labels that holds when, for some key of [keys], [classify] assigns `false` to at least
 * one label of the record and `true` to none.
 *
 * The keys are tried in list order until one holds. For each key reached, every label of the record is classified
 * before deciding whether that key holds. Each key keeps one memo map from label to its nullable classification, so
 * [classify] runs at most once per `(key, label)` pair for the lifetime of the returned predicate, `null` results
 * included. A key with only `null` classifications or at least one `true` classification does not hold.
 *
 * Cost: one [classify] call per distinct `(key, label)` pair reached, one `HashMap` per key, and one scan over the
 * record's labels for each key tried.
 *
 * @param K The type of a key in [keys].
 * @param keys The keys to test, in order.
 * @param classify Classifies a [Label] for one key: `true` for the key's own class, `false` for a rival class, or
 *   `null` when the label belongs to neither.
 * @return A predicate over a record's labels that returns `true` when some key holds only rival labels.
 */
public fun <K> onlyRivalLabels(
    keys: List<K>,
    classify: (K, Label) -> Boolean?,
): (Collection<Label>) -> Boolean {
    val classified = keys.map { HashMap<Label, Boolean?>() }

    fun classifyOnce(
        at: Int,
        label: Label,
    ): Boolean? {
        val known = classified[at]
        if (label in known) return known[label]
        return classify(keys[at], label).also { known[label] = it }
    }

    return { held ->
        keys.indices.any { at ->
            val classes = held.map { classifyOnce(at, it) }
            false in classes && true !in classes
        }
    }
}
