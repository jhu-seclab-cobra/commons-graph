package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.value.IValue

// Design: docs/design-ranked-merge.md#rankedmergelawrankordefault-ivalue---r-order-comparatorin-r-propertymergelaw

/**
 * Returns a pure property law that keeps the highest ranked present base or after-image, or null if all are absent.
 * A tie retains the earlier object, with the base first. Distinct present values must have distinct ranks under
 * [order] so that the result is independent of writer order.
 *
 * [rankOrDefault] validates a stored value and supplies the default rank for absence. The law calls it once for
 * the base and once for each before-image and after-image, propagating any decoder or comparator exception.
 */
public fun <R> rankedMergeLaw(
    rankOrDefault: (IValue?) -> R,
    order: Comparator<in R>,
): PropertyMergeLaw =
    PropertyMergeLaw { base, changes ->
        var best = base
        var highest = rankOrDefault(base)
        for (change in changes) {
            rankOrDefault(change.before)
            val candidate = rankOrDefault(change.after)
            if (change.after == null || (best != null && order.compare(candidate, highest) <= 0)) continue
            best = change.after
            highest = candidate
        }
        best
    }
