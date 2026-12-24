package edu.jhu.cobra.commons.graph.poset

// Design: docs/design-label-path-index.md#labelpathindex

/**
 * Bidirectional many-to-one index between [Label] values, mapping each entered label to one path label and
 * each path label to the entered labels recorded under it in insertion order.
 */
public class LabelPathIndex {
    private val paths = HashMap<Label, Label>()
    private val enteredByPath = HashMap<Label, LinkedHashSet<Label>>()

    /** True when the index holds no pairs. */
    public fun isEmpty(): Boolean = paths.isEmpty()

    /** Removes every pair from both directions of the index. */
    public fun clear() {
        paths.clear()
        enteredByPath.clear()
    }

    /**
     * Associates [entered] with [path]. When [entered] already maps to another path, removes it from that
     * earlier path's entered labels so both directions stay consistent; re-adding the same pair keeps its
     * insertion position.
     */
    public fun add(
        entered: Label,
        path: Label,
    ) {
        val previous = paths.put(entered, path)
        if (previous == path) return
        if (previous != null) {
            enteredByPath[previous]?.let { existing ->
                existing.remove(entered)
                if (existing.isEmpty()) enteredByPath.remove(previous)
            }
        }
        enteredByPath.getOrPut(path, ::LinkedHashSet).add(entered)
    }

    /** The path label recorded for [entered], or null when [entered] has no entry. */
    public fun pathOf(entered: Label): Label? = paths[entered]

    /** The entered labels recorded under [path] in insertion order, or an empty set when none exist. */
    public fun enteredOf(path: Label): Set<Label> = enteredByPath[path].orEmpty()
}
