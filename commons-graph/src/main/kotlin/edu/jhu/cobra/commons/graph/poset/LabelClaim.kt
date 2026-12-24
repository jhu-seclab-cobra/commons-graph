package edu.jhu.cobra.commons.graph.poset

// Design: docs/design-label-claim.md#iposetclaimchildlabel-label-basekey-string-base-label-parents----mapstring-label-label

/**
 * Records [label] as the child of [base] under the parent key [baseKey] together with the other parents [parents]
 * supplies, or reuses it. A label with no recorded parents takes the parents [parents] returns, which is called once.
 * A label with recorded parents keeps them and is returned unchanged when its [baseKey] parent is [base]; [parents]
 * is not called then.
 *
 * The function adds no member to [IPoset]; it reads [IPoset.getParents] and writes [IPoset.setParents].
 *
 * @param label The label to record or reuse.
 * @param baseKey The parent key under which [base] is recorded.
 * @param base The parent the claim derives [label] from.
 * @param parents The parents to record for a label that has none, including the one under [baseKey].
 * @throws IllegalStateException if [label] is recorded with another parent under [baseKey]: two derivations then
 * share one name.
 */
public fun IPoset.claimChild(
    label: Label,
    baseKey: String,
    base: Label,
    parents: () -> Map<String, Label>,
): Label {
    val recorded = getParents(label)
    if (recorded.isEmpty()) {
        setParents(label, parents())
        return label
    }
    val recordedBase = recorded[baseKey]
    check(recordedBase == base) {
        "Label ${label.core} is recorded under $baseKey ${recordedBase?.core}, not under ${base.core}"
    }
    return label
}
