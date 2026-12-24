package edu.jhu.cobra.commons.graph.poset

// Design: docs/design-frozen-adoption.md#function-specifications

/**
 * Adopts this frozen history into [active] for [label] at [count] collapsing into [parent] in [log].
 * Calls [write] for a missing own parent before reading [originChains]. For each distinct [writerOf] result
 * reaching that label and count, calls [record] in first-seen order, even if no label needed writing.
 * Returns whether a write occurred or any recording changed the row. Callback failures propagate.
 */
@Suppress("LongParameterList")
public inline fun <O, W> LabelHistory<O>.adoptFrozen(
    active: LabelHistory<O>,
    log: LabelCollapseLog,
    label: Label,
    parent: Label,
    count: Int,
    write: (LabelHistory<O>) -> Unit,
    originChains: () -> List<Pair<O, Pair<Label, Int>>>,
    writerOf: (O) -> W,
    record: (W) -> Boolean,
): Boolean {
    val held = own[label]
    val labeled = (held?.first == count || held?.latest == count) &&
        active.own[label].let { it?.first != count && it?.latest != count } &&
        active.own[parent]?.latest != log.count(parent)
    if (labeled) write(active.copy(cuts = active.cuts - parent).write(log, parent))

    val chains = originChains()
    if (chains.isEmpty()) return labeled
    val seen = HashSet<W>()
    var changed = labeled
    for ((origin, reached) in chains) {
        if (reached.first != label || reached.second != count) continue
        val writer = writerOf(origin)
        if (seen.add(writer) && record(writer)) changed = true
    }
    return changed
}
