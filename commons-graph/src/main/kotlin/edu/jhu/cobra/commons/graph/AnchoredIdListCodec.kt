package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.ListVal
import edu.jhu.cobra.commons.value.StrVal

// Design: docs/design-anchored-id-list.md#anchoredidlistcodec

/**
 * Compatibility codec for a nonempty ordered list of [NodeID]s followed by one anchor [NodeID].
 *
 * The stored form is a [ListVal] whose leading elements are the IDs in list order (duplicates kept) and whose last
 * element is the anchor ID, each encoded as a [StrVal].
 */
public object AnchoredIdListCodec {
    /**
     * Encodes [ids] followed by [anchor] as a [ListVal] of [StrVal], keeping the order and duplicates of [ids].
     *
     * @param ids The nonempty ordered list of node identifiers.
     * @param anchor The trailing anchor node identifier.
     * @return A [ListVal] holding [ids] in order followed by [anchor].
     * @throws IllegalArgumentException When [ids] is empty.
     */
    public fun encode(
        ids: List<NodeID>,
        anchor: NodeID,
    ): ListVal {
        require(ids.isNotEmpty()) { "Anchored ID list must not be empty" }
        val encoded = ArrayList<IValue>(ids.size + 1)
        for (id in ids) encoded.add(StrVal(id))
        encoded.add(StrVal(anchor))
        return ListVal(encoded)
    }

    /**
     * Decodes [value] into its leading ID list and trailing anchor ID, or returns null when [value] is not a
     * [ListVal], holds fewer than two members, or holds a member that is not a [StrVal].
     *
     * @param value The stored compatibility value to decode.
     * @return `(ids, anchor)` in stored order with duplicates kept, or null when [value] is malformed.
     */
    public fun decode(value: IValue): Pair<List<NodeID>, NodeID>? {
        val fields = (value as? ListVal)?.core ?: return null
        if (fields.size < 2) return null
        val ids = ArrayList<NodeID>(fields.size - 1)
        for (index in 0..<(fields.size - 1)) {
            val member = fields[index] as? StrVal ?: return null
            ids.add(member.core)
        }
        val anchor = (fields.last() as? StrVal)?.core ?: return null
        return ids to anchor
    }
}
