package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.strVal

// Design: docs/design-edge-type-property.md#setedgetypekey-value-unset-groupof

/**
 * Sets the property [key] of this Edge to the name of the edge type [value]. The value [unset] removes the property.
 * Any other value must be the name of the group that [groupOf] returns for the tag of this Edge. Writing the name the
 * property already holds leaves the storage row untouched. One call of [groupOf], one property read and at most one
 * property write.
 *
 * @param groupOf Returns the name of the group a tag belongs to; called once per assigned value other than [unset].
 * @throws IllegalArgumentException "Edge type <value> does not match tag <tag>" if the name of [value] is not the
 *   group of the tag; nothing is written.
 */
context(scope: GraphWrite<*>)
public fun <T : IEntity.Type> AbcEdge.setEdgeType(
    key: String,
    value: T,
    unset: T,
    groupOf: (String) -> String,
) {
    scope.checkWrite()
    if (value == unset) {
        this[key] = null
        return
    }
    require(value.name == groupOf(eTag)) { "Edge type ${value.name} does not match tag $eTag" }
    if ((this[key] as? StrVal)?.core != value.name) this[key] = value.name.strVal
}
