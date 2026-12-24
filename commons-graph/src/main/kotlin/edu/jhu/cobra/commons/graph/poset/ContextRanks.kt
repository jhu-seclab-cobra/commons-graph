package edu.jhu.cobra.commons.graph.poset

// Design: docs/design-layer-precedence.md#nearestcontextranksranks-declarationof-contextof-maplabel-int

/**
 * The entries of [ranks] whose label has the first context seen for its declaration, in the order of [ranks].
 *
 * A label belongs to the declaration of its context. The first label of a declaration in the order of [ranks] fixes
 * the context that declaration keeps, and a later label of the same declaration stays only when its context is that
 * one. A label whose context has no declaration stays. The function reads [declarationOf] and [contextOf] once per
 * label and keeps one map from declaration to context.
 *
 * @param D The type of a declaration.
 * @param ranks The rank of each label; the iteration order decides which context of a declaration is the first.
 * @param declarationOf The declaration of a context, or null for a context with none.
 * @param contextOf The context of a label.
 * @return The entries of the labels that stay.
 */
public inline fun <D : Any> nearestContextRanks(
    ranks: Map<Label, Int>,
    declarationOf: (Label) -> D?,
    contextOf: (Label) -> Label,
): Map<Label, Int> {
    val nearest = HashMap<D, Label>()
    return ranks.filterKeys { label ->
        val context = contextOf(label)
        val declaration = declarationOf(context)
        declaration == null || nearest.getOrPut(declaration) { context } == context
    }
}

/**
 * The position in [ordered] of the first label whose declaration is the owner's, or [Int.MAX_VALUE] when there is
 * none.
 *
 * The owner is asked at most once, and not at all when [declarationOf] is null. A null owner gives [Int.MAX_VALUE].
 *
 * @param D The type of a declaration.
 * @param ordered The labels, nearest first.
 * @param declarationOf The declaration of a label, or null when the labels have no declarations.
 * @param owner The declaration that owns the read, or null when none does.
 * @return The position of the first label whose declaration is the owner's, else [Int.MAX_VALUE].
 */
public fun <D : Any> boundaryRank(
    ordered: List<Label>,
    declarationOf: ((Label) -> D?)?,
    owner: () -> D?,
): Int {
    if (declarationOf == null) return Int.MAX_VALUE
    val declaration = owner() ?: return Int.MAX_VALUE
    return ordered.indexOfFirst { declarationOf(it) == declaration }.takeIf { it >= 0 } ?: Int.MAX_VALUE
}
