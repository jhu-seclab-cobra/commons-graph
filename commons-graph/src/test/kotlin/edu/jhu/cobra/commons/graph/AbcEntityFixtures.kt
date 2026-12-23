package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.strVal

// Shared fixtures for AbcEntity tests: node types exercising the EntityProperty and EntityType delegates.

internal class PropNode : AbcNode() {
    override val type: AbcNode.Type =
        object : AbcNode.Type {
            override val name = "PropNode"
        }
    val label: StrVal by EntityProperty(default = "default".strVal)
    val custom: StrVal by EntityProperty("customKey", default = "d".strVal)
    val opt: StrVal? by EntityProperty()
}

internal enum class Kind : IEntity.Type {
    SOURCE,
    SINK,
}

internal class TypeNode : AbcNode() {
    override val type: AbcNode.Type =
        object : AbcNode.Type {
            override val name = "TypeNode"
        }
    val kind: Kind by EntityType(default = Kind.SOURCE)
    val namedKind: Kind by EntityType("myKind", default = Kind.SOURCE)
}

internal val namedKind = TypeProperty<TypeNode, Kind>("myKind", Kind.SOURCE)
internal val kindField = TypeProperty<TypeNode, Kind>("typenode_kind", Kind.SOURCE)
