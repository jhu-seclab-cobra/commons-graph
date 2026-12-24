package edu.jhu.cobra.commons.graph.poset

import edu.jhu.cobra.commons.graph.framedDigestHex
import edu.jhu.cobra.commons.value.encodeGeneralizedUtf8

// Design: docs/design-label-claim.md#derivedlabelkind-string-base-label-vararg-parts-string-label

private const val DERIVED_DIGEST_BYTES = 16

/**
 * The label that [kind], [base] and [parts] name: `Label("<kind>_<digest>")`, where `<digest>` is the 16-byte
 * [framedDigestHex] of the generalized UTF-8 of `base.core` followed by each of [parts]. The same inputs always give
 * the same label; the length framing keeps two different part lists from sharing a digest input.
 *
 * The label is only named: the function reads and writes no poset.
 *
 * @param kind The text before the underscore, telling the kinds of derived labels apart.
 * @param base The label the new label derives from; its `core` is the first digest part.
 * @param parts The texts that tell the labels of one kind and base apart.
 */
public fun derivedLabel(
    kind: String,
    base: Label,
    vararg parts: String,
): Label {
    val encoded = (sequenceOf(base.core) + parts.asSequence()).map { it.encodeGeneralizedUtf8() }
    return Label("${kind}_${framedDigestHex(encoded, DERIVED_DIGEST_BYTES)}")
}
