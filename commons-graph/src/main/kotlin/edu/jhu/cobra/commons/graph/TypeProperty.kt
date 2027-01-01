package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.strVal

// Design: docs/design-edge-type-property.md#typeproperty

/**
 * One stored enum field shared by reads and scoped writes. [default] must be an enum constant.
 * [validate] checks each receiver. Supply [groupOf] for an Edge type constrained by its tag.
 */
public class TypeProperty<X : IEntity, T : IEntity.Type>(
    private val key: String,
    private val default: T,
    private val malformed: ((IValue) -> T)? = null,
    private val validate: (X) -> Unit = {},
    private val groupOf: ((String) -> String)? = null,
) {
    // Each constant with this property: a node object keeps the pair in one field.
    private val constants: Map<String, KeptType<T>>

    init {
        require(default is Enum<*>) { "A type property requires an enum default" }
        @Suppress("UNCHECKED_CAST")
        constants = EntityTypeTables.constantsByName(default.declaringJavaClass as Class<T>)
            .mapValues { (_, constant) -> KeptType(this, constant) }
    }

    /**
     * Reads [entity]'s field, using the default for absence and [malformed] for an invalid stored value.
     *
     * A node object keeps the constant it found; the storage is read again once the kept types ended, a revert notice
     * named the node or the graph removed it.
     */
    public fun get(entity: X): T {
        validate(entity)
        val stored = if (entity is AbcNode) {
            @Suppress("UNCHECKED_CAST") // The object kept it from `constants` of this property.
            entity.keptType(this)?.let { return it as T }
            entity.readType(key, ::constantOf)
        } else {
            entity[key]
        }
        return constantOf(stored)?.type ?: stored?.let { malformed?.invoke(it) } ?: default
    }

    private fun constantOf(stored: IValue?): KeptType<T>? = (stored as? StrVal)?.let { constants[it.core] }

    /** Stores [value] on [entity]. Rejects a foreign enum constant or mismatched Edge type. */
    context(scope: GraphWrite<*>)
    public fun set(entity: X, value: T) {
        scope.checkWrite()
        validate(entity)
        require(constants[value.name]?.type === value) { "Unexpected value $value for $key" }
        if (groupOf != null) {
            require(entity is AbcEdge) { "A tag group requires an Edge" }
            entity.setEdgeType(key, value, default, groupOf)
        } else if ((entity[key] as? StrVal)?.core != value.name) {
            entity[key] = value.name.strVal
        }
    }
}

/** A constant of [property] as a node object keeps it after a read; each property holds one per constant. */
internal class KeptType<out T : IEntity.Type>(val property: TypeProperty<*, *>?, val type: T?) {
    companion object {
        /** Marks an object that no graph updates any more, so that it reads its type from the storage every time. */
        val NEVER: KeptType<Nothing> = KeptType(null, null)
    }
}
