package edu.jhu.cobra.commons.graph

// Design: docs/design-typed-edges.md#typededgekinde-t

/**
 * The type contract of one kind of edge: the type its source Node must carry, the type its destination Node must
 * carry, its own edge type and how the types are read.
 *
 * @property fromType The type the source Node must carry.
 * @property toType The type the destination Node must carry.
 * @property edgeType The edge type; its name is the tag of every Edge of this kind.
 * @property edgeTypeProperty The property that holds the edge type of an Edge; an added Edge gets [edgeType] in it.
 * @property nodeTypeName Reads the name of the type a Node carries, or null when it carries none; [requireNodeType]
 *   compares it with the name of the expected type.
 */
public class TypedEdgeKind<E : AbcEdge, T : IEntity.Type>(
    public val fromType: IEntity.Type,
    public val toType: IEntity.Type,
    public val edgeType: T,
    public val edgeTypeProperty: TypeProperty<E, T>,
    public val nodeTypeName: (AbcNode) -> String?,
)
